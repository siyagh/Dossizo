package com.siyagh.dossizo.engine.signature

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import com.siyagh.dossizo.core.ProcessingException
import com.siyagh.dossizo.core.bytesToKbCeil
import com.siyagh.dossizo.engine.image.ImageLoader
import com.siyagh.dossizo.engine.image.encodeJpeg
import com.siyagh.dossizo.engine.image.encodePng
import com.siyagh.dossizo.engine.image.writeAndMeasure
import com.siyagh.dossizo.engine.photo.SizeSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/** Zone gardée, en fractions de l'image redressée. */
data class CropArea(val left: Float, val top: Float, val right: Float, val bottom: Float)

data class SignatureRequest(
    val crop: CropArea,
    val width: Int,
    val height: Int,
    val cleanBackground: Boolean,
    val png: Boolean,
    val limitBytes: Long?,
)

class SignatureEngine {
    /** [comparison] reçoit la zone recadrée aux mêmes dimensions, sans nettoyage, pour l'avant/après. */
    suspend fun process(source: File, output: File, comparison: File, request: SignatureRequest): Long =
        withContext(Dispatchers.Default) {
            try {
                val cropped = crop(source, request)
                currentCoroutineContext().ensureActive()
                val before = fitOnWhite(cropped, request.width, request.height)
                comparison.writeAndMeasure(before.encodeJpeg(90))
                val final = if (request.cleanBackground) {
                    before.recycle()
                    fitOnWhite(cleaned(cropped), request.width, request.height)
                } else {
                    before
                }
                currentCoroutineContext().ensureActive()
                val written = output.writeAndMeasure(encode(final, request))
                check(request.limitBytes == null || written <= request.limitBytes) { "Written file exceeds the limit" }
                written
            } catch (e: OutOfMemoryError) {
                throw ProcessingException.TooLarge(e)
            }
        }

    private suspend fun encode(image: Bitmap, request: SignatureRequest): ByteArray {
        val limit = request.limitBytes
        if (request.png) {
            val bytes = image.encodePng()
            if (limit != null && bytes.size > limit) {
                throw ProcessingException.SignatureLimitUnreachable(bytesToKbCeil(bytes.size.toLong()), png = true)
            }
            return bytes
        }
        if (limit == null) return image.encodeJpeg(DEFAULT_QUALITY)
        var best: ByteArray? = null
        var smallest = Long.MAX_VALUE
        SizeSearch.bestQuality(limit, MIN_QUALITY, SizeSearch.MAX_QUALITY) { quality ->
            currentCoroutineContext().ensureActive()
            val bytes = image.encodeJpeg(quality)
            if (bytes.size <= limit) best = bytes
            smallest = min(smallest, bytes.size.toLong())
            bytes.size.toLong()
        }
        return best ?: throw ProcessingException.SignatureLimitUnreachable(bytesToKbCeil(smallest), png = false)
    }

    private fun crop(source: File, request: SignatureRequest): Bitmap {
        val area = request.crop
        // Assez de pixels pour que la zone recadrée, et non l'image entière, couvre la taille demandée.
        val full = ImageLoader.load(
            source,
            minWidth = ceil(request.width * 2 / (area.right - area.left)).toInt(),
            minHeight = ceil(request.height * 2 / (area.bottom - area.top)).toInt(),
        )
        val left = floor(area.left * full.width).toInt().coerceIn(0, full.width - 1)
        val top = floor(area.top * full.height).toInt().coerceIn(0, full.height - 1)
        val width = ((area.right - area.left) * full.width).roundToInt().coerceIn(1, full.width - left)
        val height = ((area.bottom - area.top) * full.height).roundToInt().coerceIn(1, full.height - top)
        val cropped = Bitmap.createBitmap(full, left, top, width, height)
        if (cropped !== full) full.recycle()
        return cropped
    }

    private fun cleaned(image: Bitmap): Bitmap {
        val pixels = IntArray(image.width * image.height)
        image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        BackgroundCleaner.clean(pixels, image.width, image.height)
        return Bitmap.createBitmap(pixels, image.width, image.height, Bitmap.Config.ARGB_8888)
    }

    /** Place l'image entière dans le cadre, sans déformation, et complète avec du blanc. */
    private fun fitOnWhite(image: Bitmap, width: Int, height: Int): Bitmap {
        val ratio = min(width.toFloat() / image.width, height.toFloat() / image.height)
        // Une proportion verrouillée arrondie au pixel ne doit pas laisser un liseré blanc d'un pixel.
        val targetWidth = (image.width * ratio).roundToInt().let { if (width - it <= 1) width else it }.coerceAtLeast(1)
        val targetHeight = (image.height * ratio).roundToInt().let { if (height - it <= 1) height else it }.coerceAtLeast(1)
        val scaled = ImageLoader.resize(image, targetWidth, targetHeight)
        val result = createBitmap(width, height)
        Canvas(result).apply {
            drawColor(Color.WHITE)
            drawBitmap(scaled, (width - targetWidth) / 2f, (height - targetHeight) / 2f, Paint())
        }
        result.setHasAlpha(false)
        if (scaled !== image) scaled.recycle()
        return result
    }

    companion object {
        /** Les dimensions étant imposées, la qualité peut descendre plus bas que pour une photo. */
        const val MIN_QUALITY = 20
        const val DEFAULT_QUALITY = 92
    }
}
