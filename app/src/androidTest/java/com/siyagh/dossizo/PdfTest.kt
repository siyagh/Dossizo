package com.siyagh.dossizo

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.siyagh.dossizo.core.ProcessingException
import com.siyagh.dossizo.engine.pdf.PdfCompression
import com.siyagh.dossizo.engine.pdf.PdfCompressor
import com.siyagh.dossizo.engine.pdf.PdfInspector
import com.siyagh.dossizo.engine.pdf.PdfLevel
import com.siyagh.dossizo.engine.pdf.PdfPhoto
import com.siyagh.dossizo.engine.pdf.PdfPreview
import com.siyagh.dossizo.engine.pdf.PhotosToPdfEngine
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceGray
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.PDSignature
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDSignatureField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Random
import java.util.zip.DeflaterOutputStream
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class PdfTest {
    @get:Rule
    val fixtures = Fixtures()

    private val output get() = fixtures.file("out.pdf")

    @Test
    fun texteLiensFormulaireEtOrdreConserves() {
        val source = document { doc ->
            val form = PDAcroForm(doc)
            doc.documentCatalog.acroForm = form
            repeat(3) { index ->
                val page = page(doc) { content ->
                    text(content, "Page ${index + 1} : dossier de candidature", 750f)
                    content.drawImage(JPEGFactory.createFromImage(doc, Fixtures.photo(1600, 1200, index + 1L), 0.95f), 72f, 300f, 400f, 300f)
                }
                val link = PDAnnotationLink().apply {
                    rectangle = PDRectangle(72f, 740f, 200f, 20f)
                    action = PDActionURI().apply { uri = "https://example.com/$index" }
                }
                page.annotations = listOf(link)
            }
            form.fields.add(PDTextField(form).apply { partialName = "nom" })
        }
        val text = textOf(source)
        for (level in PdfLevel.entries) {
            val result = compress(source, level)
            assertFalse(result.alreadyOptimized)
            assertTrue(output.length() < source.length())
            assertEquals(output.length(), result.bytes)
            assertEquals(text, textOf(output))
            PDDocument.load(output).use { doc ->
                assertEquals(3, doc.numberOfPages)
                repeat(3) {
                    val link = doc.getPage(it).annotations.single() as PDAnnotationLink
                    assertEquals("https://example.com/$it", (link.action as PDActionURI).uri)
                }
                assertEquals("nom", doc.documentCatalog.acroForm.fields.single().partialName)
            }
            Log.i("DossizoTest", "PDF $level : ${source.length()} -> ${output.length()} octets")
        }
        assertSimilar(source, output)
    }

    @Test
    fun pdfDeTexteDejaOptimise() {
        val source = document { doc -> page(doc) { text(it, "Uniquement du texte", 700f) } }
        val result = compress(source)
        assertTrue(result.alreadyOptimized)
        assertArrayEquals(source.readBytes(), output.readBytes())
    }

    @Test
    fun imagePartageeTraiteeUneFois() {
        val source = document { doc ->
            val shared = JPEGFactory.createFromImage(doc, Fixtures.photo(1600, 1200), 0.95f)
            repeat(4) { page(doc) { it.drawImage(shared, 72f, 300f, 400f, 300f) } }
        }
        compress(source)
        PDDocument.load(output).use { doc ->
            assertEquals(1, (0 until 4).map { imagesOf(doc, it).single().cosObject }.distinctBy { System.identityHashCode(it) }.size)
        }
        assertTrue(output.length() < source.length() / 2)
    }

    @Test
    fun imagePartageeGardeLaResolutionDuPlusGrandAffichage() {
        val source = document { doc ->
            val shared = JPEGFactory.createFromImage(doc, Fixtures.photo(2400, 1800), 0.95f)
            page(doc) { it.drawImage(shared, 72f, 700f, 40f, 30f) }
            page(doc) { it.drawImage(shared, 72f, 300f, 432f, 324f) }
        }
        compress(source)
        // 432 points = 6 pouces, soit 900 pixels à 150 ppp.
        PDDocument.load(output).use { assertEquals(900, imagesOf(it, 1).single().width) }
    }

    @Test
    fun transparenceConservee() {
        val bitmap = Fixtures.noise(900, 900).copy(Bitmap.Config.ARGB_8888, true)
        bitmap.setHasAlpha(true)
        val clear = IntArray(900 * 450)
        bitmap.setPixels(clear, 0, 900, 0, 0, 900, 450)
        val source = document { doc ->
            page(doc) {
                it.setNonStrokingColor(0, 128, 0)
                it.addRect(0f, 0f, 595f, 842f)
                it.fill()
                it.drawImage(LosslessFactory.createFromImage(doc, bitmap), 72f, 300f, 300f, 300f)
            }
        }
        assertFalse(compress(source).alreadyOptimized)
        PDDocument.load(output).use { assertTrue(imagesOf(it, 0).single().cosObject.containsKey(COSName.SMASK)) }
        val page = PdfPreview.render(output, 842)
        // Le haut de l'image est transparent : le fond vert doit rester visible.
        val color = page.getPixel(220, 842 - 550)
        assertTrue(Integer.toHexString(color), Color.green(color) > 100 && Color.red(color) < 40)
    }

    @Test
    fun imageGriseRecompresseeSansDerive() {
        val random = Random(4)
        val samples = ByteArray(1200 * 1200) { (it % 1200 / 6 + random.nextInt(30)).toByte() }
        val source = document { doc ->
            page(doc) { it.drawImage(raw(doc, samples, 1200, 1200, 8, gray = true), 72f, 300f, 300f, 300f) }
        }
        assertFalse(compress(source).alreadyOptimized)
        assertSimilar(source, output)
    }

    @Test
    fun cmjnEtNoirEtBlancIntacts() {
        val random = Random(2)
        val cmyk = ByteArray(300 * 300 * 4).also(random::nextBytes)
        val bits = ByteArray(1200 / 8 * 1200).also(random::nextBytes)
        val source = document { doc ->
            page(doc) {
                it.drawImage(raw(doc, cmyk, 300, 300, 8, gray = false), 72f, 400f, 50f, 50f)
                it.drawImage(raw(doc, bits, 1200, 1200, 1, gray = true), 72f, 100f, 50f, 50f)
                it.drawImage(JPEGFactory.createFromImage(doc, Fixtures.photo(1600, 1200), 0.95f), 200f, 100f, 300f, 225f)
            }
        }
        val before = PDDocument.load(source).use { doc -> imagesOf(doc, 0).map { it.cosObject.createRawInputStream().readBytes() } }
        assertFalse(compress(source).alreadyOptimized)
        PDDocument.load(output).use { doc ->
            val after = imagesOf(doc, 0).map { it.cosObject.createRawInputStream().readBytes() }
            assertArrayEquals(before[0], after[0])
            assertArrayEquals(before[1], after[1])
            assertTrue(after[2].size < before[2].size)
        }
    }

    @Test
    fun pdfProtege() {
        for (userPassword in listOf("secret", "")) {
            val source = document { doc ->
                page(doc) { text(it, "Confidentiel", 700f) }
                doc.protect(StandardProtectionPolicy("owner", userPassword, AccessPermission()).apply { encryptionKeyLength = 128 })
            }
            expect<ProcessingException.PdfProtected> { compress(source) }
        }
    }

    @Test
    fun pdfCorrompu() {
        val junk = fixtures.file("junk.pdf").apply { writeBytes(ByteArray(20_000) { (it * 31).toByte() }) }
        expect<ProcessingException.PdfCorrupted> { compress(junk) }
        expect<ProcessingException.PdfCorrupted> { PdfInspector.inspect(junk, fixtures.dir) }
        val header = fixtures.file("header.pdf").apply { writeText("%PDF-1.7\n1 0 obj\n<< /Type /Catalog >>\nendobj\n") }
        expect<ProcessingException.PdfCorrupted> { compress(header) }
        expect<ProcessingException.PdfCorrupted> { PdfInspector.inspect(header, fixtures.dir) }
    }

    /** Coupe et altère un PDF de nombreuses façons : une erreur expliquée est admise, jamais un arrêt. */
    @Test
    fun pdfAbimesSansPlantage() {
        val source = document { doc ->
            repeat(3) { index ->
                page(doc) {
                    text(it, "Page $index", 700f)
                    it.drawImage(JPEGFactory.createFromImage(doc, Fixtures.photo(400, 300, index + 1L), 0.8f), 72f, 300f, 200f, 150f)
                }
            }
        }
        val bytes = source.readBytes()
        val random = Random(11)
        val damaged = fixtures.file("damaged.pdf")
        var refused = 0
        repeat(80) { round ->
            val copy = if (round < 30) {
                bytes.copyOf(bytes.size * (round + 1) / 31)
            } else {
                bytes.copyOf().also { copy ->
                    // Vise la structure (fin du fichier) une fois sur deux.
                    repeat(1 + round % 12) {
                        val from = if (round % 2 == 0) copy.size - 2_500 else 0
                        copy[from + random.nextInt(copy.size - from)] = random.nextInt(256).toByte()
                    }
                }
            }
            damaged.writeBytes(copy)
            try {
                PdfInspector.inspect(damaged, fixtures.dir)
                PdfPreview.render(damaged, 200)
                runBlocking { PdfCompressor(fixtures.dir).compress(damaged, output, PdfLevel.BALANCED, true) {} }
                PdfPreview.render(output, 200)
            } catch (_: ProcessingException) {
                refused++
            }
        }
        Log.i("DossizoTest", "PDF abîmés : $refused refusés sur 80, aucun plantage")
    }

    @Test
    fun pdfSigneDemandeConfirmation() {
        val source = document { doc ->
            page(doc) { it.drawImage(JPEGFactory.createFromImage(doc, Fixtures.photo(1600, 1200), 0.95f), 72f, 300f, 400f, 300f) }
            val form = PDAcroForm(doc)
            doc.documentCatalog.acroForm = form
            val field = PDSignatureField(form)
            field.value = PDSignature().apply {
                setFilter(PDSignature.FILTER_ADOBE_PPKLITE)
                setSubFilter(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED)
                contents = ByteArray(64)
                byteRange = intArrayOf(0, 10, 20, 10)
            }
            form.fields.add(field)
        }
        expect<ProcessingException.PdfSigned> { compress(source) }
        val result = runBlocking { PdfCompressor(fixtures.dir).compress(source, output, PdfLevel.BALANCED, true) {} }
        assertFalse(result.alreadyOptimized)
    }

    @Test
    fun photosVersPdf() = runBlocking {
        val photos = List(20) { index ->
            val landscape = index % 2 == 0
            val bitmap = Fixtures.photo(if (landscape) 1600 else 900, if (landscape) 900 else 1600, index + 1L)
            PdfPhoto(fixtures.jpeg("p$index.jpg", bitmap), if (index == 0) 90 else 0)
        }
        for (a4 in listOf(true, false)) {
            var progress = 0f
            PhotosToPdfEngine(fixtures.dir).create(photos, output, a4, PdfLevel.BALANCED) { progress = it }
            assertTrue(progress > 0.9f)
            PDDocument.load(output).use { doc ->
                assertEquals(20, doc.numberOfPages)
                doc.pages.forEachIndexed { index, page ->
                    // La première photo est en paysage mais tournée d'un quart de tour.
                    val landscape = index % 2 == 0 && index != 0
                    assertEquals("page $index", landscape, page.mediaBox.width > page.mediaBox.height)
                }
            }
        }
    }

    @Test
    fun rotationDansLeSensHoraire() = runBlocking {
        val bitmap = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        bitmap.setPixels(IntArray(200 * 400) { Color.RED }, 0, 200, 0, 0, 200, 400)
        val photo = PdfPhoto(fixtures.jpeg("rot.jpg", bitmap), 90)
        PhotosToPdfEngine(fixtures.dir).create(listOf(photo), output, false, PdfLevel.QUALITY) {}
        val page = PdfPreview.render(output, 400)
        assertTrue(Color.red(page.getPixel(200, 50)) > 200)
        assertTrue(Color.blue(page.getPixel(200, 350)) > 200)
    }

    /** Android 7 arrêtait l'application à l'ouverture qui suit un échec, une fois le finaliseur passé. */
    @Test
    fun unPdfValideSOuvreApresDesEchecs() {
        val junk = fixtures.file("junk.pdf").apply { writeBytes(ByteArray(20_000) { (it * 31).toByte() }) }
        val valid = document { doc -> page(doc) { text(it, "Valide", 700f) } }
        repeat(5) {
            expect<ProcessingException.PdfCorrupted> { PdfPreview.pageCount(junk) }
            Runtime.getRuntime().gc()
            System.runFinalization()
            assertEquals(1, PdfPreview.pageCount(valid))
        }
    }

    // --- Outils

    private fun compress(source: File, level: PdfLevel = PdfLevel.BALANCED): PdfCompression {
        val before = source.readBytes()
        return runBlocking { PdfCompressor(fixtures.dir).compress(source, output, level, false) {} }
            .also { assertArrayEquals("L'original a changé", before, source.readBytes()) }
    }

    private inline fun <reified T : Throwable> expect(block: () -> Unit) {
        try {
            block()
        } catch (e: Throwable) {
            if (e !is T) throw AssertionError("Attendu ${T::class.simpleName}, obtenu $e", e)
            return
        }
        fail("Attendu ${T::class.simpleName}")
    }

    private fun document(build: (PDDocument) -> Unit): File = fixtures.file("source.pdf").also { file ->
        PDDocument().use {
            build(it)
            it.save(file)
        }
    }

    private fun page(doc: PDDocument, draw: (PDPageContentStream) -> Unit): PDPage {
        val page = PDPage(PDRectangle.A4)
        doc.addPage(page)
        PDPageContentStream(doc, page).use(draw)
        return page
    }

    private fun text(content: PDPageContentStream, value: String, y: Float) = content.run {
        beginText()
        setFont(PDType1Font.HELVETICA, 14f)
        newLineAtOffset(72f, y)
        showText(value)
        endText()
    }

    private fun raw(doc: PDDocument, samples: ByteArray, width: Int, height: Int, bits: Int, gray: Boolean): PDImageXObject {
        val packed = ByteArrayOutputStream().also { out -> DeflaterOutputStream(out).use { it.write(samples) } }.toByteArray()
        return PDImageXObject(doc, ByteArrayInputStream(packed), COSName.FLATE_DECODE, width, height, bits, PDDeviceGray.INSTANCE)
            .apply { if (!gray) cosObject.setItem(COSName.COLORSPACE, COSName.DEVICECMYK) }
    }

    private fun imagesOf(doc: PDDocument, page: Int): List<PDImageXObject> {
        val resources = doc.getPage(page).resources
        return resources.xObjectNames.sortedBy { it.name.filter(Char::isDigit).toInt() }
            .map { PDImageXObject(com.tom_roush.pdfbox.pdmodel.common.PDStream(rawObject(resources.cosObject, it)), resources) }
    }

    private fun rawObject(resources: com.tom_roush.pdfbox.cos.COSDictionary, name: COSName) =
        (resources.getDictionaryObject(COSName.XOBJECT) as com.tom_roush.pdfbox.cos.COSDictionary).getDictionaryObject(name) as COSStream

    private fun textOf(file: File) = PDDocument.load(file).use { PDFTextStripper().getText(it) }

    /** Compare l'affichage de la première page, réduit pour ignorer les détails fins. */
    private fun assertSimilar(first: File, second: File) {
        val a = Bitmap.createScaledBitmap(PdfPreview.render(first, 842), 60, 84, true)
        val b = Bitmap.createScaledBitmap(PdfPreview.render(second, 842), 60, 84, true)
        var total = 0L
        for (y in 0 until 84) for (x in 0 until 60) {
            val p = a.getPixel(x, y)
            val q = b.getPixel(x, y)
            total += abs(Color.red(p) - Color.red(q)) + abs(Color.green(p) - Color.green(q)) + abs(Color.blue(p) - Color.blue(q))
        }
        val mean = total / (60.0 * 84 * 3)
        assertTrue("écart moyen $mean", mean < 4)
    }
}
