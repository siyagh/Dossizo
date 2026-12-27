package com.siyagh.dossizo.engine.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.core.graphics.createBitmap
import com.siyagh.dossizo.engine.image.ImageLoader
import com.siyagh.dossizo.engine.image.JpegSegments
import com.siyagh.dossizo.engine.image.encodeJpeg
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSNumber
import com.tom_roush.pdfbox.cos.COSStream
import java.io.IOException
import java.io.InputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Remplace les données d'une image par un JPEG plus léger, directement dans son objet PDF :
 * masques, transparence et références des pages sont conservés.
 * Tout format inhabituel (CMJN, noir et blanc, palette, JPEG 2000…) est laissé intact.
 */
object PdfImageRecompressor {
    private const val MIN_BYTES = 4_096L
    private const val MIN_SIDE = 32
    private val jpegFilters = setOf(COSName.DCT_DECODE, COSName.DCT_DECODE_ABBREVIATION)
    private val losslessFilters = setOf(
        COSName.FLATE_DECODE, COSName.FLATE_DECODE_ABBREVIATION,
        COSName.LZW_DECODE, COSName.LZW_DECODE_ABBREVIATION,
        COSName.RUN_LENGTH_DECODE, COSName.RUN_LENGTH_DECODE_ABBREVIATION,
    )

    /** Renvoie vrai si l'image a été remplacée. */
    fun recompress(image: COSStream, drawn: DrawnSize, level: PdfLevel): Boolean {
        val width = image.getInt(COSName.WIDTH)
        val height = image.getInt(COSName.HEIGHT)
        val originalBytes = image.length
        if (originalBytes < MIN_BYTES || width < MIN_SIDE || height < MIN_SIDE) return false
        if (drawn.width <= 0f || drawn.height <= 0f) return false
        val components = safeComponents(image) ?: return false

        val scale = min(1f, max(drawn.width / 72f * level.dpi / width, drawn.height / 72f * level.dpi / height))
        val targetWidth = ceil(width * scale).toInt().coerceIn(1, width)
        val targetHeight = ceil(height * scale).toInt().coerceIn(1, height)

        val decoded = decode(image, width, height, components, targetWidth, targetHeight) ?: return false
        val resized = ImageLoader.resize(decoded, min(targetWidth, decoded.width), min(targetHeight, decoded.height))
        if (resized !== decoded) decoded.recycle()
        val newWidth = resized.width
        val newHeight = resized.height
        val encoded = resized.encodeJpeg(level.quality)
        resized.recycle()
        val jpeg = JpegSegments.stripMetadata(encoded, keepColorProfile = false) ?: encoded
        if (jpeg.size >= originalBytes) return false

        image.createRawOutputStream().use { it.write(jpeg) }
        image.setItem(COSName.FILTER, COSName.DCT_DECODE)
        image.removeItem(COSName.F)
        image.removeItem(COSName.DECODE_PARMS)
        image.removeItem(COSName.DP)
        image.removeItem(COSName.DECODE)
        image.setInt(COSName.WIDTH, newWidth)
        image.setInt(COSName.HEIGHT, newHeight)
        image.setInt(COSName.BITS_PER_COMPONENT, 8)
        // Le JPEG produit a toujours trois composantes, même pour une image grise.
        if (components == 1) image.setItem(COSName.COLORSPACE, COSName.DEVICERGB)
        return true
    }

    /** Nombre de composantes si l'image peut être traitée sans risque, sinon null. */
    private fun safeComponents(image: COSStream): Int? {
        if (image.getBoolean(COSName.IMAGE_MASK, false)) return null
        if (image.getInt(COSName.BITS_PER_COMPONENT, 8) != 8) return null
        // Masque par couleur : la compression JPEG modifierait les valeurs comparées.
        if (image.getDictionaryObject(COSName.MASK) is COSArray) return null
        val softMask = image.getDictionaryObject(COSName.SMASK) as? COSDictionary
        if (softMask?.containsKey(COSName.getPDFName("Matte")) == true) return null
        val components = componentsOf(image.getDictionaryObject(COSName.COLORSPACE)) ?: return null
        val decode = image.getDictionaryObject(COSName.DECODE) as? COSArray
        return components.takeIf { decode == null || isIdentity(decode) }
    }

