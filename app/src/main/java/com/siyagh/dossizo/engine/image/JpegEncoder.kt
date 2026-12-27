package com.siyagh.dossizo.engine.image

import android.graphics.Bitmap
import com.siyagh.dossizo.core.ProcessingException
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

fun Bitmap.encodeJpeg(quality: Int): ByteArray = encode(Bitmap.CompressFormat.JPEG, quality)

fun Bitmap.encodePng(): ByteArray = encode(Bitmap.CompressFormat.PNG, 100)

private fun Bitmap.encode(format: Bitmap.CompressFormat, quality: Int): ByteArray {
    val out = ByteArrayOutputStream()
    check(compress(format, quality, out)) { "Bitmap encoding failed" }
    return out.toByteArray()
}

/** Écrit [bytes] et renvoie le poids mesuré sur le fichier. */
fun File.writeAndMeasure(bytes: ByteArray): Long {
    try {
        writeBytes(bytes)
    } catch (e: IOException) {
        delete()
        throw ProcessingException.StorageFull(e)
    }
    return length()
}
