package com.siyagh.dossizo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.siyagh.dossizo.R
import com.siyagh.dossizo.core.FileNames
import com.siyagh.dossizo.core.MAX_CUSTOM_KB
import com.siyagh.dossizo.core.MIN_CUSTOM_KB
import com.siyagh.dossizo.engine.pdf.PdfLevel
import com.siyagh.dossizo.ui.LIMIT_PRESETS
import com.siyagh.dossizo.ui.LimitChoice
import com.siyagh.dossizo.ui.MAX_DIMENSION
import com.siyagh.dossizo.ui.MAX_PHOTOS
import com.siyagh.dossizo.ui.MIN_DIMENSION
import com.siyagh.dossizo.ui.SignatureOptions
import com.siyagh.dossizo.ui.SourceFile
import com.siyagh.dossizo.ui.Tool
import com.siyagh.dossizo.ui.WorkState
import com.siyagh.dossizo.ui.components.ActionBar
import com.siyagh.dossizo.ui.components.CropEditor
import com.siyagh.dossizo.ui.components.DossizoScaffold
import com.siyagh.dossizo.ui.components.FilePreview
import com.siyagh.dossizo.ui.components.Hint
import com.siyagh.dossizo.ui.components.PreviewMaxHeight
import com.siyagh.dossizo.ui.components.PrimaryButton
import com.siyagh.dossizo.ui.components.SecondaryButton
import com.siyagh.dossizo.ui.components.SectionTitle
import com.siyagh.dossizo.ui.components.TwoPane
import com.siyagh.dossizo.ui.components.WeightGauge
import com.siyagh.dossizo.ui.components.formatSize
import com.siyagh.dossizo.ui.components.joinDetails
import com.siyagh.dossizo.ui.components.previewRatio
import com.siyagh.dossizo.ui.components.rememberPreview

private val signaturePresets = listOf(140 to 60, 300 to 80, 600 to 200)

class ToolActions(
    val change: (WorkState.() -> WorkState) -> Unit,
    val changeSignature: (SignatureOptions.(SourceFile) -> SignatureOptions) -> Unit,
    val movePhoto: (index: Int, offset: Int) -> Unit,
    val rotatePhoto: (Int) -> Unit,
    val removePhoto: (Int) -> Unit,
    val addPhotos: () -> Unit,
    val process: () -> Unit,
    val back: () -> Unit,
)

@Composable
fun ToolScreen(state: WorkState, busy: Boolean, actions: ToolActions) {
    val tool = state.tool ?: return
    val action = when (tool) {
        Tool.PHOTO -> R.string.action_reduce
        Tool.PDF -> R.string.action_compress
        Tool.PHOTOS_TO_PDF -> R.string.action_create_pdf
        Tool.SIGNATURE -> R.string.action_resize
    }
    DossizoScaffold(
        title = stringResource(tool.titleRes()),
        onBack = actions.back,
        bottomBar = {
            ActionBar { PrimaryButton(stringResource(action), actions.process, enabled = state.isReady && !busy) }
        },
    ) { padding ->
        when (tool) {
            Tool.PHOTO -> TwoPane(padding, { SingleSource(state, pdf = false) }) { PhotoSettings(state, actions) }
            Tool.PDF -> TwoPane(padding, { SingleSource(state, pdf = true) }) {
                LevelSettings(state, actions)
                Hint(stringResource(R.string.pdf_text_note))
            }
            Tool.PHOTOS_TO_PDF -> TwoPane(padding, { PhotoList(state, busy, actions) }) {
                FormatSettings(state, actions)
                LevelSettings(state, actions)
            }
            Tool.SIGNATURE -> TwoPane(padding, { SignaturePreview(state, actions) }) { SignatureSettings(state, actions) }
        }
    }
}

@Composable
private fun SingleSource(state: WorkState, pdf: Boolean) {
    val source = state.source ?: return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FilePreview(rememberPreview(source.path, pdf), stringResource(R.string.preview_source), previewRatio(source.width, source.height))
        SourceDetails(source, pdf)
    }
}

@Composable
private fun SourceDetails(source: SourceFile, pdf: Boolean) {
    Column {
        // Le sélecteur de photos remplace souvent le nom par un numéro sans intérêt.
        val name = source.name?.takeIf { FileNames.base(it, "").isNotEmpty() }
        Text(name ?: stringResource(R.string.current_file), style = MaterialTheme.typography.titleMedium)
        Hint(
            joinDetails(
                formatSize(source.bytes),
                if (pdf) {
                    pluralStringResource(R.plurals.page_count, source.pages, source.pages)
                } else {
                    stringResource(R.string.dimensions, source.width, source.height)
                },
            ),
        )
    }
}

