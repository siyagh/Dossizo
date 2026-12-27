# Dossizo

Application Android (Kotlin, Compose, Material 3) qui met une photo, une signature ou un PDF à la taille exigée par un formulaire, entièrement sur le téléphone.

## Commandes

- Build : `./gradlew :app:assembleDebug`
- Tests unitaires : `./gradlew :app:testDebugUnitTest`
- Tests instrumentés : `./gradlew :app:connectedDebugAndroidTest` (émulateur ou téléphone allumé, écran déverrouillé)
- Lint : `./gradlew :app:lintRelease`
- AAB de vérification : `./gradlew :app:bundleRelease`
- AAB pour Google Play : `./gradlew :app:bundleForPlay` (échoue si AdMob, clé ou politique manquent)

## Architecture

Un module, paquets sous `com.siyagh.dossizo` :

- `core` : octets et KB, noms de fichiers, erreurs prévues (`ProcessingException`)
- `engine` : moteurs `image`, `photo`, `signature`, `pdf`, sans dépendance à l'interface
- `data` : `FileStore` (cache, enregistrement, partage), `AppPreferences` (DataStore)
- `ads` : `AdPolicy` (règles pures), `AdManager` (UMP, AdMob)
- `billing` : `Entitlements` et `EntitlementResolver` (purs), `BillingRepository`
- `ui` : `WorkViewModel` porte tout le parcours, `WorkState` survit à la fermeture du processus

## Règles non négociables

- N KB = N × 1 000 octets. Mesurer le fichier écrit, jamais une estimation.
- Le tampon « Prêt » n'apparaît que si le fichier respecte la limite.
- Ne jamais modifier ni supprimer l'original.
- Aucune autorisation de stockage, photos, caméra ou localisation.
- Pas d'iText, de MuPDF, ni de bibliothèque GPL ou AGPL.
- Un PDF passe par `PdfInspector` avant `PdfPreview` (le moteur natif d'Android 7 est fragile).
- Publicité : seulement en quittant un résultat enregistré ou partagé. Toute règle passe par `AdPolicy`.
- Textes en français et en anglais dans les ressources. Ne jamais écrire « aucune donnée collectée » ni « 100 % hors ligne ».
- Aucun secret dans Git (`local.properties`, `keystore.properties`, clés).
