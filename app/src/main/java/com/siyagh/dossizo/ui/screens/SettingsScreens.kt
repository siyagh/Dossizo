package com.siyagh.dossizo.ui.screens

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.siyagh.dossizo.BuildConfig
import com.siyagh.dossizo.R
import com.siyagh.dossizo.billing.Entitlements
import com.siyagh.dossizo.billing.OfferMessage
import com.siyagh.dossizo.billing.OfferState
import com.siyagh.dossizo.data.ThemeChoice
import com.siyagh.dossizo.ui.components.DossizoScaffold
import com.siyagh.dossizo.ui.components.Hint
import com.siyagh.dossizo.ui.components.Notice
import com.siyagh.dossizo.ui.components.PrimaryButton
import com.siyagh.dossizo.ui.components.ScrollingColumn
import com.siyagh.dossizo.ui.components.SecondaryButton
import com.siyagh.dossizo.ui.components.SectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val languages = listOf("" to R.string.language_system, "en" to R.string.language_en, "fr" to R.string.language_fr)
private val themes = listOf(
    ThemeChoice.SYSTEM to R.string.theme_system,
    ThemeChoice.LIGHT to R.string.theme_light,
    ThemeChoice.DARK to R.string.theme_dark,
)

@Composable
fun SettingsScreen(
    theme: ThemeChoice,
    adsRemoved: Boolean,
    showAdChoices: Boolean,
    onTheme: (ThemeChoice) -> Unit,
    onOffer: () -> Unit,
    onAdChoices: () -> Unit,
    onPrivacy: () -> Unit,
    onLicenses: () -> Unit,
    onBack: () -> Unit,
) {
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    val language = AppCompatDelegate.getApplicationLocales()[0]?.language.orEmpty().takeIf { it == "fr" || it == "en" }.orEmpty()
    DossizoScaffold(stringResource(R.string.settings), onBack) { padding ->
        ScrollingColumn(Modifier.padding(padding)) {
            Column {
                SettingRow(stringResource(R.string.language), stringResource(languages.first { it.first == language }.second)) { dialog = "language" }
                SettingRow(stringResource(R.string.theme), stringResource(themes.first { it.first == theme }.second)) { dialog = "theme" }
                SettingRow(
                    stringResource(R.string.remove_ads),
                    stringResource(if (adsRemoved) R.string.remove_ads_active else R.string.remove_ads_hint),
                    onClick = onOffer,
                )
                if (showAdChoices) {
                    SettingRow(stringResource(R.string.ad_choices), stringResource(R.string.ad_choices_hint), onClick = onAdChoices)
                }
                SettingRow(stringResource(R.string.privacy), stringResource(R.string.privacy_promise), onClick = onPrivacy)
                SettingRow(stringResource(R.string.licenses), null, onClick = onLicenses)
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.version), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Hint(BuildConfig.VERSION_NAME)
                }
            }
        }
    }
    when (dialog) {
        "language" -> ChoiceDialog(stringResource(R.string.language), languages, language, { dialog = null }) { tag ->
            dialog = null
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
        }
        "theme" -> ChoiceDialog(stringResource(R.string.theme), themes, theme, { dialog = null }) {
            dialog = null
            onTheme(it)
        }
    }
}

@Composable
private fun SettingRow(title: String, value: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 64.dp).padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (value != null) Hint(value)
        }
        Icon(painterResource(R.drawable.ic_chevron), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HorizontalDivider()
}

@Composable
private fun <T> ChoiceDialog(title: String, choices: List<Pair<T, Int>>, selected: T, onDismiss: () -> Unit, onSelect: (T) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                choices.forEach { (value, label) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(value == selected, role = Role.RadioButton) { onSelect(value) }
                            .heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(value == selected, onClick = null)
                        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun OfferScreen(
    offer: OfferState,
    entitlements: Entitlements,
    onLoad: () -> Unit,
    onBuy: () -> Unit,
    onRestore: () -> Unit,
    onBack: () -> Unit,
) {
    LaunchedEffect(Unit) { onLoad() }
    DossizoScaffold(stringResource(R.string.remove_ads), onBack) { padding ->
        ScrollingColumn(Modifier.padding(padding)) {
            if (entitlements.adsRemoved) {
                Notice(stringResource(R.string.offer_active))
                return@ScrollingColumn
            }
            SectionTitle(stringResource(R.string.offer_title))
            Text(stringResource(R.string.offer_body), style = MaterialTheme.typography.bodyLarge)
            val message = when {
                entitlements.pending.isNotEmpty() -> R.string.offer_pending
                else -> when (offer.message) {
                    OfferMessage.PENDING -> R.string.offer_pending
                    OfferMessage.FAILED -> R.string.offer_failed
                    OfferMessage.STORE_UNAVAILABLE -> R.string.offer_unavailable
                    OfferMessage.NOTHING_TO_RESTORE -> R.string.offer_nothing
                    OfferMessage.RESTORED -> R.string.offer_restored
                    OfferMessage.PURCHASED -> R.string.offer_active
                    null -> null
                }
            }
            if (message != null) Notice(stringResource(message), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            when {
                offer.loading -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                offer.price != null -> PrimaryButton(
                    stringResource(R.string.offer_buy, offer.price),
                    onBuy,
                    enabled = entitlements.pending.isEmpty(),
                )
                else -> PrimaryButton(stringResource(R.string.offer_retry), onLoad)
            }
            SecondaryButton(stringResource(R.string.offer_restore), onRestore, Modifier.fillMaxWidth(), enabled = !offer.loading)
        }
    }
}

@Composable
fun PrivacyScreen(onOpenPolicy: () -> Unit, onBack: () -> Unit) {
    DossizoScaffold(stringResource(R.string.privacy), onBack) { padding ->
        ScrollingColumn(Modifier.padding(padding)) {
            Section(R.string.privacy_files_title, R.string.privacy_files_body)
            Section(R.string.privacy_ads_title, R.string.privacy_ads_body)
            Section(R.string.privacy_purchase_title, R.string.privacy_purchase_body)
            // L'adresse est obligatoire pour l'AAB destiné à Google Play (tâche bundleForPlay).
            if (BuildConfig.PRIVACY_URL.isNotEmpty()) {
                SecondaryButton(stringResource(R.string.privacy_online), onOpenPolicy, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Section(title: Int, body: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(stringResource(title))
        Text(stringResource(body), style = MaterialTheme.typography.bodyLarge)
    }
}

private val libraries = listOf(
    "AndroidX, Jetpack Compose, Material 3" to "Apache License 2.0",
    "Kotlin, kotlinx.coroutines" to "Apache License 2.0",
    "PdfBox-Android, Apache PDFBox" to "Apache License 2.0",
    "Bouncy Castle" to "MIT License",
)

@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val resources = LocalResources.current
    val texts by produceState(emptyList()) {
        value = withContext(Dispatchers.IO) {
            listOf(R.raw.license_apache, R.raw.license_bouncycastle).map { id ->
                resources.openRawResource(id).bufferedReader().use { it.readText().trim() }
            }
        }
    }
    DossizoScaffold(stringResource(R.string.licenses), onBack) { padding ->
        ScrollingColumn(Modifier.padding(padding)) {
            Text(stringResource(R.string.licenses_intro), style = MaterialTheme.typography.bodyLarge)
            libraries.forEach { (name, license) ->
                Column {
                    Text(name, style = MaterialTheme.typography.titleMedium)
                    Hint(license)
                }
            }
            Hint(stringResource(R.string.licenses_google))
            texts.forEach {
                HorizontalDivider()
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
