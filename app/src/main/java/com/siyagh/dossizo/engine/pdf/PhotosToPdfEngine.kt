package com.siyagh.dossizo.engine.pdf

import android.graphics.Bitmap
import android.graphics.Matrix
import com.siyagh.dossizo.core.ProcessingException
import com.siyagh.dossizo.engine.image.ImageLoader
import com.siyagh.dossizo.engine.image.encodeJpeg
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** [rotation] : rotation choisie par l'utilisateur, en degrés, multiple de 90. */
data class PdfPhoto(val file: File, val rotation: Int)

class PhotosToPdfEngine(private val tempDir: File) {
    suspend fun create(
        photos: List<PdfPhoto>,
        output: File,
        a4: Boolean,
        level: PdfLevel,
        onProgress: (Float) -> Unit,
    ): Unit = withContext(Dispatchers.Default) {
        try {
            PDDocument(MemoryUsageSetting.setupTempFileOnly().setTempDir(tempDir)).use { document ->
                photos.forEachIndexed { index, photo ->
                    currentCoroutineContext().ensureActive()
                    addPage(document, photo, a4, level)
                    onProgress((index + 1f) / (photos.size + 1))
                }
                currentCoroutineContext().ensureActive()
                document.save(output)
            }
        } catch (e: OutOfMemoryError) {
            throw ProcessingException.TooLarge(e)
        } catch (e: IOException) {
            throw ProcessingException.StorageFull(e)
        }
    }

    private fun addPage(document: PDDocument, photo: PdfPhoto, a4: Boolean, level: PdfLevel) {
        val info = ImageLoader.readInfo(photo.file)
        val quarterTurned = photo.rotation % 180 != 0
        val width = if (quarterTurned) info.height else info.width
        val height = if (quarterTurned) info.width else info.height
        val layout = PageLayout.of(width, height, a4)

        val scale = min(1f, layout.imageWidth / 72f * level.dpi / width)
        val pixelWidth = ceil(width * scale).toInt().coerceAtLeast(1)
        val pixelHeight = ceil(height * scale).toInt().coerceAtLeast(1)
        val jpeg = encode(photo, quarterTurned, pixelWidth, pixelHeight, level.quality)

        val page = PDPage(PDRectangle(layout.pageWidth, layout.pageHeight))
        document.addPage(page)
        val image = JPEGFactory.createFromByteArray(document, jpeg)
        PDPageContentStream(document, page).use { content ->
            content.drawImage(
                image,
                (layout.pageWidth - layout.imageWidth) / 2,
                (layout.pageHeight - layout.imageHeight) / 2,
                layout.imageWidth,
                layout.imageHeight,
            )
        }
    }

    private fun encode(photo: PdfPhoto, quarterTurned: Boolean, width: Int, height: Int, quality: Int): ByteArray {
        val uprightWidth = if (quarterTurned) height else width
        val uprightHeight = if (quarterTurned) width else height
        val loaded = ImageLoader.load(photo.file, uprightWidth, uprightHeight)
        val resized = ImageLoader.resize(loaded, min(uprightWidth, loaded.width), min(uprightHeight, loaded.height))
        if (resized !== loaded) loaded.recycle()
        val turned = if (photo.rotation % 360 == 0) {
            resized
        } else {
            val matrix = Matrix().apply { postRotate(photo.rotation.toFloat()) }
            Bitmap.createBitmap(resized, 0, 0, resized.width, resized.height, matrix, false)
                .also { if (it !== resized) resized.recycle() }
        }
        return turned.encodeJpeg(quality).also { turned.recycle() }
    }
}

/** Dimensions en points (1/72 de pouce). */
data class PageLayout(val pageWidth: Float, val pageHeight: Float, val imageWidth: Float, val imageHeight: Float) {
    companion object {
        const val A4_SHORT = 595.276f
        const val A4_LONG = 841.89f
        const val MARGIN = 28.35f // 10 mm
        private const val POINTS_PER_PIXEL = 72f / 96f

        fun of(width: Int, height: Int, a4: Boolean): PageLayout {
            if (!a4) {
                // Page à la taille de l'image, sans dépasser la longueur d'une feuille A4.
                val ratio = min(POINTS_PER_PIXEL, A4_LONG / max(width, height))
                return PageLayout(width * ratio, height * ratio, width * ratio, height * ratio)
            }
            val landscape = width > height
            val pageWidth = if (landscape) A4_LONG else A4_SHORT
            val pageHeight = if (landscape) A4_SHORT else A4_LONG
            val ratio = min((pageWidth - 2 * MARGIN) / width, (pageHeight - 2 * MARGIN) / height)
            return PageLayout(pageWidth, pageHeight, width * ratio, height * ratio)
        }
    }
}
