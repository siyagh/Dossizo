# À faire manuellement

Ces étapes demandent votre identité, un compte ou un contrat. Elles sont dans l'ordre conseillé.

## 1. Vérifier le nom

Cherchez « Dossizo » et les noms proches sur Google Play, dans la base de l'INPI et dans TMview (EUIPO). Aucune recherche de marque n'a été faite.

## 2. Comptes Google

1. Ouvrez un compte développeur Google Play (frais d'inscription uniques) et terminez la vérification d'identité.
2. Créez le profil de paiement marchand dans la Play Console. Il est nécessaire pour vendre « Sans pub ».
3. Ouvrez un compte AdMob.

## 3. Politique de confidentialité

1. Complétez tous les champs `[À COMPLÉTER]` et `[TO COMPLETE]` dans `play-store/confidentialite/`.
2. Faites relire le texte si vous avez un doute juridique.
3. Publiez les deux versions sur une page publique, sans connexion requise.
4. Ajoutez l'adresse dans `local.properties` :

   ```properties
   privacy.url=https://…
   ```

## 4. AdMob

1. Créez l'application Android `com.siyagh.dossizo`, puis un bloc d'annonces **interstitiel**.
2. Ajoutez les deux identifiants dans `local.properties` :

   ```properties
   admob.appId=ca-app-pub-…~…
   admob.interstitialId=ca-app-pub-…/…
   ```

3. Dans Confidentialité et messages, créez et publiez le message pour l'EEE, le Royaume-Uni et la Suisse. Sans ce message, aucune publicité ne s'affichera dans ces pays.
4. Déclarez vos téléphones comme appareils de test. Ne touchez jamais vos propres publicités réelles.
5. Après la publication, associez l'application à sa fiche Google Play. Ajoutez le fichier `app-ads.txt` au site indiqué dans la fiche.

## 5. Clé de signature

Créez la clé d'envoi **hors du dossier du projet**, dans PowerShell :

```powershell
keytool -genkeypair -v -keystore "$HOME\cles\dossizo-upload.jks" -alias dossizo -keyalg RSA -keysize 4096 -validity 10000
```

`keytool` est fourni avec le JDK (dossier `bin`). Créez d'abord le dossier `cles`. Ajoutez ensuite un fichier `keystore.properties` à la racine du projet ; Git l'ignore déjà :

```properties
storeFile=C:/Users/VOTRE_NOM/cles/dossizo-upload.jks
storePassword=…
keyAlias=dossizo
keyPassword=…
```

Sauvegardez le fichier `.jks` à deux endroits distincts, par exemple un disque chiffré et un coffre-fort numérique. Gardez les mots de passe dans un gestionnaire de mots de passe. Lors du premier envoi, activez la signature d'application par Google Play : si la clé d'envoi est perdue, Google peut alors la remplacer.

## 6. Construire l'AAB de publication

```powershell
.\gradlew :app:bundleForPlay
```

La commande échoue avec la liste des éléments manquants tant que les étapes 3 à 5 ne sont pas terminées. Le fichier à envoyer est `app/build/outputs/bundle/release/app-release.aab`.

L'AAB construit sans ces réglages contient les identifiants publicitaires de test et une signature de débogage. **Ne l'envoyez pas.**

Pour chaque nouvel envoi, augmentez `versionCode` dans `app/build.gradle.kts`.

## 7. Play Console

1. Créez l'application, gratuite, avec les textes et images de `play-store/`.
2. Remplissez les déclarations avec `play-store/reponses-play-console.md`, après relecture.
3. Envoyez l'AAB dans une version de test.
4. Créez le produit ponctuel `remove_ads`, non consommable, au prix de base de 2,99 €. Activez-le. L'application affiche le prix fourni par Google Play.

## 8. Test fermé

1. Pour un compte personnel récent, Google demande au moins 12 testeurs inscrits pendant 14 jours consécutifs. Vérifiez la règle affichée dans votre console.
2. Ajoutez votre adresse aux testeurs de licence pour essayer l'achat sans être débité.
3. Faites les contrôles ci-dessous, puis demandez l'accès à la production.

## 9. Contrôles à faire sur de vrais téléphones

Ils n'ont pas pu être faits pendant le développement :

- [ ] Durée de réduction d'une photo de 12 Mpx sur un téléphone d'entrée de gamme.
- [ ] Photos HEIC et photos prises avec l'appareil, en portrait et en paysage.
- [ ] Achat, paiement en attente, restauration et remboursement de « Sans pub ».
- [ ] Formulaire de consentement en Europe et modification du choix dans les paramètres.
- [ ] Parcours complet avec TalkBack.
- [ ] Envoi d'un résultat dans un vrai formulaire en ligne.
- [ ] Rapport de pré-lancement de la Play Console.
