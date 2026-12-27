package com.siyagh.dossizo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.exifinterface.media.ExifInterface
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.ExternalResource
import java.io.File
import java.util.Random

/** Dossier vidé après chaque test, et images dessinées de façon reproductible. */
class Fixtures : ExternalResource() {
    lateinit var dir: File
        private set

    override fun before() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        dir = File(context.cacheDir, "fixtures").apply {
            deleteRecursively()
            mkdirs()
        }
    }

    override fun after() {
        dir.deleteRecursively()
    }

    fun file(name: String) = File(dir, name)

    fun jpeg(name: String, bitmap: Bitmap, quality: Int = 95) = write(name, bitmap, Bitmap.CompressFormat.JPEG, quality)

    fun png(name: String, bitmap: Bitmap) = write(name, bitmap, Bitmap.CompressFormat.PNG, 100)

    fun write(name: String, bitmap: Bitmap, format: Bitmap.CompressFormat, quality: Int): File = file(name).also { file ->
        file.outputStream().use { bitmap.compress(format, quality, it) }
        bitmap.recycle()
    }

    companion object {
        /** Dégradé, formes nettes et grain : proche d'une vraie photo pour l'encodeur. */
        fun photo(width: Int, height: Int, seed: Long = 1, config: Bitmap.Config = Bitmap.Config.ARGB_8888): Bitmap {
            val random = Random(seed)
            val bitmap = Bitmap.createBitmap(width, height, config)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), color(random), color(random), Shader.TileMode.CLAMP)
            canvas.drawPaint(paint)
            paint.shader = null
            repeat(150 + random.nextInt(1500)) {
                paint.color = color(random)
                val x = random.nextFloat() * width
                val y = random.nextFloat() * height
                canvas.drawCircle(x, y, random.nextFloat() * width / 25 + 1, paint)
                canvas.drawLine(x, y, random.nextFloat() * width, y + random.nextFloat() * 50, paint)
            }
            return bitmap
        }

        /** Bruit pur : le cas le plus difficile à compresser. */
        fun noise(width: Int, height: Int, seed: Long = 1): Bitmap {
            val random = Random(seed)
            val pixels = IntArray(width * height) { random.nextInt() or (0xFF shl 24) }
            return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        }

        private fun color(random: Random) = Color.rgb(random.nextInt(256), random.nextInt(256), random.nextInt(256))

        fun addPrivateExif(file: File, orientation: Int) = ExifInterface(file).run {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            setLatLong(33.5731, -7.5898)
            setAttribute(ExifInterface.TAG_MAKE, "FabricantTest")
            setAttribute(ExifInterface.TAG_DATETIME, "2026:12:27 10:00:00")
            saveAttributes()
        }
    }
}
