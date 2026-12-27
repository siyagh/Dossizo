package com.siyagh.dossizo

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.siyagh.dossizo.ads.AdHistory
import com.siyagh.dossizo.core.ProcessingException
import com.siyagh.dossizo.data.FileStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.regex.Pattern

/** Parcours complets, du fichier reçu à l'enregistrement par le sélecteur du système. */
@RunWith(AndroidJUnit4::class)
class FlowTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private var scenario: ActivityScenario<MainActivity>? = null

    /** Première opération à chaque test : aucune publicité ne doit apparaître. */
    @Before
    fun resetAds() = runBlocking {
        (context.applicationContext as DossizoApp).preferences.updateAdHistory { AdHistory() }
    }

    @After
    fun close() {
        scenario?.close()
    }

    @Test
    fun photoRecueReduiteEtEnregistree() {
        share("photo.jpg", "image/jpeg")
        click(R.string.tool_photo)
        waitFor(text(R.string.size_kb, "50"))
        compose.onNodeWithText(text(R.string.size_kb, "50")).performScrollTo().performClick()
        click(R.string.action_reduce)
        waitFor(text(R.string.result_title))
        waitFor(text(R.string.stamp_ready).uppercase())
        scenario!!.recreate()
        waitFor(text(R.string.stamp_ready).uppercase())
        saveWithSystemPicker()
        waitFor(text(R.string.save_again))
        // Enregistré : quitter ne demande plus de confirmation.
        compose.onNodeWithContentDescription(text(R.string.back)).performClick()
        waitFor(text(R.string.tagline))
    }

    @Test
    fun resultatNonEnregistreDemandeConfirmation() {
        share("photo.jpg", "image/jpeg")
        click(R.string.tool_photo)
        click(R.string.action_reduce)
        waitFor(text(R.string.save))
        compose.onNodeWithContentDescription(text(R.string.back)).performClick()
        waitFor(text(R.string.leave_title))
        click(R.string.leave_stay)
        compose.onNodeWithText(text(R.string.save)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.back)).performClick()
        click(R.string.leave_confirm)
        waitFor(text(R.string.tagline))
    }

    @Test
    fun tailleLibreInvalidePuisValide() {
        share("photo.jpg", "image/jpeg")
        click(R.string.tool_photo)
        waitFor(text(R.string.limit_custom))
        compose.onNodeWithText(text(R.string.limit_custom)).performScrollTo().performClick()
        val field = compose.onNode(hasSetTextAction())
        field.performScrollTo().performTextReplacement("5")
        waitFor(text(R.string.limit_custom_error, 10, 10_000))
        field.performTextReplacement("40")
        click(R.string.action_reduce)
        waitFor(text(R.string.stamp_ready).uppercase())
    }

    /** Un aperçu qui finit de charger ne doit pas déplacer les boutons sous le doigt. */
    @Test
    fun reglagesImmobilesPendantLeChargement() {
        share("photo.jpg", "image/jpeg")
        click(R.string.tool_photo)
        waitFor(text(R.string.limit_custom))
        val chip = compose.onNodeWithText(text(R.string.limit_custom))
        val before = chip.getUnclippedBoundsInRoot().top
        compose.waitUntil("aperçu absent", TIMEOUT) {
            compose.onAllNodesWithContentDescription(text(R.string.preview_source)).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(before.value, chip.getUnclippedBoundsInRoot().top.value, 1f)
    }

    @Test
    fun signatureRecueEtEnregistree() {
        share("signature.jpg", "image/jpeg")
        click(R.string.tool_signature)
        waitFor("140 × 60")
        compose.onNodeWithText("140 × 60").performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.clean_background)).performScrollTo().performClick()
        click(R.string.action_resize)
        waitFor(text(R.string.result_title))
        assertTrue(compose.onAllNodesWithText(text(R.string.dimensions, 140, 60), substring = true).fetchSemanticsNodes().isNotEmpty())
        saveWithSystemPicker()
        waitFor(text(R.string.save_again))
    }

    @Test
    fun photoRecueVersPdf() {
        share("photo.jpg", "image/jpeg")
        click(R.string.tool_photos_pdf)
        waitFor(text(R.string.photo_position, 1))
        compose.onNodeWithContentDescription(text(R.string.rotate_photo, 1)).performScrollTo().performClick()
        click(R.string.action_create_pdf)
        waitFor(text(R.string.first_page))
        saveWithSystemPicker()
        waitFor(text(R.string.save_again))
    }

    @Test
    fun pdfRecuDejaOptimise() {
        share("cv.pdf", "application/pdf")
        click(R.string.action_compress)
        waitFor(text(R.string.note_already_optimized))
        saveWithSystemPicker()
        waitFor(text(R.string.save_again))
    }

    @Test
    fun adressesDangereusesRefusees() {
        val store = FileStore(context)
        val secret = File(context.filesDir, "secret.txt").apply { writeText("secret") }
        try {
            for (uri in listOf(Uri.fromFile(secret), Uri.parse("content://${context.packageName}.files/shared/x"))) {
                try {
                    runBlocking { store.import(uri) }
                    fail("$uri acceptée")
                } catch (_: ProcessingException.SourceUnavailable) {
                    // Attendu.
                }
            }
        } finally {
            secret.delete()
        }
    }

    // --- Outils

    private fun share(name: String, mime: String) {
        val uri = Uri.parse("content://com.siyagh.dossizo.test.sharing/$name")
        val intent = Intent(Intent.ACTION_SEND)
            .setComponent(ComponentName(context, MainActivity::class.java))
            .setType(mime)
            .putExtra(Intent.EXTRA_STREAM, uri)
        scenario = ActivityScenario.launch(intent)
        // L'accueil, visible pendant l'import, porte les mêmes noms d'outils.
        if (mime.startsWith("image/")) waitFor(text(R.string.received_title))
    }

    private fun text(id: Int, vararg args: Any): String {
        var value = ""
        scenario!!.onActivity { value = it.getString(id, *args) }
        return value
    }

    private fun waitFor(value: String) = compose.waitUntil("« $value » absent", TIMEOUT) {
        try {
            compose.onAllNodes(hasText(value)).fetchSemanticsNodes().isNotEmpty()
        } catch (_: IllegalStateException) {
            // Le sélecteur du système masque encore l'application.
            false
        }
    }

    private fun click(id: Int) {
        waitFor(text(id))
        compose.onNodeWithText(text(id)).performClick()
    }

    private fun saveWithSystemPicker() {
        compose.onNodeWithText(text(R.string.save)).performClick()
        val label = Pattern.compile("save|enregistrer", Pattern.CASE_INSENSITIVE)
        val picker = By.pkg(Pattern.compile("com\\.(google\\.)?android\\.documentsui"))
        assertNotNull("Sélecteur absent", device.wait(Until.findObject(picker), TIMEOUT))
        val enabledSave = By.text(label).pkg(Pattern.compile(".*documentsui")).enabled(true)
        if (device.wait(Until.findObject(enabledSave), 3_000) == null) {
            // Android 7 ouvre « Récents », où l'on ne peut rien enregistrer : on choisit Téléchargements.
            device.findObject(By.desc("Show roots")).click()
            device.wait(Until.findObject(By.text("Downloads")), TIMEOUT).click()
            device.waitForIdle()
            device.pressBack() // Ferme le clavier, qui recouvre le bouton.
            assertNotNull("Bouton Enregistrer absent", device.wait(Until.findObject(enabledSave), TIMEOUT))
        }
        repeat(5) {
            device.waitForIdle()
            device.findObject(enabledSave)?.click()
            if (device.wait(Until.gone(picker), 2_000)) return
        }
        fail("Le sélecteur ne s'est pas fermé")
    }

    private companion object {
        const val TIMEOUT = 15_000L
    }
}
