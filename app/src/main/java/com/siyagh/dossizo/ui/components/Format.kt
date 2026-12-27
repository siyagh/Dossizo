package com.siyagh.dossizo.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.siyagh.dossizo.R
import com.siyagh.dossizo.core.bytesToKbCeil
import java.text.NumberFormat
import kotlin.math.ceil

/** Poids lisible, arrondi vers le haut. */
@Composable
fun formatSize(bytes: Long): String {
    val numbers = NumberFormat.getInstance(LocalConfiguration.current.locales[0])
    if (bytes < 1_000_000) return stringResource(R.string.size_kb, numbers.format(bytesToKbCeil(bytes)))
    numbers.maximumFractionDigits = 1
    return stringResource(R.string.size_mb, numbers.format(ceil(bytes / 100_000.0) / 10))
}

@Composable
fun joinDetails(vararg parts: String?): String =
    parts.filterNotNull().reduce { left, right -> stringResource(R.string.details_separator, left, right) }
