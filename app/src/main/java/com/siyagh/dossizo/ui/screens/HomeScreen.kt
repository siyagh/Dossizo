package com.siyagh.dossizo.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.siyagh.dossizo.R
import com.siyagh.dossizo.ui.Tool
import com.siyagh.dossizo.ui.components.DossizoScaffold
import com.siyagh.dossizo.ui.components.Hint
import com.siyagh.dossizo.ui.components.ScrollingColumn

private data class ToolEntry(val tool: Tool, val icon: Int, val title: Int, val hint: Int)

private val entries = listOf(
    ToolEntry(Tool.PHOTO, R.drawable.ic_photo, R.string.tool_photo, R.string.tool_photo_hint),
    ToolEntry(Tool.PDF, R.drawable.ic_pdf, R.string.tool_pdf, R.string.tool_pdf_hint),
    ToolEntry(Tool.PHOTOS_TO_PDF, R.drawable.ic_photos_pdf, R.string.tool_photos_pdf, R.string.tool_photos_pdf_hint),
    ToolEntry(Tool.SIGNATURE, R.drawable.ic_signature, R.string.tool_signature, R.string.tool_signature_hint),
)

fun Tool.titleRes(): Int = entries.first { it.tool == this }.title

@Composable
fun HomeScreen(onTool: (Tool) -> Unit, onSettings: () -> Unit) {
    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { padding ->
        ScrollingColumn(Modifier.padding(padding)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.app_name),
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                )
                IconButton(onClick = onSettings) {
                    Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings))
                }
            }
            Text(stringResource(R.string.tagline), style = MaterialTheme.typography.titleLarge)
            ToolList(entries, onTool)
            Hint(stringResource(R.string.privacy_promise))
        }
    }
}

/** Une image reçue d'une autre application peut servir à trois outils. */
@Composable
fun ReceivedScreen(onTool: (Tool) -> Unit, onBack: () -> Unit) {
    DossizoScaffold(stringResource(R.string.received_title), onBack) { padding ->
        ScrollingColumn(Modifier.padding(padding)) {
            ToolList(entries.filter { it.tool != Tool.PDF }, onTool)
        }
    }
}

@Composable
private fun ToolList(tools: List<ToolEntry>, onTool: (Tool) -> Unit) {
    val shape = MaterialTheme.shapes.large
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        tools.forEachIndexed { index, entry ->
            if (index > 0) HorizontalDivider()
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { onTool(entry.tool) }
                    .heightIn(min = 84.dp)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(entry.icon), null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.secondary)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(entry.title), style = MaterialTheme.typography.titleMedium)
                    Hint(stringResource(entry.hint))
                }
                Icon(painterResource(R.drawable.ic_chevron), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