    private fun isIdentity(decode: COSArray): Boolean =
        (0 until decode.size()).all { (decode.getObject(it) as? COSNumber)?.floatValue() == (it % 2).toFloat() }

    private fun componentsOf(space: COSBase?): Int? = when (space) {
        COSName.DEVICERGB, COSName.RGB -> 3
        COSName.DEVICEGRAY, COSName.G -> 1
        is COSArray -> when (space.getObject(0)) {
            COSName.CALRGB -> 3
            COSName.CALGRAY -> 1
            COSName.ICCBASED -> (space.getObject(1) as? COSStream)?.getInt(COSName.N)?.takeIf { it == 1 || it == 3 }
            else -> null
        }
        else -> null
    }

    private fun decode(
        image: COSStream,
        width: Int,
        height: Int,
        components: Int,
        targetWidth: Int,
        targetHeight: Int,
    ): Bitmap? = try {
        when (singleFilter(image)) {
            in jpegFilters -> decodeJpeg(image, components, targetWidth, targetHeight)
            in losslessFilters -> image.createInputStream().use {
                decodeSamples(it, width, height, components, targetWidth, targetHeight)
            }
            else -> null
        }
    } catch (_: IOException) {
        null
    } catch (_: OutOfMemoryError) {
        // Une image trop grande pour cet appareil reste intacte ; les autres sont traitées.
        null
    }

    private fun singleFilter(image: COSStream): COSName? = when (val filters = image.filters) {
        is COSName -> filters
        is COSArray -> if (filters.size() == 1) filters.getObject(0) as? COSName else null
        else -> null
    }

    private fun decodeJpeg(image: COSStream, components: Int, targetWidth: Int, targetHeight: Int): Bitmap? {
        val parameters = image.getDictionaryObject(COSName.DECODE_PARMS, COSName.DP)
        if (parameters is COSDictionary && parameters.containsKey(COSName.getPDFName("ColorTransform"))) return null
        val raw = image.createRawInputStream().use(InputStream::readBytes)
        if (JpegSegments.components(raw) != components) return null
        // Un lecteur PDF ignore le profil du JPEG : on fait de même pour garder les mêmes couleurs.
        val bytes = JpegSegments.stripMetadata(raw, keepColorProfile = false) ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetWidth && bounds.outHeight / (sample * 2) >= targetHeight) sample *= 2
        if (bounds.outWidth.toLong() / sample * (bounds.outHeight / sample) > ImageLoader.maxPixels()) return null
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, ImageLoader.decodeOptions(sample))
    }

    /** Lit les échantillons ligne par ligne, en moyennant des blocs entiers pour limiter la mémoire. */
    private fun decodeSamples(
        input: InputStream,
        width: Int,
        height: Int,
        components: Int,
        targetWidth: Int,
        targetHeight: Int,
    ): Bitmap? {
        val block = max(1, min(width / targetWidth, height / targetHeight))
        val outWidth = width / block
        val outHeight = height / block
        if (outWidth.toLong() * outHeight > ImageLoader.maxPixels()) return null
        val result = createBitmap(outWidth, outHeight)
        val row = ByteArray(width * components)
        val sums = IntArray(outWidth * components)
        val pixels = IntArray(outWidth)
        val area = block * block
        for (y in 0 until outHeight) {
            sums.fill(0)
            repeat(block) {
                if (!readFully(input, row)) {
                    result.recycle()
                    return null
                }
                for (x in 0 until outWidth * block) {
                    for (c in 0 until components) {
                        sums[x / block * components + c] += row[x * components + c].toInt() and 0xFF
                    }
                }
            }
            for (x in 0 until outWidth) {
                val red = sums[x * components] / area
                pixels[x] = if (components == 1) {
                    Color.rgb(red, red, red)
                } else {
                    Color.rgb(red, sums[x * 3 + 1] / area, sums[x * 3 + 2] / area)
                }
            }
            result.setPixels(pixels, 0, outWidth, 0, y, outWidth, 1)
        }
        result.setHasAlpha(false)
        return result
    }

    private fun readFully(input: InputStream, buffer: ByteArray): Boolean {
        var offset = 0
        while (offset < buffer.size) {
            val count = input.read(buffer, offset, buffer.size - offset)
            if (count < 0) return false
            offset += count
        }
        return true
    }
}
