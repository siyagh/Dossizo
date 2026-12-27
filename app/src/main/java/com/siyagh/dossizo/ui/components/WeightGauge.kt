package com.siyagh.dossizo.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.siyagh.dossizo.R
import com.siyagh.dossizo.ui.theme.tabular

/**
 * Jauge entre zéro et [limit]. [stamped] pose le tampon « Prêt » : l'appelant ne le demande
 * que pour un fichier réellement écrit, et la jauge le refuse au-dessus de la limite.
 */
@Composable
fun WeightGauge(bytes: Long, limit: Long, modifier: Modifier = Modifier, stamped: Boolean = false) {
    val over = bytes > limit
    val colors = MaterialTheme.colorScheme
    val fill = if (over) colors.error else colors.secondary
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.gauge_of_limit, formatSize(bytes), formatSize(limit)),
                style = MaterialTheme.typography.titleLarge.tabular,
            )
            if (stamped && !over) ReadyStamp()
        }
        GaugeBar(bytes.toFloat() / limit, over, fill, colors.surfaceVariant, colors.onSurface)
        if (over) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_warning), null, Modifier.size(20.dp), tint = colors.error)
                Text(
                    stringResource(R.string.gauge_over, formatSize(bytes - limit)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.error,
                )
            }
        }
    }
}

/** Dix graduations, puis un repère net à la limite. */
@Composable
fun GaugeBar(
    ratio: Float,
    over: Boolean,
    fill: androidx.compose.ui.graphics.Color,
    track: androidx.compose.ui.graphics.Color,
    mark: androidx.compose.ui.graphics.Color,
) {
    Canvas(Modifier.fillMaxWidth().height(20.dp)) {
        val markWidth = 2.dp.toPx()
        // En cas de dépassement, la limite recule pour laisser voir le débordement.
        val limitX = if (over) size.width * 0.8f else size.width - markWidth
        val barHeight = 10.dp.toPx()
        val top = (size.height - barHeight) / 2
        val corner = CornerRadius(2.dp.toPx())
        drawRoundRect(track, Offset(0f, top), Size(limitX, barHeight), corner)
        val filled = if (over) size.width else limitX * ratio.coerceIn(0f, 1f)
        drawRoundRect(fill, Offset(0f, top), Size(filled, barHeight), corner)
        for (step in 1..9) {
            val x = limitX * step / 10
            drawLine(track, Offset(x, top + barHeight), Offset(x, size.height), 1.dp.toPx())
        }
        drawRect(mark, Offset(limitX, 0f), Size(markWidth, size.height))
    }
}

@Composable
private fun ReadyStamp() {
    val context = LocalContext.current
    var played by rememberSaveable { mutableStateOf(false) }
    val animate = remember {
        !played && Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    val landing = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) {
        played = true
        landing.animateTo(1f, tween(durationMillis = 260, delayMillis = 180, easing = FastOutSlowInEasing))
    }
    val color = MaterialTheme.colorScheme.secondary
    val shape = RoundedCornerShape(4.dp)
    Row(
        Modifier
            .padding(end = 4.dp)
            .graphicsLayer {
                val scale = 1.7f - 0.7f * landing.value
                scaleX = scale
                scaleY = scale
                alpha = landing.value
                rotationZ = -5f
            }
            .background(MaterialTheme.colorScheme.background, shape)
            .border(2.dp, color, shape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp), tint = color)
        Text(
            stringResource(R.string.stamp_ready).uppercase(),
            color = color,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
        )
    }
}
