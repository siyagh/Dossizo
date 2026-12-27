package com.siyagh.dossizo.engine.pdf

import com.siyagh.dossizo.core.ProcessingException
import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

data class PdfCompression(val bytes: Long, val pages: Int, val alreadyOptimized: Boolean)

class PdfCompressor(private val tempDir: File) {
    /**
     * Recompresse les images de [source]. Sans gain, [output] est une copie exacte de l'original.
     * Un document signé est refusé tant que [allowSigned] est faux.
     */
    suspend fun compress(
        source: File,
        output: File,
        level: PdfLevel,
        allowSigned: Boolean,
        onProgress: (Float) -> Unit,
    ): PdfCompression = withContext(Dispatchers.Default) {
        val pages = PdfInspector.open(source, tempDir) { document ->
            if (!allowSigned && document.signatureDictionaries.isNotEmpty()) throw ProcessingException.PdfSigned()
            val changed = recompressImages(document, level, onProgress)
            currentCoroutineContext().ensureActive()
            if (changed) save(document, output)
            document.numberOfPages
        }
        currentCoroutineContext().ensureActive()
        val gained = output.length() in 1 until source.length() && PdfPreview.pageCount(output) == pages
        if (!gained) copy(source, output)
        onProgress(1f)
        PdfCompression(output.length(), pages, alreadyOptimized = !gained)
    }

    private suspend fun recompressImages(document: PDDocument, level: PdfLevel, onProgress: (Float) -> Unit): Boolean {
        val finder = DrawnImageFinder()
        for (page in document.pages) {
            currentCoroutineContext().ensureActive()
            finder.visit(page)
        }
        var changed = false
        finder.images.entries.forEachIndexed { index, (image, drawn) ->
            currentCoroutineContext().ensureActive()
            if (PdfImageRecompressor.recompress(image, drawn, level)) changed = true
            onProgress(PROGRESS_BEFORE_SAVE * (index + 1) / finder.images.size)
        }
        return changed
    }

    private fun save(document: PDDocument, output: File) = storing(output) { document.save(output) }

    private fun copy(source: File, output: File) = storing(output) { source.copyTo(output, overwrite = true) }

    private fun storing(output: File, block: () -> Unit) {
        try {
            block()
        } catch (e: IOException) {
            output.delete()
            throw ProcessingException.StorageFull(e)
        }
    }

    private companion object {
        const val PROGRESS_BEFORE_SAVE = 0.9f
    }
}
