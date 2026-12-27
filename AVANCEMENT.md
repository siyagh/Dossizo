# Avancement

État au 27 décembre 2026, version 1.0.0 (code 1).

| Lot | État |
|---|---|
| 1. Socle | Terminé |
| 2. Photo | Terminé |
| 3. PDF | Terminé |
| 4. Signature | Terminé |
| 5. Publicité et achat | Code terminé ; achat réel à vérifier avec la Play Console |
| 6. Publication | Fiche, images et documents prêts ; comptes, clé et coordonnées à fournir |

Il reste les étapes de [A_FAIRE_MANUELLEMENT.md](A_FAIRE_MANUELLEMENT.md).

## Contrôles effectués

Émulateurs x86_64 en Android 7.0 (API 24) et Android 16 (API 36).

| Contrôle | Résultat |
|---|---|
| Tests unitaires | 26 sur 26 |
| Tests sur appareil | 38 sur 38, sur chacune des deux versions |
| Parcours en mode avion | 8 sur 8, sur chacune des deux versions |
| Lint (release) | 0 erreur, 5 avertissements |
| APK release après R8 | Les quatre outils, de l'import à l'enregistrement, sur les deux versions |
| 30 images × 3 limites | Aucun résultat au-dessus de la limite |
| Photo de 12 Mpx | De 0,3 à 1,5 seconde selon la limite, sur émulateur |
| 80 PDF volontairement abîmés | Aucun plantage |
| Publicité de test | Absente après la 1re opération, affichée après la 2e, absente après les 3e et 4e (délai de trois minutes) |
| Manifeste final | Aucune autorisation de stockage, photos, caméra ou localisation |
| Pages mémoire de 16 Ko | Bibliothèques natives alignées |
| `bundleForPlay` sans configuration | Échoue avec la liste des éléments manquants |
| Secrets dans l'historique Git | Aucun trouvé |

Revue visuelle : français, anglais, thème sombre, texte à 200 %, tablette, retour après arrêt du processus.

## Défauts trouvés et corrigés pendant les contrôles

- La version release plantait au lancement : R8 supprimait un constructeur dont le SDK publicitaire a besoin.
- Sur Android 7, un PDF abîmé pouvait faire planter l'ouverture du PDF suivant.
- Un fichier reçu par partage pouvait être effacé au démarrage.
- Les boutons se déplaçaient quand l'aperçu finissait de charger.

## Non vérifié

- Téléphone physique, dont la durée de traitement sur un modèle d'entrée de gamme.
- Achat, restauration et remboursement réels.
- Formulaire de consentement européen.
- Photos HEIC.
- Parcours complet avec TalkBack.
- Envoi à la Play Console.
