package com.siyagh.dossizo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.siyagh.dossizo.core.ProcessingException
import com.siyagh.dossizo.engine.signature.CropArea
import com.siyagh.dossizo.engine.signature.SignatureEngine
import com.siyagh.dossizo.engine.signature.SignatureRequest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class SignatureEngineTest {
    @get:Rule
    val fixtures = Fixtures()

    private val full = CropArea(0f, 0f, 1f, 1f)

    @Test
    fun dimensionsExactesPourChaquePrereglage() {
        val source = paper()
        for ((width, height) in listOf(140 to 60, 300 to 80, 600 to 200, 4000 to 10)) {
            for (png in listOf(false, true)) {
                val image = run(source, SignatureRequest(full, width, height, cleanBackground = true, png = png, limitBytes = null))
                assertEquals(width, image.width)
                assertEquals(height, image.height)
            }
        }
    }

    @Test
    fun lePoidsMaximalEstRespecte() {
        val source = paper()
        for (kb in listOf(10, 20, 50)) {
            run(source, SignatureRequest(full, 600, 200, cleanBackground = false, png = false, limitBytes = kb * 1_000L))
            assertTrue(fixtures.file("out").length() <= kb * 1_000L)
        }
    }

    @Test
    fun limiteInatteignableExpliquee() {
        val source = fixtures.png("noise.png", Fixtures.noise(1000, 500))
        for (png in listOf(false, true)) {
            try {
                run(source, SignatureRequest(full, 1000, 500, cleanBackground = false, png = png, limitBytes = 10_000))
                fail()
            } catch (e: ProcessingException.SignatureLimitUnreachable) {
                assertEquals(png, e.png)
                run(source, SignatureRequest(full, 1000, 500, cleanBackground = false, png = png, limitBytes = e.smallestKb * 1_000L))
                assertTrue(fixtures.file("out").length() <= e.smallestKb * 1_000L)
            }
        }
    }

    @Test
    fun complementBlancSansDeformation() {
        val bitmap = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }
        val source = fixtures.png("carre.png", bitmap)
        val image = run(source, SignatureRequest(full, 300, 100, cleanBackground = false, png = true, limitBytes = null))
        assertEquals(Color.WHITE, image.getPixel(50, 50))
        assertEquals(Color.WHITE, image.getPixel(250, 50))
        assertEquals(Color.BLACK, image.getPixel(105, 50))
        assertEquals(Color.BLACK, image.getPixel(194, 50))
    }

    @Test
    fun recadrage() {
        val bitmap = Bitmap.createBitmap(1000, 1000, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        Canvas(bitmap).drawRect(500f, 500f, 1000f, 1000f, Paint().apply { color = Color.BLACK })
        val source = fixtures.png("quart.png", bitmap)
        val area = CropArea(0.5f, 0.5f, 1f, 1f)
        val image = run(source, SignatureRequest(area, 200, 200, cleanBackground = false, png = true, limitBytes = null))
        assertEquals(Color.BLACK, image.getPixel(3, 3))
        assertEquals(Color.BLACK, image.getPixel(196, 196))
    }

    @Test
    fun leFondDevientBlancEtLEncreReste() {
        val image = run(paper(), SignatureRequest(full, 600, 240, cleanBackground = true, png = true, limitBytes = null))
        // Papier ombré, dans les quatre coins.
        for ((x, y) in listOf(5 to 5, 594 to 5, 5 to 234, 594 to 234)) assertEquals("$x,$y", Color.WHITE, image.getPixel(x, y))
        val ink = image.getPixel(300, 120)
        assertTrue(Integer.toHexString(ink), Color.blue(ink) > Color.red(ink) + 30 && Color.red(ink) < 90)
    }

    /** Trait bleu épais sur un papier gris, avec une ombre qui s'assombrit vers la droite. */
    private fun paper(): File {
        val bitmap = Bitmap.createBitmap(1500, 600, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val shade = Paint().apply {
            shader = LinearGradient(0f, 0f, 1500f, 0f, Color.rgb(225, 220, 210), Color.rgb(140, 136, 130), Shader.TileMode.CLAMP)
        }
        canvas.drawPaint(shade)
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 30, 110)
            strokeWidth = 22f
        }
        canvas.drawLine(300f, 300f, 1200f, 300f, ink)
        canvas.drawLine(500f, 150f, 700f, 450f, ink)
        return fixtures.jpeg("papier.jpg", bitmap)
    }

    private fun run(source: File, request: SignatureRequest): Bitmap = runBlocking {
        val output = fixtures.file("out")
        val bytes = SignatureEngine().process(source, output, fixtures.file("before.jpg"), request)
        assertEquals(output.length(), bytes)
        BitmapFactory.decodeFile(output.path)
    }
}
