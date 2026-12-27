import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.parcelize)
}

fun propertiesOf(name: String) = Properties().apply {
    val file = rootProject.file(name)
    if (file.exists()) file.inputStream().use(::load)
}

val local = propertiesOf("local.properties")
val keystore = propertiesOf("keystore.properties")

fun secret(source: Properties, key: String, env: String): String? =
    (source.getProperty(key) ?: providers.environmentVariable(env).orNull)?.takeIf { it.isNotBlank() }

// Identifiants de démonstration publiés par Google : aucune publicité réelle.
val testAdMobAppId = "ca-app-pub-3940256099942544~3347511713"
val testInterstitialId = "ca-app-pub-3940256099942544/1033173712"

val realAdMobAppId = secret(local, "admob.appId", "DOSSIZO_ADMOB_APP_ID")
val realInterstitialId = secret(local, "admob.interstitialId", "DOSSIZO_ADMOB_INTERSTITIAL_ID")
val privacyUrl = secret(local, "privacy.url", "DOSSIZO_PRIVACY_URL")
val hasRealAds = realAdMobAppId != null && realInterstitialId != null

val storePath = secret(keystore, "storeFile", "DOSSIZO_STORE_FILE")
val storePass = secret(keystore, "storePassword", "DOSSIZO_STORE_PASSWORD")
val signingAlias = secret(keystore, "keyAlias", "DOSSIZO_KEY_ALIAS")
val signingPass = secret(keystore, "keyPassword", "DOSSIZO_KEY_PASSWORD")
val hasUploadKey = listOf(storePath, storePass, signingAlias, signingPass).all { it != null }

android {
    namespace = "com.siyagh.dossizo"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.siyagh.dossizo"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        manifestPlaceholders["admobAppId"] = testAdMobAppId
        buildConfigField("String", "INTERSTITIAL_ID", "\"$testInterstitialId\"")
        buildConfigField("String", "PRIVACY_URL", "\"${privacyUrl.orEmpty()}\"")
    }

    signingConfigs {
        if (hasUploadKey) {
            create("upload") {
                storeFile = rootProject.file(storePath!!)
                storePassword = storePass
                keyAlias = signingAlias
                keyPassword = signingPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (hasUploadKey) "upload" else "debug")
            if (hasRealAds) {
                manifestPlaceholders["admobAppId"] = realAdMobAppId!!
                buildConfigField("String", "INTERSTITIAL_ID", "\"$realInterstitialId\"")
            }
        }
    }

    androidResources {
        localeFilters += listOf("en", "fr")
    }

    bundle {
        // La langue se choisit dans l'application : chaque téléphone doit recevoir les deux.
        language { enableSplit = false }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += listOf("META-INF/versions/9/OSGI-INF/**", "META-INF/DEPENDENCIES")
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkReleaseBuilds = true
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.androidx.core)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.exifinterface)
    implementation(libs.coroutines.android)
    implementation(libs.pdfbox.android)
    implementation(libs.play.services.ads)
    implementation(libs.ump)
    implementation(libs.billing)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.uiautomator)
    debugImplementation(libs.compose.ui.test.manifest)
}

val publicationProblems = buildList {
    if (!hasRealAds) add("identifiants AdMob absents (admob.appId et admob.interstitialId dans local.properties)")
    if (!hasUploadKey) add("clé de signature absente (keystore.properties)")
    if (privacyUrl == null) add("adresse de la politique de confidentialité absente (privacy.url dans local.properties)")
}

val warnTestConfiguration = tasks.register("warnTestConfiguration") {
    val problems = publicationProblems
    doLast {
        if (problems.isNotEmpty()) {
            logger.warn(
                "AVERTISSEMENT : build release de VÉRIFICATION, à ne pas publier.\n" +
                    problems.joinToString("\n") { " - $it" },
            )
        }
    }
}

val checkPublicationConfig = tasks.register("checkPublicationConfig") {
    group = "publishing"
    description = "Vérifie que les identifiants réels et la clé de signature sont configurés."
    val problems = publicationProblems
    doLast {
        if (problems.isNotEmpty()) {
            throw GradleException(
                "Publication impossible :\n" + problems.joinToString("\n") { " - $it" } +
                    "\nVoir A_FAIRE_MANUELLEMENT.md.",
            )
        }
    }
}

tasks.register("bundleForPlay") {
    group = "publishing"
    description = "Construit l'AAB destiné à Google Play. Échoue si la configuration est incomplète."
    dependsOn(checkPublicationConfig, "bundleRelease")
}

tasks.configureEach {
    if (name == "preReleaseBuild") {
        dependsOn(warnTestConfiguration)
        mustRunAfter(checkPublicationConfig)
    }
}
