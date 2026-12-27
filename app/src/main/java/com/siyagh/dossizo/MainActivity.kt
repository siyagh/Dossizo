package com.siyagh.dossizo

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.siyagh.dossizo.data.ThemeChoice
import com.siyagh.dossizo.ui.DossizoRoot
import com.siyagh.dossizo.ui.WorkViewModel
import com.siyagh.dossizo.ui.theme.DossizoTheme
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private val app get() = application as DossizoApp
    private val work: WorkViewModel by viewModels { WorkViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) receive(intent)
        lifecycleScope.launch { app.ads.requestConsent(this@MainActivity) }
        setContent {
            val theme by app.preferences.theme.collectAsStateWithLifecycle(null)
            // Lecture de quelques millisecondes : le fond de la fenêtre reste affiché entre-temps.
            val choice = theme ?: return@setContent
            val dark = when (choice) {
                ThemeChoice.SYSTEM -> isSystemInDarkTheme()
                ThemeChoice.LIGHT -> false
                ThemeChoice.DARK -> true
            }
            LaunchedEffect(dark) {
                val transparent = android.graphics.Color.TRANSPARENT
                val style = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, SCRIM)
                enableEdgeToEdge(style, style)
            }
            DossizoTheme(dark) { DossizoRoot(this, app, work, choice) }
        }
    }

    override fun onResume() {
        super.onResume()
        app.scope.launch { app.billing.refresh() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receive(intent)
    }

    private fun receive(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        // Rouvrir l'application depuis les tâches récentes ne doit pas rejouer un ancien partage.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: return
        work.receive(uri, intent.type)
    }

    private companion object {
        /** Voile des anciennes barres de navigation, qui ne savent pas afficher d'icônes sombres. */
        const val SCRIM = 0x801F2A44.toInt()
    }
}
