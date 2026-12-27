package com.siyagh.dossizo.ui

import android.os.Parcelable
import com.siyagh.dossizo.core.ProcessingException
import com.siyagh.dossizo.core.kbToBytes
import com.siyagh.dossizo.core.parseBounded
import com.siyagh.dossizo.core.parseCustomKb
import com.siyagh.dossizo.engine.pdf.PdfLevel
import kotlinx.parcelize.Parcelize
import kotlin.math.roundToInt

const val MAX_PHOTOS = 20
const val MIN_DIMENSION = 10
const val MAX_DIMENSION = 4_000
val LIMIT_PRESETS = listOf(50, 100, 200)

enum class Tool { PHOTO, PDF, PHOTOS_TO_PDF, SIGNATURE }

@Parcelize
data class SourceFile(
    val path: String,
    val name: String?,
    val bytes: Long,
    val width: Int = 0,
    val height: Int = 0,
    val pages: Int = 0,
    val rotation: Int = 0,
) : Parcelable

/** Limite de poids : une puce ([presetKb]) ou un nombre saisi. */
@Parcelize
data class LimitChoice(val presetKb: Int? = 100, val custom: Boolean = false, val text: String = "") : Parcelable {
    val kb: Int? get() = if (custom) parseCustomKb(text) else presetKb
    val bytes: Long? get() = kb?.let(::kbToBytes)
    val isInvalid: Boolean get() = custom && kb == null

    companion object {
        fun of(kb: Int) = if (kb in LIMIT_PRESETS) LimitChoice(kb) else LimitChoice(null, true, kb.toString())
    }
}

@Parcelize
data class Crop(val left: Float = 0f, val top: Float = 0f, val right: Float = 1f, val bottom: Float = 1f) : Parcelable

@Parcelize
data class SignatureOptions(
    val crop: Crop = Crop(),
    val widthText: String = "300",
    val heightText: String = "",
    val locked: Boolean = true,
    val clean: Boolean = false,
    val png: Boolean = false,
    val limit: LimitChoice = LimitChoice(presetKb = null),
) : Parcelable {
    val width: Int? get() = parseBounded(widthText, MIN_DIMENSION, MAX_DIMENSION)
    val height: Int? get() = parseBounded(heightText, MIN_DIMENSION, MAX_DIMENSION)
    val isValid: Boolean get() = width != null && height != null && !limit.isInvalid

    fun withWidth(text: String, source: SourceFile) = copy(widthText = text).let { changed ->
        val width = changed.width
        if (locked && width != null) changed.copy(heightText = bounded(width / aspect(source))) else changed
    }

    fun withHeight(text: String, source: SourceFile) = copy(heightText = text).let { changed ->
        val height = changed.height
        if (locked && height != null) changed.copy(widthText = bounded(height * aspect(source))) else changed
    }

    fun withCrop(value: Crop, source: SourceFile) = copy(crop = value).withWidth(widthText, source)

    fun withLock(value: Boolean, source: SourceFile) = copy(locked = value).withWidth(widthText, source)

    private fun aspect(source: SourceFile): Float =
        (crop.right - crop.left) * source.width / ((crop.bottom - crop.top) * source.height)

    private fun bounded(value: Float) = value.roundToInt().coerceIn(MIN_DIMENSION, MAX_DIMENSION).toString()
}

enum class ResultNote { NONE, ALREADY_COMPLIANT, ALREADY_OPTIMIZED }

@Parcelize
data class WorkResult(
    val path: String,
    val name: String,
    val mime: String,
    val bytes: Long,
    val beforeBytes: Long,
    val width: Int = 0,
    val height: Int = 0,
    val beforeWidth: Int = 0,
    val beforeHeight: Int = 0,
    val pages: Int = 0,
    val limitBytes: Long? = null,
    val note: ResultNote = ResultNote.NONE,
    /** Image ou PDF affiché côté « avant » ; null si la comparaison n'a pas de sens. */
    val beforePath: String? = null,
    val delivered: Boolean = false,
) : Parcelable {
    val isPdf: Boolean get() = mime == MIME_PDF
    val meetsLimit: Boolean get() = limitBytes != null && bytes <= limitBytes
}

/** Tout ce qui doit survivre à la fermeture du processus. */
@Parcelize
data class WorkState(
    val tool: Tool? = null,
    val sources: List<SourceFile> = emptyList(),
    val photoLimit: LimitChoice = LimitChoice(),
    val pdfLevel: PdfLevel = PdfLevel.BALANCED,
    val a4: Boolean = true,
    val signature: SignatureOptions = SignatureOptions(),
    val result: WorkResult? = null,
) : Parcelable {
    val source: SourceFile? get() = sources.firstOrNull()
    val isReady: Boolean
        get() = sources.isNotEmpty() && when (tool) {
            Tool.PHOTO -> photoLimit.kb != null
            Tool.SIGNATURE -> signature.isValid
            Tool.PDF, Tool.PHOTOS_TO_PDF -> true
            null -> false
        }
}

data class Busy(val importing: Boolean, val progress: Float? = null, val visible: Boolean = false)

sealed interface Problem {
    data class Processing(val cause: ProcessingException) : Problem
    data object SaveFailed : Problem
    data object TooManyPhotos : Problem
}

data class ScreenState(
    val busy: Busy? = null,
    val problem: Problem? = null,
    /** Un fichier reçu attend que l'utilisateur accepte d'abandonner le résultat affiché. */
    val confirmIncoming: Boolean = false,
    val justSaved: Boolean = false,
)

const val MIME_PDF = "application/pdf"
const val MIME_JPEG = "image/jpeg"
const val MIME_PNG = "image/png"
