package com.siyagh.dossizo.engine.signature

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Blanchit un papier photographié. Le fond est estimé localement, ce qui efface aussi
 * les ombres douces, puis l'encre est conservée avec sa couleur.
 */
object BackgroundCleaner {
    private const val GRID = 24
    private const val WHITE_FROM = 0.86f
    private const val INK_UNTIL = 0.55f

    fun clean(pixels: IntArray, width: Int, height: Int) {
        val columns = min(GRID, max(1, width / 8))
        val rows = min(GRID, max(1, height / 8))
        val background = smooth(paperLevels(pixels, width, height, columns, rows), columns, rows)
        for (y in 0 until height) {
            val gridY = ((y + 0.5f) * rows / height - 0.5f).coerceIn(0f, rows - 1f)
            for (x in 0 until width) {
                val gridX = ((x + 0.5f) * columns / width - 0.5f).coerceIn(0f, columns - 1f)
                val paper = sample(background, columns, rows, gridX, gridY)
                val index = y * width + x
                pixels[index] = cleanPixel(pixels[index], paper)
            }
        }
    }

    private fun cleanPixel(color: Int, paper: Float): Int {
        val level = luminance(color) / paper
        if (level >= WHITE_FROM) return WHITE
        // 0 pour l'encre franche, 1 pour le papier, avec une transition progressive sur les bords du trait.
        val t = ((level - INK_UNTIL) / (WHITE_FROM - INK_UNTIL)).coerceIn(0f, 1f)
        val blend = t * t * (3 - 2 * t)
        fun channel(shift: Int): Int {
            val value = ((color shr shift) and 0xFF) / paper * 255f
            return (value + (255f - value) * blend).toInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    /** Luminance du papier dans chaque case : le 90e centile ignore les traits d'encre. */
    private fun paperLevels(pixels: IntArray, width: Int, height: Int, columns: Int, rows: Int): FloatArray {
        val levels = FloatArray(columns * rows)
        val histogram = IntArray(256)
        for (row in 0 until rows) {
            for (column in 0 until columns) {
                histogram.fill(0)
                var count = 0
                for (y in row * height / rows until (row + 1) * height / rows) {
                    for (x in column * width / columns until (column + 1) * width / columns) {
                        histogram[luminance(pixels[y * width + x]).toInt().coerceIn(0, 255)]++
                        count++
                    }
                }
                var remaining = ceil(count * 0.1).toInt()
                var level = 255
                while (level > 0 && remaining > histogram[level]) remaining -= histogram[level--]
                levels[row * columns + column] = level.toFloat()
            }
        }
        // Une case entièrement couverte d'encre ne doit pas être prise pour du papier sombre.
        val floor = levels.sortedArray()[levels.size / 2] * 0.6f
        for (i in levels.indices) levels[i] = max(levels[i], max(floor, 1f))
        return levels
    }

    private fun smooth(levels: FloatArray, columns: Int, rows: Int) = FloatArray(levels.size) { index ->
        var sum = 0f
        var count = 0
        for (row in max(0, index / columns - 1)..min(rows - 1, index / columns + 1)) {
            for (column in max(0, index % columns - 1)..min(columns - 1, index % columns + 1)) {
                sum += levels[row * columns + column]
                count++
            }
        }
        sum / count
    }

    private fun sample(levels: FloatArray, columns: Int, rows: Int, x: Float, y: Float): Float {
        val left = x.toInt()
        val top = y.toInt()
        val right = min(left + 1, columns - 1)
        val bottom = min(top + 1, rows - 1)
        val fx = x - left
        val fy = y - top
        val upper = levels[top * columns + left] * (1 - fx) + levels[top * columns + right] * fx
        val lower = levels[bottom * columns + left] * (1 - fx) + levels[bottom * columns + right] * fx
        return upper * (1 - fy) + lower * fy
    }

    private fun luminance(color: Int): Float =
        0.299f * ((color shr 16) and 0xFF) + 0.587f * ((color shr 8) and 0xFF) + 0.114f * (color and 0xFF)

    private const val WHITE = -1
}
