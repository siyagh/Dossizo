package com.siyagh.dossizo.core

/** Échecs prévus, chacun associé à un message dédié dans l'interface. */
sealed class ProcessingException(cause: Throwable? = null) : Exception(cause) {
    class UnreadableImage(cause: Throwable? = null) : ProcessingException(cause)
    class SourceUnavailable(cause: Throwable? = null) : ProcessingException(cause)
    class StorageFull(cause: Throwable? = null) : ProcessingException(cause)
    class TooLarge(cause: Throwable? = null) : ProcessingException(cause)
    class PdfProtected(cause: Throwable? = null) : ProcessingException(cause)
    class PdfCorrupted(cause: Throwable? = null) : ProcessingException(cause)
    class PdfSigned : ProcessingException()

    /** [smallestKb] est la plus petite limite réellement atteignable. */
    class LimitUnreachable(val smallestKb: Int) : ProcessingException()

    /** Les dimensions d'une signature sont prioritaires, donc seule la limite peut changer. */
    class SignatureLimitUnreachable(val smallestKb: Int, val png: Boolean) : ProcessingException()
}
