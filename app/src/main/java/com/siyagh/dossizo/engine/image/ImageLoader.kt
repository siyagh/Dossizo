package com.siyagh.dossizo.engine.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Build
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import com.siyagh.dossizo.core.ProcessingException
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** [width] et [height] tiennent compte de l'orientation EXIF. */
data class ImageInfo(val width: Int, val height: Int, val mime: String, val orientation: Int)

/** Décodage économe en mémoire : redressé, sur fond blanc, en sRGB. */
object ImageLoader {
    private const val ABSOLUTE_MAX_PIXELS = 24_000_000L

    /** Deux copies en ARGB tiennent dans la moitié du tas disponible. */
    fun maxPixels(): Long = min(ABSOLUTE_MAX_PIXELS, Runtime.getRuntime().maxMemory() / 16)

    fun readInfo(file: File): ImageInfo {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val mime = bounds.outMimeType
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || mime == null) {
            throw ProcessingException.UnreadableImage()
        }
        val orientation = readOrientation(file, mime)
        val swapped = orientation >= ExifInterface.ORIENTATION_TRANSPOSE
        return ImageInfo(
            width = if (swapped) bounds.outHeight else bounds.outWidth,
            height = if (swapped) bounds.outWidth else bounds.outHeight,
            mime = mime,
            orientation = orientation,
        )
    }

    /**
     * Le résultat a au moins [minWidth] × [minHeight] pixels si l'image d'origine le permet
     * et si [maxPixels] n'est pas dépassé.
     */
    fun load(
        file: File,
        minWidth: Int = Int.MAX_VALUE,
        minHeight: Int = Int.MAX_VALUE,
        maxPixels: Long = maxPixels(),
    ): Bitmap {
        val info = readInfo(file)
        var sample = 1
        while (info.width / (sample * 2) >= minWidth && info.height / (sample * 2) >= minHeight) sample *= 2
        while (info.width.toLong() / sample * (info.height / sample) > maxPixels) sample *= 2
        try {
            val decoded = BitmapFactory.decodeFile(file.path, decodeOptions(sample))
                ?: throw ProcessingException.UnreadableImage()
            return flatten(decoded, info.orientation)
        } catch (e: OutOfMemoryError) {
            throw ProcessingException.TooLarge(e)
        }
    }

    fun decodeOptions(sample: Int) = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
        }
    }

    /** Réduit par moitiés successives : un seul grand saut bilinéaire créerait du crénelage. */
    fun resize(source: Bitmap, width: Int, height: Int): Bitmap {
        var current = source
        while (current.width / 2 >= width && current.height / 2 >= height) {
            current = current.scaleAndRelease(current.width / 2, current.height / 2, source)
        }
        if (current.width != width || current.height != height) {
            current = current.scaleAndRelease(width, height, source)
        }
        return current
    }

    /** Image réduite pour l'affichage. */
    fun preview(file: File, maxSide: Int): Bitmap {
        val info = readInfo(file)
        val ratio = min(1f, maxSide.toFloat() / max(info.width, info.height))
        val width = (info.width * ratio).roundToInt().coerceAtLeast(1)
        val height = (info.height * ratio).roundToInt().coerceAtLeast(1)
        val loaded = load(file, width, height)
        return resize(loaded, min(width, loaded.width), min(height, loaded.height))
            .also { if (it !== loaded) loaded.recycle() }
    }

    private fun Bitmap.scaleAndRelease(width: Int, height: Int, keep: Bitmap): Bitmap {
        val scaled = scale(width, height)
        if (this !== keep && this !== scaled) recycle()
        return scaled
    }

    private fun flatten(decoded: Bitmap, orientation: Int): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) decoded.gainmap = null
        if (orientation <= ExifInterface.ORIENTATION_NORMAL && !decoded.hasAlpha()) return decoded
        val swapped = orientation >= ExifInterface.ORIENTATION_TRANSPOSE
        val result = createBitmap(
            if (swapped) decoded.height else decoded.width,
            if (swapped) decoded.width else decoded.height,
        )
        Canvas(result).apply {
            drawColor(Color.WHITE)
            drawBitmap(decoded, orientationMatrix(orientation, decoded.width, decoded.height), Paint())
        }
        result.setHasAlpha(false)
        decoded.recycle()
        return result
    }

    private fun orientationMatrix(orientation: Int, width: Int, height: Int): Matrix {
        val w = width.toFloat()
        val h = height.toFloat()
        val values = when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> floatArrayOf(-1f, 0f, w, 0f, 1f, 0f)
            ExifInterface.ORIENTATION_ROTATE_180 -> floatArrayOf(-1f, 0f, w, 0f, -1f, h)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> floatArrayOf(1f, 0f, 0f, 0f, -1f, h)
            ExifInterface.ORIENTATION_TRANSPOSE -> floatArrayOf(0f, 1f, 0f, 1f, 0f, 0f)
            ExifInterface.ORIENTATION_ROTATE_90 -> floatArrayOf(0f, -1f, h, 1f, 0f, 0f)
            ExifInterface.ORIENTATION_TRANSVERSE -> floatArrayOf(0f, -1f, h, -1f, 0f, w)
            ExifInterface.ORIENTATION_ROTATE_270 -> floatArrayOf(0f, 1f, 0f, -1f, 0f, w)
            else -> floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f)
        }
        return Matrix().apply { setValues(values + floatArrayOf(0f, 0f, 1f)) }
    }

    private fun readOrientation(file: File, mime: String): Int {
        // Android applique déjà la rotation propre au format HEIF pendant le décodage.
        if (mime.contains("heif") || mime.contains("heic") || mime.contains("avif")) {
            return ExifInterface.ORIENTATION_NORMAL
        }
        return try {
            ExifInterface(file)
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                .takeIf { it in 1..8 } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: IOException) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

}
