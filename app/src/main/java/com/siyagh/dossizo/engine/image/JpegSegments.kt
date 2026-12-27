package com.siyagh.dossizo.engine.image

import java.io.ByteArrayOutputStream

/** Lecture et nettoyage des segments d'un JPEG, sans toucher aux données de l'image. */
object JpegSegments {
    private const val SOI = 0xD8
    private const val EOI = 0xD9
    private const val SOS = 0xDA
    private const val COM = 0xFE
    private const val APP0 = 0xE0
    private const val APP2 = 0xE2
    private const val APP14 = 0xEE
    private const val APP15 = 0xEF
    private val iccHeader = "ICC_PROFILE\u0000".toByteArray(Charsets.ISO_8859_1)

    fun isJpeg(bytes: ByteArray): Boolean =
        bytes.size > 3 && bytes.at(0) == 0xFF && bytes.at(1) == SOI && bytes.at(2) == 0xFF

    /**
     * Copie le JPEG sans EXIF, GPS, XMP, commentaires ni données ajoutées après l'image.
     * Une [orientation] EXIF différente de 1 est réécrite seule, sinon l'image s'afficherait couchée.
     * Renvoie null si la structure est anormale.
     */
    fun stripMetadata(bytes: ByteArray, orientation: Int = 1, keepColorProfile: Boolean = true): ByteArray? {
        if (!isJpeg(bytes)) return null
        val out = ByteArrayOutputStream(bytes.size)
        out.write(0xFF)
        out.write(SOI)
        var orientationPending = orientation in 2..8
        var hasImageData = false
        var position = 2
        while (position + 1 < bytes.size) {
            if (bytes.at(position) != 0xFF) return null
            val marker = bytes.at(position + 1)
            if (marker == 0xFF) {
                position++
                continue
            }
            if (marker == EOI) {
                out.write(0xFF)
                out.write(EOI)
                return if (hasImageData) out.toByteArray() else null
            }
            if (position + 3 >= bytes.size) return null
            val length = (bytes.at(position + 2) shl 8) or bytes.at(position + 3)
            var end = position + 2 + length
            if (length < 2 || end > bytes.size) return null
            // Le segment JFIF, s'il existe, doit rester en tête.
            if (orientationPending && marker != APP0) {
                out.write(orientationSegment(orientation))
                orientationPending = false
            }
            if (marker == SOS) {
                hasImageData = true
                end = endOfScan(bytes, end) ?: return null
            }
            if (isKept(bytes, position, marker, length, keepColorProfile)) {
                out.write(bytes, position, end - position)
            }
            position = end
        }
        return null
    }

    /** Nombre de composantes de couleur : 1 gris, 3 couleur, 4 CMJN. 0 si illisible. */
    fun components(bytes: ByteArray): Int {
        var position = 2
        while (position + 9 < bytes.size && bytes.at(position) == 0xFF) {
            val marker = bytes.at(position + 1)
            if (marker == 0xFF) {
                position++
                continue
            }
            val isFrame = marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC
            if (isFrame) return bytes.at(position + 9)
            if (marker == SOS || marker == EOI) return 0
            position += 2 + ((bytes.at(position + 2) shl 8) or bytes.at(position + 3))
        }
        return 0
    }

    private fun isKept(bytes: ByteArray, start: Int, marker: Int, length: Int, keepColorProfile: Boolean) = when (marker) {
        APP0, APP14 -> true
        APP2 -> keepColorProfile && length >= 2 + iccHeader.size &&
            iccHeader.indices.all { bytes[start + 4 + it] == iccHeader[it] }
        in APP0..APP15, COM -> false
        else -> true
    }

    private fun endOfScan(bytes: ByteArray, from: Int): Int? {
        var i = from
        while (i + 1 < bytes.size) {
            if (bytes.at(i) == 0xFF) {
                val next = bytes.at(i + 1)
                if (next != 0 && next != 0xFF && next !in 0xD0..0xD7) return i
            }
            i++
        }
        return null
    }

    private fun orientationSegment(orientation: Int): ByteArray {
        val tiff = byteArrayOf(
            0x4D, 0x4D, 0, 0x2A, 0, 0, 0, 8, // en-tête TIFF gros-boutiste
            0, 1, // une seule entrée
            0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, orientation.toByte(), 0, 0,
            0, 0, 0, 0,
        )
        val body = "Exif\u0000\u0000".toByteArray(Charsets.ISO_8859_1) + tiff
        val length = body.size + 2
        return byteArrayOf(0xFF.toByte(), 0xE1.toByte(), (length shr 8).toByte(), length.toByte()) + body
    }

    private fun ByteArray.at(index: Int): Int = this[index].toInt() and 0xFF
}
