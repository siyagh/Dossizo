package com.siyagh.dossizo.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.siyagh.dossizo.R
import com.siyagh.dossizo.core.ProcessingException
import com.siyagh.dossizo.engine.image.ImageLoader
import com.siyagh.dossizo.engine.pdf.PdfPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private const val PREVIEW_SIDE = 1_200
val PreviewMaxHeight = 320.dp

/** Charge un aperçu hors du thread principal. Null pendant le chargement ou si le fichier est illisible. */
@Composable
fun rememberPreview(path: String?, pdf: Boolean, maxSide: Int = PREVIEW_SIDE): Bitmap? {
    val bitmap by produceState<Bitmap?>(null, path, pdf, maxSide) {
        value = path?.let {
            withContext(Dispatchers.IO) {
                try {
                    if (pdf) PdfPreview.render(File(it), maxSide) else ImageLoader.preview(File(it), maxSide)
                } catch (_: ProcessingException) {
                    null
                } catch (_: OutOfMemoryError) {
                    null
                }
            }
        }
    }
    return bitmap
}

/** Proportions connues avant le chargement ; un PDF est supposé au format A4. */
fun previewRatio(width: Int, height: Int): Float =
    if (width > 0 && height > 0) width.toFloat() / height else 210f / 297f

/** [ratio] réserve la place de l'image : les boutons ne bougent pas quand elle finit de charger. */
@Composable
fun FilePreview(bitmap: Bitmap?, description: String, ratio: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().heightIn(min = 120.dp, max = PreviewMaxHeight), contentAlignment = Alignment.Center) {
        if (bitmap == null) {
            Box(Modifier.aspectRatio(ratio, matchHeightConstraintsFirst = true))
        } else {
            Image(
                bitmap.asImageBitmap(),
                description,
                Modifier
                    .aspectRatio(bitmap.width.toFloat() / bitmap.height, matchHeightConstraintsFirst = true)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant),
                contentScale = ContentScale.Fit,
            )
        }
    }
}

/** L'image « avant » est visible à gauche du curseur, l'image « après » à droite. [ratio] sert pendant le chargement. */
@Composable
fun BeforeAfterSlider(before: Bitmap?, after: Bitmap?, ratio: Float, modifier: Modifier = Modifier) {
    var position by rememberSaveable { mutableFloatStateOf(0.5f) }
    var width by remember { mutableFloatStateOf(1f) }
    val description = stringResource(R.string.compare_slider)
    val state = stringResource(R.string.compare_slider_state, (position * 100).roundToInt())
    val line = MaterialTheme.colorScheme.primary
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .heightIn(max = PreviewMaxHeight)
                .aspectRatio(after?.let { it.width.toFloat() / it.height } ?: ratio, matchHeightConstraintsFirst = true)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
                .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
                .semantics {
                    contentDescription = description
                    stateDescription = state
                    progressBarRangeInfo = ProgressBarRangeInfo(position, 0f..1f, 9)
                    setProgress {
                        position = it.coerceIn(0f, 1f)
                        true
                    }
                }
                .pointerInput(Unit) { detectTapGestures { position = (it.x / width).coerceIn(0f, 1f) } }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        position = (change.position.x / width).coerceIn(0f, 1f)
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            if (after != null) Image(after.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            if (after == null || before == null) return@Box
            Image(
                before.asImageBitmap(),
                null,
                Modifier.fillMaxSize().drawWithContent {
                    val x = size.width * position
                    clipRect(right = x) { this@drawWithContent.drawContent() }
                    drawLine(line, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
                },
                contentScale = ContentScale.Fit,
            )
            val radius = with(LocalDensity.current) { 18.dp.toPx() }
            Box(
                Modifier
                    .offset { IntOffset((width * position - radius).roundToInt(), 0) }
                    .size(36.dp)
                    .background(line, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_compare), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onPrimary)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.before), style = MaterialTheme.typography.labelLarge)
            Text(stringResource(R.string.after), style = MaterialTheme.typography.labelLarge)
        }
    }
}
