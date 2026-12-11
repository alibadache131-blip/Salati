# « صلاتي » — de ce dossier à Google Play, étape par étape

## Étape 1 — Mettre le projet sur GitHub (10 min)
1. Sur github.com, créez un dépôt **public** nommé `Salati` (comme RafiqUmrah).
2. Envoyez le **contenu de ce dossier** (pas le dossier « A garder secret ») : bouton *Add file › Upload files*, glissez tout, *Commit*.
   - Le dossier caché `.github/workflows` doit être présent : s'il n'est pas envoyé par glisser-déposer, créez le fichier `.github/workflows/build.yml` à la main (*Add file › Create new file*) et collez son contenu.
3. Onglet **Actions** : la compilation démarre seule (≈ 5 min).

## Étape 2 — Ajouter la clé de signature (une seule fois)
Dépôt › *Settings › Secrets and variables › Actions › New repository secret*, créez les 4 secrets indiqués dans `A_GARDER_SECRET.txt`.
Puis *Actions › Build Salati › Run workflow* pour recompiler avec la vraie clé.

> Sans ces secrets, l'APK fonctionne pour tester, mais l'AAB ne sera **pas accepté** par Google Play.

## Étape 3 — Récupérer les fichiers
*Actions › dernière exécution verte › Artifacts* :
- **Salati-apk** → `Salati.apk` à installer / partager (WhatsApp, Facebook…)
- **Salati-aab-GooglePlay** → `Salati.aab` à envoyer dans la Play Console

Lien de téléchargement permanent : créez un *tag* `v1.0` (*Releases › Draft a new release › Choose a tag › v1.0 › Publish*) → l'APK est attaché automatiquement à la release.

## Étape 4 — Compte Google Play Console
1. play.google.com/console › compte **Personnel** (25 $ une seule fois) › vérification d'identité (pièce d'identité) et du téléphone.
2. Un compte personnel créé après le 13/11/2023 doit faire un **test fermé : 12 testeurs minimum, inscrits 14 jours d'affilée**, avant de pouvoir publier en production. Prévoyez ~3 semaines au total.
   - Un compte **Organisation** en est dispensé, mais il exige un numéro D-U-N-S.

## Étape 5 — Créer l'application dans la Console
*Créer une application* › nom `صلاتي – نجوم الصلاة للأطفال` › langue par défaut **Arabe** › Application › Gratuite.
Puis remplir le *Tableau de bord › Configurer votre application* avec `docs/FICHE_GOOGLE_PLAY.md` :
règles de confidentialité (lien vers `PRIVACY.md` sur GitHub), accès, annonces, classification, public cible, sécurité des données, fiche Play Store (icône, bannière, 6 captures, textes).

## Étape 6 — Test fermé (les 14 jours)
1. *Tester › Tests fermés › Créer un canal* › ajouter une liste d'e-mails Gmail de **15 à 20 proches** (marge si certains se désinscrivent).
2. *Créer une version* › signature d'application gérée par Google (accepter) › importer `Salati.aab` › notes de version › *Envoyer pour examen*.
3. Envoyer le lien d'inscription aux testeurs : chacun clique « Devenir testeur » puis installe depuis Google Play, et **ouvre l'app plusieurs fois** pendant les 14 jours.

## Étape 7 — Production
Après 14 jours : *Tableau de bord › Demander l'accès à la production* (questionnaire sur le test) → réponse sous quelques jours → *Production › Créer une version* avec le même AAB → publication. L'app sera trouvable en cherchant « صلاتي ».

## Mises à jour futures
Dans `app/build.gradle` : augmenter `versionCode` (2, 3, …) et `versionName`, pousser sur GitHub, récupérer le nouvel AAB, *Production › Créer une version*.

## Exigences techniques déjà respectées
- `targetSdk 36` (Android 16), exigé pour toute nouvelle app depuis le 31/08/2026.
- Affichage bord à bord + bouton Retour prédictif (Android 15/16).
- Aucune autorisation sensible (seulement la vibration), aucune donnée collectée.
