package com.siyagh.dossizo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.siyagh.dossizo.core.ProcessingException
import com.siyagh.dossizo.engine.image.ImageLoader
import com.siyagh.dossizo.engine.photo.PhotoEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class PhotoEngineTest {
    @get:Rule
    val fixtures = Fixtures()

    private val engine = PhotoEngine()

    /** Recette du cahier des charges : 30 photos variées, 3 limites, sous la limite ou échec expliqué. */
    @Test
    fun trentePhotosRespectentChaqueLimite() = runBlocking {
        val sizes = listOf(3000 to 2000, 1600 to 2400, 1200 to 1200, 800 to 600, 2600 to 1000, 480 to 640)
        val explained = AtomicInteger()
        var wellFilled = 0
        var reduced = 0
        for (index in 0 until 30) {
            val (width, height) = sizes[index % sizes.size]
            val bitmap = if (index % 10 == 9) {
                Fixtures.noise(width / 2, height / 2, index.toLong())
            } else {
                Fixtures.photo(width, height, index.toLong())
            }
            val source = when (index % 3) {
                0 -> fixtures.jpeg("$index.jpg", bitmap)
                1 -> fixtures.png("$index.png", bitmap)
                else -> @Suppress("DEPRECATION") fixtures.write("$index.webp", bitmap, Bitmap.CompressFormat.WEBP, 90)
            }
            for (kb in listOf(50, 100, 200)) {
                val output = fixtures.file("out.jpg")
                try {
                    val result = engine.reduce(source, output, kb * 1_000L)
                    assertTrue("photo $index à $kb KB : ${output.length()}", output.length() <= kb * 1_000L)
                    assertEquals(output.length(), result.bytes)
                    assertDecodes(output, result.width, result.height)
                    if (result.width < width && !result.alreadyCompliant && index % 10 != 9) {
                        reduced++
                        if (output.length() >= kb * 900L) wellFilled++
                    }
                } catch (e: ProcessingException.LimitUnreachable) {
                    explained.incrementAndGet()
                    assertTrue(e.smallestKb > kb)
                }
            }
            source.delete()
        }
        Log.i(TAG, "Photos réduites : $wellFilled sur $reduced entre 90 et 100 % de la limite ; ${explained.get()} échecs expliqués")
        assertTrue("$wellFilled/$reduced", wellFilled >= reduced * 0.9)
    }

    @Test
    fun limiteInatteignableProposeUneTailleQuiFonctionne() = runBlocking {
        val source = fixtures.png("noise.png", Fixtures.noise(900, 700))
        val output = fixtures.file("out.jpg")
        try {
            engine.reduce(source, output, 2_000)
            fail("Du bruit ne peut pas tenir dans 2 KB")
        } catch (e: ProcessingException.LimitUnreachable) {
            assertFalse(output.exists())
            engine.reduce(source, output, e.smallestKb * 1_000L)
            assertTrue(output.length() <= e.smallestKb * 1_000L)
        }
    }

    @Test
    fun photoDeDouzeMegapixels() = runBlocking {
        val source = fixtures.jpeg("12mpx.jpg", Fixtures.photo(4000, 3000, 7))
        val output = fixtures.file("out.jpg")
        for (kb in listOf(50, 100, 200, 1000)) {
            val start = System.nanoTime()
            engine.reduce(source, output, kb * 1_000L)
            val elapsed = (System.nanoTime() - start) / 1_000_000
            Log.i(TAG, "12 Mpx vers $kb KB : $elapsed ms sur ${Build.MODEL} API ${Build.VERSION.SDK_INT}")
            assertTrue(output.length() <= kb * 1_000L)
        }
    }

    @Test
    fun tresGrandePhotoSansErreurMemoire() = runBlocking {
        val source = fixtures.jpeg("30mpx.jpg", Fixtures.photo(6000, 5000, 3, Bitmap.Config.RGB_565))
        val output = fixtures.file("out.jpg")
        engine.reduce(source, output, 200_000)
        assertTrue(output.length() <= 200_000)
    }

    @Test
    fun portraitExifRestePortraitSansGps() = runBlocking {
        val source = fixtures.jpeg("portrait.jpg", halves(1600, 1200))
        Fixtures.addPrivateExif(source, ExifInterface.ORIENTATION_ROTATE_90)
        val before = source.readBytes()
        val output = fixtures.file("out.jpg")
        val result = engine.reduce(source, output, 20_000)
        assertFalse(result.alreadyCompliant)
        assertTrue(result.height > result.width)
        assertEquals(1, orientationOf(output))
        assertNoPrivateData(output)
        // La moitié gauche rouge se retrouve en haut après une rotation de 90°.
        val image = BitmapFactory.decodeFile(output.path)
        assertRed(image.getPixel(image.width / 2, image.height / 8))
        assertBlue(image.getPixel(image.width / 2, image.height * 7 / 8))
        assertArrayEquals("L'original a changé", before, source.readBytes())
    }

    @Test
    fun lesHuitOrientationsSontRedressees() = runBlocking {
        for (orientation in 1..8) {
            val source = fixtures.jpeg("o$orientation.jpg", corner(400, 240))
            Fixtures.addPrivateExif(source, orientation)
            val image = ImageLoader.load(source)
            val swapped = orientation >= 5
            assertEquals("orientation $orientation", if (swapped) 240 else 400, image.width)
            // Position attendue du coin supérieur gauche d'origine, d'après la norme EXIF.
            val right = orientation in listOf(2, 3, 6, 7)
            val bottom = orientation in listOf(3, 4, 7, 8)
            val x = if (right) image.width - 20 else 20
            val y = if (bottom) image.height - 20 else 20
            assertRed(image.getPixel(x, y))
        }
    }

    @Test
    fun photoDejaConformeNonReencodee() = runBlocking {
        val source = fixtures.jpeg("petite.jpg", halves(500, 300), 80)
        val pixels = pixelsOf(source)
        Fixtures.addPrivateExif(source, ExifInterface.ORIENTATION_ROTATE_90)
        val output = fixtures.file("out.jpg")
        val result = engine.reduce(source, output, 100_000)
        assertTrue(result.alreadyCompliant)
        assertArrayEquals(pixels, pixelsOf(output))
        assertNoPrivateData(output)
        assertEquals("Le portrait doit rester un portrait", ExifInterface.ORIENTATION_ROTATE_90, orientationOf(output))
        assertEquals(300, result.width)
        assertEquals(500, result.height)
    }

    @Test
    fun transparenceSurFondBlanc() = runBlocking {
        val bitmap = Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawRect(200f, 100f, 400f, 300f, Paint().apply { color = Color.RED })
        val output = fixtures.file("out.jpg")
        engine.reduce(fixtures.png("transparent.png", bitmap), output, 50_000)
        val image = BitmapFactory.decodeFile(output.path)
        assertTrue(Color.red(image.getPixel(10, 10)) > 250 && Color.green(image.getPixel(10, 10)) > 250)
        assertRed(image.getPixel(300, 200))
    }

    @Test
    fun fichierIllisible() {
        val broken = fixtures.file("broken.jpg").apply { writeBytes(ByteArray(5_000) { it.toByte() }) }
        try {
            runBlocking { engine.reduce(broken, fixtures.file("out.jpg"), 50_000) }
            fail()
        } catch (_: ProcessingException.UnreadableImage) {
            assertFalse(fixtures.file("out.jpg").exists())
        }
    }

    @Test
    fun annulationReelle() = runBlocking {
        val source = fixtures.jpeg("12mpx.jpg", Fixtures.photo(4000, 3000, 7))
        val output = fixtures.file("out.jpg")
        val job = launch(Dispatchers.Default) { engine.reduce(source, output, 1_000_000) }
        delay(150)
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
        assertFalse(output.exists())
    }

    private fun halves(width: Int, height: Int): Bitmap {
        val bitmap = Fixtures.photo(width, height, 5)
        val canvas = Canvas(bitmap)
        canvas.drawRect(0f, 0f, width / 2f, height.toFloat(), Paint().apply { color = Color.RED })
        canvas.drawRect(width * 0.75f, 0f, width.toFloat(), height.toFloat(), Paint().apply { color = Color.BLUE })
        return bitmap
    }

    private fun corner(width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(Color.BLUE)
            drawRect(0f, 0f, 80f, 80f, Paint().apply { color = Color.RED })
        }
        return bitmap
    }

    private fun assertRed(color: Int) =
        assertTrue(Integer.toHexString(color), Color.red(color) > 200 && Color.green(color) < 70 && Color.blue(color) < 70)

    private fun assertBlue(color: Int) =
        assertTrue(Integer.toHexString(color), Color.blue(color) > 200 && Color.red(color) < 70)

    private fun assertDecodes(file: File, width: Int, height: Int) {
        val image = BitmapFactory.decodeFile(file.path)
        assertEquals(width, image.width)
        assertEquals(height, image.height)
        image.recycle()
    }

    private fun assertNoPrivateData(file: File) {
        val exif = ExifInterface(file)
        assertNull(exif.latLong)
        assertNull(exif.getAttribute(ExifInterface.TAG_MAKE))
        assertNull(exif.getAttribute(ExifInterface.TAG_DATETIME))
        assertFalse(String(file.readBytes(), Charsets.ISO_8859_1).contains("FabricantTest"))
    }

    private fun orientationOf(file: File) =
        ExifInterface(file).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1).let { if (abs(it) == 0) 1 else it }

    private fun pixelsOf(file: File): IntArray {
        val image = BitmapFactory.decodeFile(file.path)
        return IntArray(image.width * image.height).also { image.getPixels(it, 0, image.width, 0, 0, image.width, image.height) }
    }

    private companion object {
        const val TAG = "DossizoTest"
    }
}
