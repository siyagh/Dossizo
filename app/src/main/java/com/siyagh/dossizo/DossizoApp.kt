package com.siyagh.dossizo

import android.app.Application
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import com.siyagh.dossizo.ads.AdManager
import com.siyagh.dossizo.billing.BillingRepository
import com.siyagh.dossizo.data.AppPreferences
import com.siyagh.dossizo.data.FileStore
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class DossizoApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val files by lazy { FileStore(this) }
    val preferences by lazy { AppPreferences(this) }
    val billing by lazy { BillingRepository(this, preferences, scope) }
    val ads by lazy { AdManager(this, preferences, billing, scope) }

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(this)
    }

    /** Avant Android 13, le contexte de l'application ignore la langue choisie dans les paramètres. */
    fun localizedString(@StringRes id: Int): String {
        val locale = AppCompatDelegate.getApplicationLocales()[0] ?: return getString(id)
        val configuration = Configuration(resources.configuration).apply { setLocale(locale) }
        return createConfigurationContext(configuration).getString(id)
    }
}
