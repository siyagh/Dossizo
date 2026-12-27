package com.siyagh.dossizo.engine.photo

import android.graphics.Bitmap
import com.siyagh.dossizo.core.ProcessingException
import com.siyagh.dossizo.core.bytesToKbCeil
import com.siyagh.dossizo.engine.image.ImageInfo
import com.siyagh.dossizo.engine.image.ImageLoader
import com.siyagh.dossizo.engine.image.JpegSegments
import com.siyagh.dossizo.engine.image.encodeJpeg
import com.siyagh.dossizo.engine.image.writeAndMeasure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

data class PhotoResult(
    val bytes: Long,
    val width: Int,
    val height: Int,
    /** La photo respectait déjà la limite : seules ses métadonnées ont été retirées. */
    val alreadyCompliant: Boolean,
)

class PhotoEngine {
    suspend fun reduce(source: File, output: File, limitBytes: Long): PhotoResult = withContext(Dispatchers.Default) {
        val info = ImageLoader.readInfo(source)
        keepAsIs(source, info, output, limitBytes) ?: encodeUnder(source, output, limitBytes)
    }

    private fun keepAsIs(source: File, info: ImageInfo, output: File, limitBytes: Long): PhotoResult? {
        if (info.mime != "image/jpeg" || source.length() > limitBytes) return null
        val stripped = JpegSegments.stripMetadata(source.readBytes(), info.orientation) ?: return null
        if (stripped.size > limitBytes) return null
        val written = output.writeAndMeasure(stripped)
        return PhotoResult(written, info.width, info.height, alreadyCompliant = true)
    }

    private suspend fun encodeUnder(source: File, output: File, limitBytes: Long): PhotoResult {
        val base = ImageLoader.load(source)
        var current = base
        var currentStep = 0
        var best: ByteArray? = null
        try {
            val outcome = SizeSearch.run(limitBytes, SizeSearch.maxStep(max(base.width, base.height))) { step, quality ->
                currentCoroutineContext().ensureActive()
                if (step != currentStep) {
                    current.recycleUnless(base)
                    current = ImageLoader.resize(
                        base,
                        SizeSearch.scaled(base.width, step),
                        SizeSearch.scaled(base.height, step),
                    )
                    currentStep = step
                }
                val encoded = current.encodeJpeg(quality)
                if (encoded.size <= limitBytes) best = encoded
                encoded.size.toLong()
            }
            if (outcome is SizeSearch.Outcome.Unreachable) {
                throw ProcessingException.LimitUnreachable(bytesToKbCeil(outcome.smallestBytes))
            }
            val written = output.writeAndMeasure(checkNotNull(best))
            check(written in 1..limitBytes) { "Written file exceeds the limit" }
            return PhotoResult(written, current.width, current.height, alreadyCompliant = false)
        } catch (e: OutOfMemoryError) {
            throw ProcessingException.TooLarge(e)
        } finally {
            current.recycleUnless(base)
            base.recycle()
        }
    }

    private fun Bitmap.recycleUnless(kept: Bitmap) {
        if (this !== kept) recycle()
    }
}
