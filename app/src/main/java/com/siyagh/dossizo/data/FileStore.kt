package com.siyagh.dossizo.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.siyagh.dossizo.core.ProcessingException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.UUID

data class ImportedFile(val file: File, val name: String?)

/** Copies de travail dans le cache privé, enregistrement et partage. L'original n'est jamais ouvert en écriture. */
class FileStore(private val context: Context) {
    private val workDir = File(context.cacheDir, "work")
    private val sharedDir = File(context.cacheDir, "shared")
    private val resolver: ContentResolver get() = context.contentResolver

    val tempDir: File get() = workDir.apply { mkdirs() }

    fun newFile(extension: String) = File(tempDir, "${UUID.randomUUID()}.$extension")

    suspend fun import(uri: Uri): ImportedFile = withContext(Dispatchers.IO) {
        // Une autre application pourrait désigner un fichier privé avec une adresse file:// ou notre propre fournisseur.
        if (uri.scheme != ContentResolver.SCHEME_CONTENT || uri.authority == authority) {
            throw ProcessingException.SourceUnavailable()
        }
        val target = newFile("src")
        try {
            val input = resolver.openInputStream(uri) ?: throw ProcessingException.SourceUnavailable()
            input.use { source ->
                target.outputStream().use { sink ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = source.read(buffer)
                        if (count < 0) break
                        try {
                            sink.write(buffer, 0, count)
                        } catch (e: IOException) {
                            throw ProcessingException.StorageFull(e)
                        }
                    }
                }
            }
            if (target.length() == 0L) throw ProcessingException.SourceUnavailable()
            ImportedFile(target, displayName(uri))
        } catch (e: Exception) {
            target.delete()
            throw when (e) {
                is IOException, is SecurityException -> ProcessingException.SourceUnavailable(e)
                else -> e
            }
        }
    }

    /** Copie [file] vers le document choisi, puis vérifie le nombre d'octets écrits. */
    suspend fun save(file: File, destination: Uri): Boolean = withContext(Dispatchers.IO) {
        val saved = try {
            val output = resolver.openOutputStream(destination, "wt") ?: throw FileNotFoundException()
            output.use { sink -> file.inputStream().use { it.copyTo(sink) } } == file.length()
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
        if (!saved) deletePartial(destination)
        saved
    }

    suspend fun share(file: File, name: String): Uri = withContext(Dispatchers.IO) {
        try {
            val folder = File(sharedDir, UUID.randomUUID().toString()).apply { mkdirs() }
            FileProvider.getUriForFile(context, authority, file.copyTo(File(folder, name)))
        } catch (e: IOException) {
            throw ProcessingException.StorageFull(e)
        }
    }

    suspend fun clearWork() = withContext(Dispatchers.IO) {
        workDir.listFiles()?.forEach { it.deleteRecursively() }
        // L'application qui a reçu un partage peut encore être en train de le lire.
        val expired = System.currentTimeMillis() - SHARED_LIFETIME_MS
        sharedDir.listFiles()?.filter { it.lastModified() < expired }?.forEach { it.deleteRecursively() }
    }

    private fun deletePartial(uri: Uri) {
        try {
            DocumentsContract.deleteDocument(resolver, uri)
        } catch (_: Exception) {
            // Certains fournisseurs ne permettent pas la suppression ; l'échec est déjà signalé.
        }
    }

    private fun displayName(uri: Uri): String? = try {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst() && !it.isNull(0)) it.getString(0) else null
        }
    } catch (_: Exception) {
        // Le nom est facultatif et un fournisseur externe peut lever n'importe quelle exception.
        null
    }

    private val authority get() = "${context.packageName}.files"

    private companion object {
        const val BUFFER_SIZE = 64 * 1024
        const val SHARED_LIFETIME_MS = 60 * 60_000L
    }
}
