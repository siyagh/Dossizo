package com.siyagh.dossizo

import com.siyagh.dossizo.core.FileNames
import com.siyagh.dossizo.core.bytesToKbCeil
import com.siyagh.dossizo.core.kbToBytes
import com.siyagh.dossizo.core.parseCustomKb
import com.siyagh.dossizo.core.savedPercent
import com.siyagh.dossizo.engine.pdf.PageLayout
import com.siyagh.dossizo.ui.Crop
import com.siyagh.dossizo.ui.LimitChoice
import com.siyagh.dossizo.ui.SignatureOptions
import com.siyagh.dossizo.ui.SourceFile
import com.siyagh.dossizo.ui.WorkResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {
    @Test
    fun `un KB vaut 1000 octets`() {
        assertEquals(100_000L, kbToBytes(100))
        assertEquals(50_000L, LimitChoice(50).bytes)
    }

    @Test
    fun `le poids affiche n'est jamais inferieur au poids reel`() {
        assertEquals(0, bytesToKbCeil(0))
        assertEquals(1, bytesToKbCeil(1))
        assertEquals(100, bytesToKbCeil(100_000))
        assertEquals(101, bytesToKbCeil(100_001))
    }

    @Test
    fun `la taille libre accepte 10 a 10000`() {
        assertEquals(10, parseCustomKb("10"))
        assertEquals(10_000, parseCustomKb(" 10000 "))
        listOf("", "9", "10001", "-50", "12.5", "abc", "99999999999").forEach { assertNull(it, parseCustomKb(it)) }
    }

    @Test
    fun `le gain est arrondi vers le bas`() {
        assertEquals(66, savedPercent(300, 100))
        assertEquals(0, savedPercent(100, 100))
        assertEquals(0, savedPercent(100, 150))
        assertEquals(0, savedPercent(0, 0))
    }

    @Test
    fun `noms de fichiers`() {
        assertEquals("photo_98KB.jpg", FileNames.photo("photo.png", 97_400, "photo"))
        assertEquals("photo_98KB.jpg", FileNames.photo("1000012345.jpg", 98_000, "photo"))
        assertEquals("photo_98KB.jpg", FileNames.photo(null, 98_000, "photo"))
        assertEquals("cv_compresse.pdf", FileNames.compressedPdf("cv.pdf", "compresse", "document"))
        assertEquals("signature_140x60.png", FileNames.signature(140, 60, png = true))
    }

    @Test
    fun `un nom hostile ne permet pas de changer de dossier`() {
        assertEquals("passwd", FileNames.base("../../etc/passwd", "photo"))
        assertEquals("photo", FileNames.base("..", "photo"))
        assertEquals("a_b", FileNames.base("a:b.jpg", "photo"))
        assertEquals("archive.v2", FileNames.base("archive.v2.pdf", "document"))
        assertEquals(60, FileNames.base("x".repeat(300) + ".jpg", "photo").length)
    }

    @Test
    fun `le tampon exige un fichier sous la limite`() {
        val result = WorkResult("p", "n", "image/jpeg", 100_000, 400_000, limitBytes = 100_000)
        assertTrue(result.meetsLimit)
        assertFalse(result.copy(bytes = 100_001).meetsLimit)
        assertFalse(result.copy(limitBytes = null).meetsLimit)
    }

    @Test
    fun `proportions verrouillees de la signature`() {
        val source = SourceFile("p", null, 1, width = 1000, height = 500)
        val options = SignatureOptions().withCrop(Crop(), source)
        assertEquals("150", options.heightText)
        assertEquals("200", options.withHeight("100", source).widthText)
        assertEquals("300", options.withCrop(Crop(right = 0.5f), source).heightText)
        val free = options.copy(locked = false).withWidth("600", source)
        assertEquals("150", free.heightText)
        assertEquals("300", free.withLock(true, source).heightText)
        assertFalse(options.withWidth("", source).isValid)
    }

    @Test
    fun `mise en page A4 et taille d'image`() {
        val portrait = PageLayout.of(3000, 4000, a4 = true)
        assertTrue(portrait.pageHeight > portrait.pageWidth)
        val landscape = PageLayout.of(4000, 3000, a4 = true)
        assertTrue(landscape.pageWidth > landscape.pageHeight)
        assertTrue(landscape.imageWidth <= landscape.pageWidth - 2 * PageLayout.MARGIN + 0.01f)
        assertEquals(4f / 3, landscape.imageWidth / landscape.imageHeight, 0.001f)
        val exact = PageLayout.of(400, 200, a4 = false)
        assertEquals(300f, exact.pageWidth, 0.01f)
        assertEquals(exact.pageWidth, exact.imageWidth, 0f)
        assertEquals(PageLayout.A4_LONG, PageLayout.of(8000, 100, a4 = false).pageWidth, 0.01f)
    }
}
