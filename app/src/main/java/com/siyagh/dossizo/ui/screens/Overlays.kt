package com.siyagh.dossizo.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.siyagh.dossizo.R
import com.siyagh.dossizo.core.MAX_CUSTOM_KB
import com.siyagh.dossizo.core.ProcessingException
import com.siyagh.dossizo.ui.Busy
import com.siyagh.dossizo.ui.Problem
import com.siyagh.dossizo.ui.components.SecondaryButton

/** Écran de traitement, affiché seulement au-delà de 300 ms. */
@Composable
fun ProcessingScreen(busy: Busy, onCancel: () -> Unit) {
    BackHandler(onBack = onCancel)
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            // Empêche d'atteindre l'écran recouvert.
            .clickable(remember { MutableInteractionSource() }, indication = null, enabled = false) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 360.dp).fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Text(
                stringResource(if (busy.importing) R.string.importing else R.string.processing),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleLarge,
            )
            if (busy.progress == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(progress = { busy.progress }, Modifier.fillMaxWidth())
            }
            SecondaryButton(stringResource(R.string.cancel), onCancel)
        }
    }
}

@Composable
fun ProblemDialog(problem: Problem, onDismiss: () -> Unit, onUseLimit: (Int) -> Unit, onCompressSigned: () -> Unit) {
    when (problem) {
        Problem.SaveFailed -> Message(R.string.error_save_title, stringResource(R.string.error_save_body), onDismiss)
        Problem.TooManyPhotos -> Message(R.string.tool_photos_pdf, stringResource(R.string.photos_limit_reached), onDismiss)
        is Problem.Processing -> when (val cause = problem.cause) {
            is ProcessingException.UnreadableImage ->
                Message(R.string.error_unreadable_title, stringResource(R.string.error_unreadable_body), onDismiss)
            is ProcessingException.SourceUnavailable ->
                Message(R.string.error_source_title, stringResource(R.string.error_source_body), onDismiss)
            is ProcessingException.StorageFull ->
                Message(R.string.error_storage_title, stringResource(R.string.error_storage_body), onDismiss)
            is ProcessingException.TooLarge ->
                Message(R.string.error_large_title, stringResource(R.string.error_large_body), onDismiss)
            is ProcessingException.PdfProtected ->
                Message(R.string.error_protected_title, stringResource(R.string.error_protected_body), onDismiss)
            is ProcessingException.PdfCorrupted ->
                Message(R.string.error_corrupted_title, stringResource(R.string.error_corrupted_body), onDismiss)
            is ProcessingException.PdfSigned -> Message(
                R.string.error_signed_title,
                stringResource(R.string.error_signed_body),
                onDismiss,
                stringResource(R.string.error_signed_confirm),
                onCompressSigned,
            )
            is ProcessingException.LimitUnreachable -> LimitMessage(
                R.string.error_limit_title,
                stringResource(R.string.error_limit_body, cause.smallestKb),
                cause.smallestKb,
                onDismiss,
                onUseLimit,
            )
            is ProcessingException.SignatureLimitUnreachable -> LimitMessage(
                R.string.error_signature_title,
                stringResource(
                    if (cause.png) R.string.error_signature_png_body else R.string.error_signature_jpg_body,
                    cause.smallestKb,
                ),
                cause.smallestKb,
                onDismiss,
                onUseLimit,
            )
        }
    }
}

@Composable
private fun LimitMessage(title: Int, body: String, kb: Int, onDismiss: () -> Unit, onUseLimit: (Int) -> Unit) {
    val usable = kb.coerceAtLeast(com.siyagh.dossizo.core.MIN_CUSTOM_KB)
    if (usable > MAX_CUSTOM_KB) {
        Message(title, body, onDismiss)
    } else {
        Message(title, body, onDismiss, stringResource(R.string.error_limit_use, usable)) { onUseLimit(usable) }
    }
}

@Composable
private fun Message(title: Int, body: String, onDismiss: () -> Unit, action: String? = null, onAction: () -> Unit = {}) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Text(body) },
        confirmButton = {
            if (action == null) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) }
            } else {
                TextButton(onClick = onAction) { Text(action) }
            }
        },
        dismissButton = action?.let { { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } } },
    )
}
