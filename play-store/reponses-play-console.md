# Réponses proposées pour la Play Console

Ces réponses correspondent au manifeste fusionné et aux SDK de la version 1.0.0 : Google Mobile Ads 25.6.0, User Messaging Platform 4.0.0, Play Billing 9.2.1. Relisez-les avant de les valider : la déclaration engage l'éditeur. Si un SDK change, refaites la comparaison.

## Contenu de l'application

| Question | Réponse |
|---|---|
| Politique de confidentialité | URL publique de `confidentialite/` une fois complétée |
| Accès à l'application | Toutes les fonctions sont accessibles sans identifiants |
| Annonces | Oui, l'application contient des annonces |
| Identifiant publicitaire | Oui. Finalités : publicité ou marketing ; analyse ; prévention de la fraude, sécurité et conformité |
| Application d'actualités, de santé, financière ou gouvernementale | Non |
| Service de premier plan | Aucun : l'autorisation est retirée du manifeste |
| Autorisations photos et vidéos | Aucune : l'application utilise le sélecteur du système |

## Sécurité des données

Source des lignes AdMob : https://developers.google.com/admob/android/privacy/play-data-disclosure

| Question | Réponse |
|---|---|
| L'application collecte ou partage des données utilisateur | Oui, par le SDK publicitaire |
| Données chiffrées en transit | Oui |
| Création de compte | Non |
| Moyen de demander la suppression des données | Non : l'éditeur ne détient aucune donnée |

| Type de données | Collectées | Partagées | Obligatoire | Finalités |
|---|---|---|---|---|
| Position approximative (déduite de l'adresse IP) | Oui | Oui | Oui | Publicité, analyse, prévention de la fraude |
| Interactions avec l'application | Oui | Oui | Oui | Publicité, analyse, prévention de la fraude |
| Diagnostics | Oui | Oui | Oui | Publicité, analyse, prévention de la fraude |
| Identifiants de l'appareil ou autres identifiants | Oui | Oui | Oui | Publicité, analyse, prévention de la fraude |

À ne pas déclarer comme collectés :

- **Photos, fichiers et documents** : traités uniquement sur l'appareil. Un partage lancé par l'utilisateur vers une autre application est une action volontaire de sa part.
- **Informations de paiement** : traitées par Google Play. L'application lit seulement l'état de l'achat et ne l'envoie pas à l'éditeur.

« Traitement éphémère » : répondre non pour les lignes AdMob.

## Classification du contenu (questionnaire IARC)

Catégorie : utilitaire, productivité ou autre. Violence, sexualité, langage grossier, drogues, jeux d'argent : non. Échanges entre utilisateurs, contenu publié par les utilisateurs, partage de position avec d'autres utilisateurs : non. Achats numériques : oui (suppression des publicités).

## Public visé

- Tranche d'âge proposée : 18 ans et plus.
- L'application attire-t-elle involontairement les enfants : non.

Choisir une tranche inférieure ajoute des obligations sur la publicité et le consentement. Ne le faites pas sans adapter les réglages AdMob.

## Fiche

- Catégorie : Productivité.
- Langues : `fr-FR`, `en-US`, `en-IN`. Les textes et les captures sont dans les dossiers du même nom.
- Icône : `graphics/icon-512.png`. Bannières : `graphics/banniere-1024x500-fr.png` et `graphics/banniere-1024x500-en.png`.
- Pays : tous ceux que vous choisissez. L'application n'est liée à aucun organisme officiel ; n'ajoutez pas de nom d'examen ou d'administration.
