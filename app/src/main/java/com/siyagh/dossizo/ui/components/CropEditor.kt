package com.siyagh.dossizo.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import com.siyagh.dossizo.R
import com.siyagh.dossizo.ui.Crop
import kotlin.math.abs

private const val MIN_SPAN = 0.05f

private data class Grip(val left: Boolean, val top: Boolean, val right: Boolean, val bottom: Boolean) {
    val movesAll get() = !left && !top && !right && !bottom
}

@Composable
fun CropEditor(bitmap: Bitmap, crop: Crop, onChange: (Crop) -> Unit, modifier: Modifier = Modifier) {
    val current by rememberUpdatedState(crop)
    val update by rememberUpdatedState(onChange)
    val accent = MaterialTheme.colorScheme.secondary
    Box(modifier.fillMaxWidth().heightIn(max = PreviewMaxHeight), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .padding(horizontal = 16.dp)
                .aspectRatio(bitmap.width.toFloat() / bitmap.height, matchHeightConstraintsFirst = true)
                .systemGestureExclusion()
                .pointerInput(Unit) {
                    var grip: Grip? = null
                    detectDragGestures(
                        onDragStart = { grip = gripAt(it, current, size.width.toFloat(), size.height.toFloat(), 32.dp.toPx()) },
                    ) { change, drag ->
                        change.consume()
                        grip?.let { update(current.dragged(it, drag.x / size.width, drag.y / size.height)) }
                    }
                },
        ) {
            Image(bitmap.asImageBitmap(), stringResource(R.string.preview_source), Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            Canvas(Modifier.fillMaxSize()) { drawCrop(crop, accent) }
            EdgeControl(R.string.crop_left, crop.left, 0f..(crop.right - MIN_SPAN), BiasAlignment(-1f, 0f)) { onChange(crop.copy(left = it)) }
            EdgeControl(R.string.crop_top, crop.top, 0f..(crop.bottom - MIN_SPAN), BiasAlignment(0f, -1f)) { onChange(crop.copy(top = it)) }
            EdgeControl(R.string.crop_right, crop.right, (crop.left + MIN_SPAN)..1f, BiasAlignment(1f, 0f)) { onChange(crop.copy(right = it)) }
            EdgeControl(R.string.crop_bottom, crop.bottom, (crop.top + MIN_SPAN)..1f, BiasAlignment(0f, 1f)) { onChange(crop.copy(bottom = it)) }
        }
    }
}

/** Zone sans dessin : elle rend chaque bord réglable avec TalkBack. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.EdgeControl(
    label: Int,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    alignment: Alignment,
    onChange: (Float) -> Unit,
) {
    val description = stringResource(label)
    Box(
        Modifier.align(alignment).size(48.dp).semantics {
            contentDescription = description
            progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(range), 0f..1f, 19)
            setProgress {
                onChange(it.coerceIn(range))
                true
            }
        },
    )
}

private fun gripAt(point: Offset, crop: Crop, width: Float, height: Float, reach: Float): Grip? {
    val area = Rect(crop.left * width, crop.top * height, crop.right * width, crop.bottom * height)
    if (!area.inflate(reach).contains(point)) return null
    // Sur une petite zone, la portée diminue pour qu'on puisse encore la déplacer par le centre.
    val reachX = minOf(reach, area.width / 3)
    val reachY = minOf(reach, area.height / 3)
    val left = point.x < area.left || abs(point.x - area.left) <= reachX
    val top = point.y < area.top || abs(point.y - area.top) <= reachY
    return Grip(
        left = left,
        top = top,
        right = !left && (point.x > area.right || abs(point.x - area.right) <= reachX),
        bottom = !top && (point.y > area.bottom || abs(point.y - area.bottom) <= reachY),
    )
}

private fun Crop.dragged(grip: Grip, dx: Float, dy: Float): Crop {
    if (grip.movesAll) {
        val x = dx.coerceIn(-left, 1f - right)
        val y = dy.coerceIn(-top, 1f - bottom)
        return Crop(left + x, top + y, right + x, bottom + y)
    }
    return Crop(
        left = if (grip.left) (left + dx).coerceIn(0f, right - MIN_SPAN) else left,
        top = if (grip.top) (top + dy).coerceIn(0f, bottom - MIN_SPAN) else top,
        right = if (grip.right) (right + dx).coerceIn(left + MIN_SPAN, 1f) else right,
        bottom = if (grip.bottom) (bottom + dy).coerceIn(top + MIN_SPAN, 1f) else bottom,
    )
}

private fun DrawScope.drawCrop(crop: Crop, accent: Color) {
    val left = crop.left * size.width
    val top = crop.top * size.height
    val right = crop.right * size.width
    val bottom = crop.bottom * size.height
    val shade = Color.Black.copy(alpha = 0.55f)
    drawRect(shade, Offset.Zero, Size(size.width, top))
    drawRect(shade, Offset(0f, bottom), Size(size.width, size.height - bottom))
    drawRect(shade, Offset(0f, top), Size(left, bottom - top))
    drawRect(shade, Offset(right, top), Size(size.width - right, bottom - top))
    drawRect(Color.White, Offset(left, top), Size(right - left, bottom - top), style = Stroke(4.dp.toPx()))
    drawRect(accent, Offset(left, top), Size(right - left, bottom - top), style = Stroke(2.dp.toPx()))
    val grip = 14.dp.toPx()
    val centerX = (left + right) / 2
    val centerY = (top + bottom) / 2
    listOf(
        Offset(left, top), Offset(right, top), Offset(left, bottom), Offset(right, bottom),
        Offset(centerX, top), Offset(centerX, bottom), Offset(left, centerY), Offset(right, centerY),
    ).forEach { center ->
        val corner = center - Offset(grip / 2, grip / 2)
        drawRect(accent, corner, Size(grip, grip))
        drawRect(Color.White, corner, Size(grip, grip), style = Stroke(1.5.dp.toPx()))
    }
}
