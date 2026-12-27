package com.siyagh.dossizo.ads

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.siyagh.dossizo.BuildConfig
import com.siyagh.dossizo.billing.BillingRepository
import com.siyagh.dossizo.data.AppPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.TimeZone

/** Consentement, préchargement et affichage de l'interstitiel. Toutes les méthodes s'appellent sur le thread principal. */
class AdManager(
    private val context: Context,
    private val preferences: AppPreferences,
    private val billing: BillingRepository,
    private val scope: CoroutineScope,
) {
    private val consent: ConsentInformation = UserMessagingPlatform.getConsentInformation(context)
    private var initialized = false
    private var loading = false
    private var ad: InterstitialAd? = null
    private var loadedAt = 0L

    private val _privacyOptionsRequired = MutableStateFlow(false)
    val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptionsRequired.asStateFlow()

    private val adsRemoved get() = billing.entitlements.value?.adsRemoved ?: true

    /** Demande le consentement si la région l'exige. Un acheteur « Sans pub » n'est jamais sollicité. */
    suspend fun requestConsent(activity: Activity) {
        billing.awaitFirstCheck()
        if (adsRemoved || activity.isFinishing || activity.isDestroyed) return
        consent.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            {
                updatePrivacyOptions()
                if (!activity.isFinishing && !activity.isDestroyed) {
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { updatePrivacyOptions() }
                }
            },
            { updatePrivacyOptions() },
        )
    }

    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) {
            // Une publicité chargée avec l'ancien choix ne doit plus être affichée.
            ad = null
            updatePrivacyOptions()
        }
    }

    /** À appeler pendant un traitement : la publicité sera prête, ou ignorée. */
    fun preload() {
        scope.launch {
            val now = System.currentTimeMillis()
            val history = AdPolicy.repairClock(preferences.adHistory(), now)
            if (AdPolicy.shouldPreload(history, now, today(now))) load()
        }
    }

    suspend fun onOperationCompleted() = preferences.updateAdHistory(AdPolicy::onOperationCompleted)

    /** À appeler uniquement quand l'utilisateur quitte un résultat enregistré ou partagé. */
    suspend fun showIfAllowed(activity: Activity) {
        val now = System.currentTimeMillis()
        preferences.updateAdHistory { AdPolicy.repairClock(it, now) }
        val ready = ad?.takeIf { SystemClock.elapsedRealtime() - loadedAt < AD_LIFETIME_MS }
        if (ready == null || adsRemoved || !consent.canRequestAds()) return
        if (!AdPolicy.canShow(preferences.adHistory(), now, today(now))) return
        ad = null
        ready.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                scope.launch { preferences.updateAdHistory { AdPolicy.onAdShown(it, now, today(now)) } }
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) = Unit
        }
        ready.show(activity)
    }

    private suspend fun load() {
        if (adsRemoved) ad = null
        if (adsRemoved || loading || !consent.canRequestAds()) return
        if (ad != null && SystemClock.elapsedRealtime() - loadedAt < AD_LIFETIME_MS) return
        loading = true
        if (!initialized) {
            withContext(Dispatchers.IO) { MobileAds.initialize(context) }
            initialized = true
        }
        InterstitialAd.load(
            context,
            BuildConfig.INTERSTITIAL_ID,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(loaded: InterstitialAd) {
                    loading = false
                    loadedAt = SystemClock.elapsedRealtime()
                    ad = loaded
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    loading = false
                    ad = null
                }
            },
        )
    }

    private fun updatePrivacyOptions() {
        _privacyOptionsRequired.value =
            consent.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    }

    private fun today(now: Long): Long = (now + TimeZone.getDefault().getOffset(now)) / MILLIS_PER_DAY

    private companion object {
        const val AD_LIFETIME_MS = 55 * 60_000L
        const val MILLIS_PER_DAY = 86_400_000L
    }
}