// --- Photo

@Composable
private fun PhotoSettings(state: WorkState, actions: ToolActions) {
    val source = state.source ?: return
    LimitPicker(state.photoLimit, optional = false) { actions.change { copy(photoLimit = it) } }
    state.photoLimit.bytes?.let { WeightGauge(source.bytes, it) }
    Hint(stringResource(R.string.limit_unit_note))
}

@Composable
private fun LimitPicker(choice: LimitChoice, optional: Boolean, onChange: (LimitChoice) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(stringResource(R.string.limit_title))
        ChoiceRow {
            if (optional) {
                Choice(stringResource(R.string.limit_none), !choice.custom && choice.presetKb == null) {
                    onChange(LimitChoice(presetKb = null))
                }
            }
            LIMIT_PRESETS.forEach { kb ->
                Choice(stringResource(R.string.size_kb, kb.toString()), !choice.custom && choice.presetKb == kb) {
                    onChange(LimitChoice(kb, text = choice.text))
                }
            }
            Choice(stringResource(R.string.limit_custom), choice.custom) {
                onChange(LimitChoice(presetKb = null, custom = true, text = choice.text))
            }
        }
        if (choice.custom) {
            NumberField(
                value = choice.text,
                label = stringResource(R.string.limit_custom_label),
                error = stringResource(R.string.limit_custom_error, MIN_CUSTOM_KB, MAX_CUSTOM_KB)
                    .takeIf { choice.text.isNotEmpty() && choice.isInvalid },
                maxDigits = 5,
                modifier = Modifier.fillMaxWidth(),
            ) { onChange(choice.copy(text = it)) }
        }
    }
}

@Composable
private fun ChoiceRow(content: @Composable () -> Unit) {
    FlowRow(
        Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) { content() }
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, Modifier.padding(vertical = 8.dp)) },
        leadingIcon = if (selected) {
            { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp)) }
        } else {
            null
        },
    )
}

@Composable
private fun NumberField(
    value: String,
    label: String,
    error: String?,
    maxDigits: Int,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { typed -> onChange(typed.filter { it in '0'..'9' }.take(maxDigits)) },
        label = { Text(label) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        modifier = modifier,
    )
}

// --- PDF

@Composable
private fun LevelSettings(state: WorkState, actions: ToolActions) {
    val levels = listOf(
        Triple(PdfLevel.LIGHT, R.string.level_light, R.string.level_light_hint),
        Triple(PdfLevel.BALANCED, R.string.level_balanced, R.string.level_balanced_hint),
        Triple(PdfLevel.QUALITY, R.string.level_quality, R.string.level_quality_hint),
    )
    Column {
        SectionTitle(stringResource(R.string.level_title), Modifier.padding(bottom = 4.dp))
        Column(Modifier.selectableGroup()) {
            levels.forEach { (level, title, hint) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(state.pdfLevel == level, role = Role.RadioButton) { actions.change { copy(pdfLevel = level) } }
                        .heightIn(min = 56.dp)
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(state.pdfLevel == level, onClick = null)
                    Column {
                        Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
                        Hint(stringResource(hint))
                    }
                }
            }
        }
    }
}

@Composable
private fun FormatSettings(state: WorkState, actions: ToolActions) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(stringResource(R.string.page_format))
        ChoiceRow {
            Choice(stringResource(R.string.page_a4), state.a4) { actions.change { copy(a4 = true) } }
            Choice(stringResource(R.string.page_image), !state.a4) { actions.change { copy(a4 = false) } }
        }
    }
}

@Composable
private fun PhotoList(state: WorkState, busy: Boolean, actions: ToolActions) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            SectionTitle(stringResource(R.string.photos_title))
            Hint(
                joinDetails(
                    pluralStringResource(R.plurals.photo_count, state.sources.size, state.sources.size),
                    formatSize(state.sources.sumOf { it.bytes }),
                ),
            )
        }
        val shape = MaterialTheme.shapes.large
        if (state.sources.isNotEmpty()) {
            Column(
                Modifier
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
            ) {
                state.sources.forEachIndexed { index, source ->
                    if (index > 0) HorizontalDivider()
                    androidx.compose.runtime.key(source.path) {
                        PhotoRow(index, source, last = index == state.sources.lastIndex, actions)
                    }
                }
            }
        }
        if (state.sources.size < MAX_PHOTOS) {
            SecondaryButton(
                stringResource(R.string.add_photos),
                actions.addPhotos,
                Modifier.fillMaxWidth(),
                icon = R.drawable.ic_add,
                enabled = !busy,
            )
        }
    }
}

