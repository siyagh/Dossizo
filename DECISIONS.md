# Décisions

Choix faits quand le cahier des charges laissait une marge. La règle suivie est l'option la plus simple.

## Tailles et photos

- **1 KB = 1 000 octets.** Un fichier conforme à cette limite l'est aussi pour un site qui compte 1 024 octets. L'affichage arrondit vers le haut : 99 567 octets donnent « 100 KB ». L'unité reste « KB » en français, comme sur les formulaires.
- **Photo déjà conforme** : pas de nouvel encodage. Les métadonnées sont retirées, sauf l'orientation, sans quoi l'image s'afficherait tournée.
- **Limite impossible** : la recherche s'arrête quand un côté descend sous 200 px, et l'application propose la plus petite taille réaliste.
- **HEIC** : le décodage et l'orientation sont confiés à Android. Un format non pris en charge donne un message clair.
- **Signature** : la qualité JPG peut descendre à 20, car un trait sur fond blanc le supporte bien. Sans verrouillage des proportions, du blanc complète le cadre.

## PDF

- **Seules les images sont recompressées.** Les images CMJN, à palette, à 1 bit, JPEG 2000 ou avec masque de couleur restent intactes : leur conversion pourrait changer l'apparence du document.
- **PDF avec restrictions** : traité comme un PDF protégé. Dossizo ne contourne pas les droits d'un document.
- **PDF signé** : un avertissement précède la compression, qui invalide la signature numérique.
- **Aucun gain** : l'original est proposé tel quel.
- **Format « Taille de l'image »** : 96 pixels par pouce, avec une longueur plafonnée à celle d'une page A4.
- **Contrôle avant l'aperçu** : PdfBox valide le fichier avant `PdfRenderer`. Sur Android 7, un fichier abîmé pouvait arrêter l'application dans le moteur natif.

## Parcours

- Quitter un résultat ni enregistré ni partagé demande une confirmation. « Modifier le réglage » n'en demande pas et n'affiche jamais de publicité.
- Une copie partagée est gardée au moins une heure, le temps que l'application réceptrice la lise. Elle est effacée à un démarrage suivant.
- La mémoire étendue (`largeHeap`) est demandée pour les photos de très haute définition.

## Publicité et achat

- Une opération compte à son premier enregistrement ou partage. Enregistrer puis partager le même résultat ne la compte qu'une fois.
- La première publicité peut apparaître à la fin de la deuxième opération, puis au plus une fois toutes les deux opérations, avec trois minutes d'écart et quatre par jour.
- Une publicité n'est chargée que si la fin du traitement en cours peut l'autoriser. Si elle n'est pas prête, elle est ignorée.
- Sans réponse de Google Play, l'état connu de l'achat est conservé.
- Aucune offre Pro n'est affichée. Un nouveau droit s'ajoute dans `Entitlement`.

## Technique

- **compileSdk 37.2, targetSdk 36** : Compose 1.13 exige le premier. Le second suit le cahier des charges.
- **Langue** : le choix se fait dans l'application ; l'AAB livre donc toujours les deux langues.
- **R8** : des règles protègent les classes de WorkManager, utilisées par le SDK publicitaire. Sans elles, la version release plantait au lancement.
- **`FOREGROUND_SERVICE`** est retiré du manifeste fusionné : une dépendance de la publicité l'ajoutait sans que Dossizo en ait besoin.
- **Confidentialité** : un résumé est intégré à l'application. Le lien vers la page complète apparaît quand `privacy.url` est configuré ; `bundleForPlay` l'exige.
- **Signature** : sans clé d'envoi, la version release est signée avec la clé de débogage, uniquement pour les essais.
- **Historique Git** : les lots 1 à 5 forment un seul commit, car ils ont été développés et vérifiés ensemble.
