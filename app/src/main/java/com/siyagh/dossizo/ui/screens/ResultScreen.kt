package com.siyagh.dossizo.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.siyagh.dossizo.R
import com.siyagh.dossizo.core.savedPercent
import com.siyagh.dossizo.ui.ResultNote
import com.siyagh.dossizo.ui.WorkResult
import com.siyagh.dossizo.ui.components.ActionBar
import com.siyagh.dossizo.ui.components.BeforeAfterSlider
import com.siyagh.dossizo.ui.components.DossizoScaffold
import com.siyagh.dossizo.ui.components.FilePreview
import com.siyagh.dossizo.ui.components.GaugeBar
import com.siyagh.dossizo.ui.components.Hint
import com.siyagh.dossizo.ui.components.Notice
import com.siyagh.dossizo.ui.components.PrimaryButton
import com.siyagh.dossizo.ui.components.SecondaryButton
import com.siyagh.dossizo.ui.components.TwoPane
import com.siyagh.dossizo.ui.components.WeightGauge
import com.siyagh.dossizo.ui.components.formatSize
import com.siyagh.dossizo.ui.components.joinDetails
import com.siyagh.dossizo.ui.components.previewRatio
import com.siyagh.dossizo.ui.components.rememberPreview
import com.siyagh.dossizo.ui.theme.tabular

/** Au-delà, deux boutons côte à côte couperaient leur texte. */
private const val LARGE_TEXT = 1.3f

@Composable
fun ResultScreen(
    result: WorkResult,
    justSaved: Boolean,
    onSavedShown: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onChangeSettings: () -> Unit,
    onLeave: () -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val leave = { if (result.delivered) onLeave() else confirming = true }
    BackHandler(onBack = leave)

    val snackbar = remember { SnackbarHostState() }
    val savedText = stringResource(R.string.saved)
    LaunchedEffect(justSaved) {
        if (justSaved) {
            snackbar.showSnackbar(savedText)
            onSavedShown()
        }
    }

    DossizoScaffold(
        title = stringResource(R.string.result_title),
        onBack = leave,
        snackbar = snackbar,
        bottomBar = {
            val saveText = stringResource(if (result.delivered) R.string.save_again else R.string.save)
            ActionBar {
                if (LocalDensity.current.fontScale > LARGE_TEXT) {
                    PrimaryButton(saveText, onSave)
                    SecondaryButton(stringResource(R.string.share), onShare, Modifier.fillMaxWidth(), icon = R.drawable.ic_share)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PrimaryButton(saveText, onSave, Modifier.weight(3f))
                        SecondaryButton(
                            stringResource(R.string.share),
                            onShare,
                            Modifier.weight(2f).heightIn(min = 52.dp),
                            icon = R.drawable.ic_share,
                        )
                    }
                }
            }
        },
    ) { padding ->
        TwoPane(padding, { ResultPreview(result) }) {
            when (result.note) {
                ResultNote.ALREADY_COMPLIANT -> Notice(stringResource(R.string.note_already_compliant))
                ResultNote.ALREADY_OPTIMIZED -> Notice(stringResource(R.string.note_already_optimized))
                ResultNote.NONE -> Unit
            }
            if (result.limitBytes != null) {
                WeightGauge(result.bytes, result.limitBytes, stamped = result.meetsLimit)
            } else {
                SavingGauge(result)
            }
            Comparison(result)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(stringResource(R.string.change_settings), onChangeSettings)
                SecondaryButton(stringResource(R.string.new_file), leave)
            }
        }
    }

    if (confirming) {
        LeaveDialog(
            onLeave = {
                confirming = false
                onLeave()
            },
            onStay = { confirming = false },
        )
    }
}

@Composable
fun LeaveDialog(onLeave: () -> Unit, onStay: () -> Unit) {
    AlertDialog(
        onDismissRequest = onStay,
        title = { Text(stringResource(R.string.leave_title)) },
        text = { Text(stringResource(R.string.leave_body)) },
        confirmButton = { TextButton(onClick = onLeave) { Text(stringResource(R.string.leave_confirm)) } },
        dismissButton = { TextButton(onClick = onStay) { Text(stringResource(R.string.leave_stay)) } },
    )
}

@Composable
private fun ResultPreview(result: WorkResult) {
    val after = rememberPreview(result.path, result.isPdf)
    val before = rememberPreview(result.beforePath, result.isPdf)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val ratio = previewRatio(result.width, result.height)
        if (result.beforePath != null) {
            BeforeAfterSlider(before, after, ratio)
        } else {
            FilePreview(after, stringResource(R.string.result_preview), ratio)
        }
        if (result.isPdf) Hint(stringResource(R.string.first_page))
    }
}

/** Sans limite imposée, la jauge compare au poids d'origine et ne pose pas de tampon. */
@Composable
private fun SavingGauge(result: WorkResult) {
    val percent = savedPercent(result.beforeBytes, result.bytes)
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(formatSize(result.bytes), style = MaterialTheme.typography.titleLarge.tabular)
        if (percent > 0) {
            GaugeBar(result.bytes.toFloat() / result.beforeBytes, false, colors.secondary, colors.surfaceVariant, colors.onSurface)
        }
        Hint(
            joinDetails(
                stringResource(R.string.gauge_original, formatSize(result.beforeBytes)),
                if (percent > 0) stringResource(R.string.saved_percent, percent) else stringResource(R.string.not_lighter),
            ),
        )
    }
}

@Composable
private fun Comparison(result: WorkResult) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val pages = if (result.isPdf) pluralStringResource(R.plurals.page_count, result.pages, result.pages) else null
        ComparisonRow(
            stringResource(R.string.before),
            joinDetails(
                formatSize(result.beforeBytes),
                if (result.beforeWidth > 0) stringResource(R.string.dimensions, result.beforeWidth, result.beforeHeight) else null,
            ),
            FontWeight.Normal,
        )
        ComparisonRow(
            stringResource(R.string.after),
            joinDetails(
                formatSize(result.bytes),
                pages ?: stringResource(R.string.dimensions, result.width, result.height),
            ),
            FontWeight.SemiBold,
        )
    }
}

@Composable
private fun ComparisonRow(label: String, value: String, weight: FontWeight) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(3f), style = MaterialTheme.typography.bodyLarge.tabular, fontWeight = weight)
    }
}