@Composable
private fun PhotoRow(index: Int, source: SourceFile, last: Boolean, actions: ToolActions) {
    val position = index + 1
    FlowRow(
        Modifier.fillMaxWidth().padding(8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                rememberPreview(source.path, pdf = false, maxSide = 200)?.let {
                    androidx.compose.foundation.Image(
                        it.asImageBitmap(),
                        null,
                        Modifier.size(56.dp).rotate(source.rotation.toFloat()),
                        contentScale = ContentScale.Fit,
                    )
                }
            }
            Text(stringResource(R.string.photo_position, position), style = MaterialTheme.typography.bodyLarge)
        }
        Row {
            RowAction(R.drawable.ic_up, R.string.move_up, position, enabled = index > 0) { actions.movePhoto(index, -1) }
            RowAction(R.drawable.ic_down, R.string.move_down, position, enabled = !last) { actions.movePhoto(index, 1) }
            RowAction(R.drawable.ic_rotate, R.string.rotate_photo, position) { actions.rotatePhoto(index) }
            RowAction(R.drawable.ic_delete, R.string.remove_photo, position) { actions.removePhoto(index) }
        }
    }
}

@Composable
private fun RowAction(icon: Int, label: Int, position: Int, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(painterResource(icon), stringResource(label, position))
    }
}

// --- Signature

@Composable
private fun SignaturePreview(state: WorkState, actions: ToolActions) {
    val source = state.source ?: return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(stringResource(R.string.crop_title))
        val bitmap = rememberPreview(source.path, pdf = false)
        if (bitmap == null) {
            // Même cadre que l'éditeur de recadrage, pour que la suite ne bouge pas au chargement.
            Box(Modifier.fillMaxWidth().heightIn(max = PreviewMaxHeight), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .padding(horizontal = 16.dp)
                        .aspectRatio(previewRatio(source.width, source.height), matchHeightConstraintsFirst = true),
                )
            }
        } else {
            CropEditor(bitmap, state.signature.crop, { crop -> actions.changeSignature { withCrop(crop, it) } })
        }
        Hint(stringResource(R.string.crop_hint))
        SourceDetails(source, pdf = false)
    }
}

@Composable
private fun ColumnScope.SignatureSettings(state: WorkState, actions: ToolActions) {
    val options = state.signature
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(stringResource(R.string.dimensions_title))
        ChoiceRow {
            signaturePresets.forEach { (width, height) ->
                Choice("$width × $height", options.width == width && options.height == height) {
                    actions.changeSignature { copy(widthText = "$width", heightText = "$height", locked = false) }
                }
            }
        }
        val error = stringResource(R.string.dimension_error, MIN_DIMENSION, MAX_DIMENSION)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField(options.widthText, stringResource(R.string.width), error.takeIf { options.width == null }, 4, Modifier.weight(1f)) { text ->
                actions.changeSignature { withWidth(text, it) }
            }
            NumberField(options.heightText, stringResource(R.string.height), error.takeIf { options.height == null }, 4, Modifier.weight(1f)) { text ->
                actions.changeSignature { withHeight(text, it) }
            }
        }
        SwitchRow(
            stringResource(R.string.lock_ratio),
            stringResource(R.string.lock_ratio_off_note).takeIf { !options.locked },
            options.locked,
        ) { locked -> actions.changeSignature { withLock(locked, it) } }
        SwitchRow(stringResource(R.string.clean_background), stringResource(R.string.clean_background_hint), options.clean) { clean ->
            actions.changeSignature { copy(clean = clean) }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(stringResource(R.string.output_format))
        ChoiceRow {
            Choice("JPG", !options.png) { actions.changeSignature { copy(png = false) } }
            Choice("PNG", options.png) { actions.changeSignature { copy(png = true) } }
        }
    }
    LimitPicker(options.limit, optional = true) { actions.changeSignature { _ -> copy(limit = it) } }
}

@Composable
private fun SwitchRow(title: String, hint: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (hint != null) Hint(hint)
        }
        Switch(checked, onCheckedChange = null)
    }
}
