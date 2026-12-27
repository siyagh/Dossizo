package com.siyagh.dossizo.core

/** Noms proposés à l'enregistrement. */
object FileNames {
    private const val MAX_BASE_LENGTH = 60
    private val forbidden = Regex("""[\\/:*?"<>|\p{Cntrl}]""")

    fun photo(original: String?, bytes: Long, fallback: String): String =
        "${base(original, fallback)}_${bytesToKbCeil(bytes)}KB.jpg"

    fun compressedPdf(original: String?, suffix: String, fallback: String): String =
        "${base(original, fallback)}_$suffix.pdf"

    fun signature(width: Int, height: Int, png: Boolean): String =
        "signature_${width}x$height.${if (png) "png" else "jpg"}"

    /** Retire l'extension et les caractères refusés. Un nom vide ou purement numérique est remplacé. */
    fun base(original: String?, fallback: String): String {
        val name = original.orEmpty().substringAfterLast('/')
        val cleaned = name.substringBeforeLast('.', name)
            .replace(forbidden, "_")
            .trim(' ', '.', '_')
            .take(MAX_BASE_LENGTH)
            .trimEnd(' ', '.', '_')
        return if (cleaned.isEmpty() || cleaned.all(Char::isDigit)) fallback else cleaned
    }
}
