package com.siyagh.dossizo.engine.photo

import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/** Cherche la meilleure qualité JPEG, puis les plus grandes dimensions, sous une limite en octets. */
object SizeSearch {
    const val MIN_QUALITY = 40
    const val MAX_QUALITY = 95
    const val MIN_LONG_SIDE = 200
    const val STEP = 0.9

    sealed interface Outcome {
        data class Found(val step: Int, val quality: Int) : Outcome
        data class Unreachable(val smallestBytes: Long) : Outcome
    }

    /** Nombre de paliers de 10 % possibles avant que le grand côté passe sous [MIN_LONG_SIDE]. */
    fun maxStep(longSide: Int): Int {
        var step = 0
        while (scaled(longSide, step + 1) >= MIN_LONG_SIDE) step++
        return step
    }

    fun scaled(side: Int, step: Int): Int = (side * STEP.pow(step)).roundToInt().coerceAtLeast(1)

    /**
     * [sizeOf] encode réellement l'image et renvoie son poids. Le dernier essai sous la limite
     * est toujours le résultat retenu, ce qui permet à l'appelant de n'en garder qu'un.
     */
    suspend fun run(limit: Long, maxStep: Int, sizeOf: suspend (step: Int, quality: Int) -> Long): Outcome {
        var tooBig = -1
        var fits = maxStep + 1
        var step = 0
        while (true) {
            val size = sizeOf(step, MIN_QUALITY)
            if (size <= limit) fits = step else tooBig = step
            if (tooBig == maxStep) return Outcome.Unreachable(size)
            if (fits - tooBig <= 1) break
            // Le poids suit à peu près la surface : on saute au palier estimé au lieu de tous les encoder.
            val jump = ln(limit.toDouble() / size) / (2 * ln(STEP))
            step = (step + ceil(jump).toInt()).coerceIn(tooBig + 1, minOf(fits - 1, maxStep))
        }
        val quality = bestQuality(limit, MIN_QUALITY, MAX_QUALITY, minFits = true) { sizeOf(fits, it) }
        return Outcome.Found(fits, checkNotNull(quality))
    }

    /** Dichotomie : plus haute qualité sous [limit], ou null si même [min] dépasse. */
    suspend fun bestQuality(
        limit: Long,
        min: Int,
        max: Int,
        minFits: Boolean = false,
        sizeOf: suspend (quality: Int) -> Long,
    ): Int? {
        if (!minFits && sizeOf(min) > limit) return null
        var low = min
        var high = max
        while (low < high) {
            val middle = (low + high + 1) / 2
            if (sizeOf(middle) <= limit) low = middle else high = middle - 1
        }
        return low
    }
}
