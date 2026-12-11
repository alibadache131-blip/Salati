# صلاتي — Salati
Application Android qui habitue les enfants (dès 7 ans) à la prière : une étoile par prière, 3 pour le Fajr, davantage à la mosquée pour les garçons, récompenses à 7 étoiles/jour, 35 et 49 étoiles/semaine.

- Interface : `app/src/main/assets/www/index.html` (HTML/JS hors ligne, heures de prière via adhan-js, licence MIT)
- Android : `app/src/main/java/com/alibadache/salati/MainActivity.java` (WebView)
- Compilation : `.github/workflows/build.yml` → APK + AAB signés
- Publication : `docs/GUIDE_PUBLICATION.md`, `docs/FICHE_GOOGLE_PLAY.md`, `PRIVACY.md`, `store/`
