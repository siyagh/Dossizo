package com.siyagh.dossizo

import android.app.Application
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
}
