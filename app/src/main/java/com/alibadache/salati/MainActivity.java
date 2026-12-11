package com.alibadache.salati;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Handler;
import android.os.Looper;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.RecognizerIntent;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import java.util.ArrayList;

/** صلاتي — غلاف WebView يعمل دون إنترنت (الواجهة في assets/www) */
public class MainActivity extends Activity {
    private static final int REQ_SPEECH = 41;
    private static final int REQ_FILE = 42;
    private static final int REQ_SAVE = 43;
    private static final int REQ_LOC = 44;
    private String pendingSave;
    private boolean locSent;
    private WebView web;
    private ValueCallback<Uri[]> fileCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        web = new WebView(this);
        web.setBackgroundColor(0xFFFBF6EC);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);          // حفظ النجوم والإعدادات (localStorage)
        s.setAllowFileAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setTextZoom(100);
        web.setWebViewClient(new WebViewClient());
        // اختيار صورة الطفل من معرض الهاتف
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                boolean image = false;
                String[] types = params.getAcceptTypes();
                if (types != null) for (String t : types) if (t != null && t.startsWith("image")) image = true;
                i.setType(image ? "image/*" : "*/*");
                try {
                    startActivityForResult(Intent.createChooser(i, image ? "صورة الطفل" : "النسخة الاحتياطية"), REQ_FILE);
                } catch (ActivityNotFoundException e) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }
        });
        web.addJavascriptInterface(new Bridge(), "Android");

        // Android 15+ : affichage bord à bord — marges = barres système
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFFFBF6EC);
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets b = insets.getInsets(
                        android.view.WindowInsets.Type.systemBars()
                        | android.view.WindowInsets.Type.displayCutout());
                v.setPadding(b.left, b.top, b.right, b.bottom);
            } else {
                v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        setContentView(root);
        root.requestApplyInsets();
        web.loadUrl("file:///android_asset/www/index.html");

        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::handleBack);
        }
    }

    class Bridge {
        /** اهتزاز خفيف عند ربح النجوم */
        @JavascriptInterface
        public void vibrate() {
            try {
                Vibrator vb = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                if (vb == null) return;
                if (Build.VERSION.SDK_INT >= 26) vb.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE));
                else vb.vibrate(120);
            } catch (Exception ignored) { }
        }

        /** حفظ النسخة الاحتياطية: يختار الوالدان المكان (الهاتف أو Google Drive) */
        @JavascriptInterface
        public void saveFile(final String name, final String content) {
            runOnUiThread(() -> {
                pendingSave = content;
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("application/json");
                i.putExtra(Intent.EXTRA_TITLE, name);
                try { startActivityForResult(i, REQ_SAVE); }
                catch (ActivityNotFoundException e) { pendingSave = null; sendJs("window.onSaved&&window.onSaved(false)"); }
            });
        }

        /** تحديد الموقع (تقريبي) لحساب أوقات الصلاة — لا يُرسل إلى أيّ مكان */
        @JavascriptInterface
        public void locate() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOC);
                } else doLocate();
            });
        }

        /** فتح رابط (تطبيق Claude أو المتصفح) */
        @JavascriptInterface
        public void openUrl(final String url) {
            runOnUiThread(() -> {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception ignored) { }
            });
        }

        /** تحليل ملخّص الخطبة عبر Claude API (المفتاح محفوظ في هاتف الوالدين فقط) */
        @JavascriptInterface
        public void claude(final String key, final String model, final String prompt) {
            new Thread(() -> {
                JSONObject out = new JSONObject();
                HttpURLConnection c = null;
                try {
                    JSONObject body = new JSONObject();
                    body.put("model", model);
                    body.put("max_tokens", 700);
                    JSONArray msgs = new JSONArray();
                    msgs.put(new JSONObject().put("role", "user").put("content", prompt));
                    body.put("messages", msgs);
                    c = (HttpURLConnection) new URL("https://api.anthropic.com/v1/messages").openConnection();
                    c.setRequestMethod("POST");
                    c.setConnectTimeout(20000);
                    c.setReadTimeout(60000);
                    c.setDoOutput(true);
                    c.setRequestProperty("content-type", "application/json");
                    c.setRequestProperty("x-api-key", key);
                    c.setRequestProperty("anthropic-version", "2023-06-01");
                    try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
                    int code = c.getResponseCode();
                    InputStream is = code < 400 ? c.getInputStream() : c.getErrorStream();
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192]; int n;
                    while (is != null && (n = is.read(buf)) > 0) bo.write(buf, 0, n);
                    JSONObject j = new JSONObject(bo.toString("UTF-8"));
                    if (code < 400) {
                        StringBuilder sb = new StringBuilder();
                        JSONArray content = j.optJSONArray("content");
                        for (int i = 0; content != null && i < content.length(); i++) sb.append(content.getJSONObject(i).optString("text"));
                        out.put("ok", true).put("text", sb.toString());
                    } else {
                        JSONObject e = j.optJSONObject("error");
                        out.put("ok", false).put("error", e != null ? e.optString("message") : ("HTTP " + code));
                    }
                } catch (Exception e) {
                    try { out.put("ok", false).put("error", "لا يوجد اتصال بالإنترنت"); } catch (Exception ignored) { }
                } finally { if (c != null) c.disconnect(); }
                sendClaude(out);
            }).start();
        }

        /** التعرّف على صوت الطفل (خطبة الجمعة) عبر خدمة التعرّف على الكلام في الهاتف */
        @JavascriptInterface
        public void listen(final String lang) {
            runOnUiThread(() -> {
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang == null ? "ar-DZ" : lang);
                i.putExtra(RecognizerIntent.EXTRA_PROMPT, "احكِ لنا خطبة الجمعة");
                try {
                    startActivityForResult(i, REQ_SPEECH);
                } catch (ActivityNotFoundException e) {
                    sendSpeech(null);
                }
            });
        }
    }

    private void sendJs(final String js) {
        runOnUiThread(() -> web.evaluateJavascript("try{" + js + "}catch(e){}", null));
    }

    private void sendLoc(Location l, String err) {
        if (locSent) return;
        locSent = true;
        try {
            JSONObject o = new JSONObject();
            if (l != null) o.put("ok", true).put("lat", l.getLatitude()).put("lng", l.getLongitude());
            else o.put("ok", false).put("error", err);
            sendJs("window.onLocate&&window.onLocate(" + o.toString() + ")");
        } catch (Exception ignored) { }
    }

    @SuppressLint("MissingPermission")
    private void doLocate() {
        locSent = false;
        try {
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) { sendLoc(null, "الموقع غير متاح"); return; }
            Location best = null;
            for (String p : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
            if (best != null && System.currentTimeMillis() - best.getTime() < 7L * 24 * 3600 * 1000) { sendLoc(best, null); return; }
            String prov = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER
                    : lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ? LocationManager.GPS_PROVIDER : null;
            if (prov == null) { if (best != null) sendLoc(best, null); else sendLoc(null, "فعّلوا الموقع في إعدادات الهاتف"); return; }
            final Location fallback = best;
            new Handler(Looper.getMainLooper()).postDelayed(() -> sendLoc(fallback, "انتهت مهلة تحديد الموقع"), 20000);
            if (Build.VERSION.SDK_INT >= 30) {
                lm.getCurrentLocation(prov, null, getMainExecutor(), l -> sendLoc(l != null ? l : fallback, "تعذّر تحديد الموقع"));
            } else {
                lm.requestSingleUpdate(prov, new android.location.LocationListener() {
                    @Override public void onLocationChanged(Location l) { sendLoc(l, null); }
                    @Override public void onStatusChanged(String a, int b, Bundle c) { }
                    @Override public void onProviderEnabled(String a) { }
                    @Override public void onProviderDisabled(String a) { }
                }, Looper.getMainLooper());
            }
        } catch (Exception e) { sendLoc(null, "تعذّر تحديد الموقع"); }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOC) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) doLocate();
            else { locSent = false; sendLoc(null, "لم يُسمح بالوصول إلى الموقع"); }
        }
    }

    private void sendClaude(JSONObject r) {
        final String js = "try{window.onClaude&&window.onClaude(" + r.toString() + ")}catch(e){}";
        runOnUiThread(() -> web.evaluateJavascript(js, null));
    }

    private void sendSpeech(String text) {
        String arg = text == null ? "null" : JSONObject.quote(text);
        web.evaluateJavascript("try{window.onSpeech&&window.onSpeech(" + arg + ")}catch(e){}", null);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SPEECH) {
            String text = null;
            if (resultCode == RESULT_OK && data != null) {
                ArrayList<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (r != null && !r.isEmpty()) text = r.get(0);
            }
            sendSpeech(text);
        } else if (requestCode == REQ_SAVE) {
            boolean ok = false;
            if (resultCode == RESULT_OK && data != null && data.getData() != null && pendingSave != null) {
                try (OutputStream os = getContentResolver().openOutputStream(data.getData(), "wt")) {
                    if (os != null) { os.write(pendingSave.getBytes(StandardCharsets.UTF_8)); ok = true; }
                } catch (Exception ignored) { }
            }
            pendingSave = null;
            sendJs("window.onSaved&&window.onSaved(" + ok + ")");
        } else if (requestCode == REQ_FILE && fileCallback != null) {
            Uri[] res = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) res = new Uri[]{data.getData()};
            fileCallback.onReceiveValue(res);
            fileCallback = null;
        }
    }

    /** Retour : ferme la fenêtre ouverte ou revient en arrière ; sur « اليوم », il faut appuyer 2 fois pour quitter */
    private void handleBack() {
        web.evaluateJavascript("(function(){try{return window.appBack();}catch(e){return 'exit';}})()", v -> {
            if (v != null && v.contains("exit")) finish();
        });
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() { handleBack(); }
}
