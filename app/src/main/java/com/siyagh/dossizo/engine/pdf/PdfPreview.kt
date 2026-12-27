package com.siyagh.dossizo.engine.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.graphics.createBitmap
import com.siyagh.dossizo.core.ProcessingException
import java.io.File
import java.io.IOException
import java.util.Collections
import kotlin.math.max
import kotlin.math.roundToInt

/** À n'utiliser que sur un fichier validé par [PdfInspector] ou produit par l'application. */
object PdfPreview {
    fun pageCount(file: File): Int = open(file) { it.pageCount }

    /** Rend la page [index] ; le grand côté mesure [maxSide] pixels. */
    fun render(file: File, maxSide: Int, index: Int = 0): Bitmap = open(file) { renderer ->
        renderer.openPage(index).use { page ->
            val ratio = maxSide.toFloat() / max(page.width, page.height)
            val bitmap = createBitmap(
                (page.width * ratio).roundToInt().coerceAtLeast(1),
                (page.height * ratio).roundToInt().coerceAtLeast(1),
            )
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
        }
    }

    private fun <T> open(file: File, block: (PdfRenderer) -> T): T = try {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            openRenderer(descriptor).use(block)
        }
    } catch (e: SecurityException) {
        throw ProcessingException.PdfProtected(e)
    } catch (e: IOException) {
        throw ProcessingException.PdfCorrupted(e)
    } catch (e: IllegalStateException) {
        throw ProcessingException.PdfCorrupted(e)
    } catch (e: OutOfMemoryError) {
        throw ProcessingException.TooLarge(e)
    }

    private fun openRenderer(descriptor: ParcelFileDescriptor): PdfRenderer = try {
        PdfRenderer(descriptor)
    } catch (e: Exception) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) compensateFailedOpening()
        throw e
    }

    /**
     * Défaut d'Android 7 : une ouverture ratée est décomptée deux fois par PdfRenderer (échec, puis
     * finaliseur). Son compteur devient négatif et l'ouverture suivante, même d'un PDF valide,
     * arrête l'application. Un document vide laissé ouvert rétablit le compte.
     */
    private fun compensateFailedOpening() {
        val file = File.createTempFile("blank", ".pdf")
        try {
            val document = PdfDocument()
            document.finishPage(document.startPage(PdfDocument.PageInfo.Builder(1, 1, 1).create()))
            file.outputStream().use(document::writeTo)
            document.close()
            keptOpen += PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY))
        } finally {
            file.delete()
        }
    }

    private val keptOpen = Collections.synchronizedList(mutableListOf<PdfRenderer>())
}
