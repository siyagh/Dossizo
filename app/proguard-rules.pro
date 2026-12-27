# Décodeur JPEG 2000 facultatif de PdfBox-Android, non inclus : ces images restent intactes.
-dontwarn com.gemalto.jp2.**
# Classes de BouncyCastle propres au JDK de bureau.
-dontwarn javax.naming.**
# WorkManager, utilisé par Google Mobile Ads, crée sa base Room par réflexion.
# Ses anciennes règles ne protègent pas ce constructeur : sans cette ligne, l'application plante au lancement.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class * extends androidx.work.InputMerger { <init>(); }
-keep class * extends androidx.work.ListenableWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }
