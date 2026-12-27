package com.siyagh.dossizo.engine.pdf

import com.siyagh.dossizo.core.ProcessingException
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import java.io.File
import java.io.IOException

/**
 * Valide un PDF avec PdfBox avant de le confier au moteur natif d'Android : les échecs sont
 * traduits en erreurs explicables, et presque aucun fichier corrompu n'atteint le code natif.
 */
object PdfInspector {
    private const val MAIN_MEMORY_BYTES = 32L * 1024 * 1024

    /** Renvoie le nombre de pages, ou lève l'erreur à expliquer à l'utilisateur. */
    fun inspect(file: File, tempDir: File): Int = open(file, tempDir) { document ->
        // Parcourt l'arbre des pages : un nœud manquant se révèle ici et non dans le moteur natif.
        document.pages.forEach { it.mediaBox }
        document.numberOfPages
    }

    /** Ouvre un document lisible et non protégé ; traduit tous les échecs de PdfBox. */
    inline fun <T> open(file: File, tempDir: File, block: (PDDocument) -> T): T = try {
        load(file, tempDir).use { document ->
            if (document.isEncrypted) throw ProcessingException.PdfProtected()
            if (document.numberOfPages <= 0) throw ProcessingException.PdfCorrupted()
            block(document)
        }
    } catch (e: InvalidPasswordException) {
        throw ProcessingException.PdfProtected(e)
    } catch (e: IOException) {
        throw ProcessingException.PdfCorrupted(e)
    } catch (e: OutOfMemoryError) {
        throw ProcessingException.TooLarge(e)
    } catch (e: StackOverflowError) {
        throw ProcessingException.PdfCorrupted(e)
    } catch (e: RuntimeException) {
        // PdfBox lève des exceptions variées (cast, index, argument) sur un fichier mal formé.
        if (e is kotlin.coroutines.cancellation.CancellationException) throw e
        throw ProcessingException.PdfCorrupted(e)
    }

    @PublishedApi
    internal fun load(file: File, tempDir: File): PDDocument =
        PDDocument.load(file, MemoryUsageSetting.setupMixed(MAIN_MEMORY_BYTES).setTempDir(tempDir))
}
