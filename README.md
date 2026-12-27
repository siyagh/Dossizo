# Dossizo

Dossizo met une photo, une signature ou un PDF à la taille exigée par un formulaire en ligne. Tout le traitement des fichiers se fait sur le téléphone.

- Réduire une photo sous une limite en KB (1 KB = 1 000 octets)
- Compresser les images d'un PDF, sans toucher au texte
- Réunir de 1 à 20 photos dans un PDF
- Redimensionner une signature en pixels exacts

Android 7.0 et versions ultérieures. Français et anglais.

## Construire

Il faut un JDK 21 et le SDK Android 37.2. Android Studio les installe ; en ligne de commande, indiquez `sdk.dir` dans `local.properties`.

```sh
./gradlew :app:assembleDebug              # APK de développement
./gradlew :app:testDebugUnitTest          # tests unitaires
./gradlew :app:connectedDebugAndroidTest  # tests sur émulateur ou téléphone
./gradlew :app:lintRelease                # analyse statique
./gradlew :app:bundleRelease              # AAB de vérification, publicités de test
./gradlew :app:bundleForPlay              # AAB pour Google Play, échoue si la configuration manque
```

Les builds de développement utilisent toujours les publicités de test de Google. La configuration réelle est décrite dans [A_FAIRE_MANUELLEMENT.md](A_FAIRE_MANUELLEMENT.md).

Après toute mise à jour d'une bibliothèque, installez l'**APK release** (`:app:assembleRelease`) et lancez-le : R8 peut casser un code qui fonctionne en debug.

## Organisation

| Dossier | Contenu |
|---|---|
| `app/src/main/java/com/siyagh/dossizo/engine` | Moteurs photo, signature et PDF, sans interface |
| `app/src/main/java/com/siyagh/dossizo/data` | Copies de travail, enregistrement, partage, préférences |
| `app/src/main/java/com/siyagh/dossizo/ads`, `billing` | Publicité, consentement, achat « Sans pub » |
| `app/src/main/java/com/siyagh/dossizo/ui` | Écrans Compose et parcours |
| `app/src/test`, `app/src/androidTest` | Tests unitaires et tests sur appareil |
| `docs` | Site public et politique de confidentialité (GitHub Pages) |
| `play-store` | Textes, images, confidentialité et réponses pour la Play Console |

[DECISIONS.md](DECISIONS.md) explique les choix faits quand le cahier des charges laissait une marge. [AVANCEMENT.md](AVANCEMENT.md) résume l'état du projet et les contrôles effectués.

## Composants tiers

AndroidX, Kotlin et PdfBox-Android (licence Apache 2.0), Bouncy Castle (licence de type MIT). Les SDK Google Mobile Ads, UMP et Play Billing suivent les conditions de Google. Les textes des licences sont affichés dans l'application.
