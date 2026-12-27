package com.siyagh.dossizo.ui

import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.siyagh.dossizo.DossizoApp
import com.siyagh.dossizo.R
import com.siyagh.dossizo.ads.AdManager
import com.siyagh.dossizo.core.FileNames
import com.siyagh.dossizo.core.ProcessingException
import com.siyagh.dossizo.data.FileStore
import com.siyagh.dossizo.engine.image.ImageLoader
import com.siyagh.dossizo.engine.pdf.PdfCompressor
import com.siyagh.dossizo.engine.pdf.PdfInspector
import com.siyagh.dossizo.engine.pdf.PdfPhoto
import com.siyagh.dossizo.engine.pdf.PhotosToPdfEngine
import com.siyagh.dossizo.engine.photo.PhotoEngine
import com.siyagh.dossizo.engine.signature.CropArea
import com.siyagh.dossizo.engine.signature.SignatureEngine
import com.siyagh.dossizo.engine.signature.SignatureRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface Effect {
    data object OpenTool : Effect
    data object OpenReceived : Effect
    data object OpenResult : Effect
    data class Share(val uri: Uri, val mime: String) : Effect
}

class WorkViewModel(
    private val handle: SavedStateHandle,
    private val files: FileStore,
    private val ads: AdManager,
    private val texts: Context,
) : ViewModel() {
    val work: StateFlow<WorkState> = handle.getStateFlow(KEY, WorkState())

    private val _screen = MutableStateFlow(ScreenState())
    val screen: StateFlow<ScreenState> = _screen.asStateFlow()

    private val _effects = Channel<Effect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    private var job: Job? = null
    private var incoming: Pair<Uri, String?>? = null

    /** Un nettoyage au démarrage, sauf si Android restaure un travail dont les fichiers existent encore. */
    private val startup: Job = viewModelScope.launch {
        val state = work.value
        val paths = state.sources.map { it.path } + listOfNotNull(state.result?.path)
        val restorable = paths.isNotEmpty() && withContext(Dispatchers.IO) { paths.all { File(it).exists() } }
        if (!restorable) {
            handle[KEY] = WorkState()
            files.clearWork()
        }
    }

    // --- Import

    fun pick(tool: Tool, uris: List<Uri>) {
        if (uris.isEmpty()) return
        runBusy(importing = true) {
            files.clearWork()
            val sources = importAll(uris.take(if (tool == Tool.PHOTOS_TO_PDF) MAX_PHOTOS else 1), tool == Tool.PDF)
            open(tool, sources)
            if (tool == Tool.PHOTOS_TO_PDF && uris.size > MAX_PHOTOS) report(Problem.TooManyPhotos)
            _effects.send(Effect.OpenTool)
        }
    }

    fun addPhotos(uris: List<Uri>) {
        val room = MAX_PHOTOS - work.value.sources.size
        if (uris.isEmpty()) return
        runBusy(importing = true) {
            val added = importAll(uris.take(room), pdf = false)
            change { copy(sources = sources + added) }
            if (uris.size > room) report(Problem.TooManyPhotos)
        }
    }

    fun receive(uri: Uri, mime: String?) {
        incoming = uri to mime
        if (work.value.result?.delivered == false) {
            _screen.update { it.copy(confirmIncoming = true) }
        } else {
            acceptIncoming()
        }
    }

    fun acceptIncoming() {
        _screen.update { it.copy(confirmIncoming = false) }
        val (uri, mime) = incoming ?: return
        incoming = null
        runBusy(importing = true, replace = true) {
            files.clearWork()
            val pdf = mime == MIME_PDF
            val sources = importAll(listOf(uri), pdf)
            if (pdf) {
                open(Tool.PDF, sources)
                _effects.send(Effect.OpenTool)
            } else {
                handle[KEY] = WorkState(sources = sources)
                _effects.send(Effect.OpenReceived)
            }
        }
    }

    fun declineIncoming() {
        incoming = null
        _screen.update { it.copy(confirmIncoming = false) }
    }

    fun useReceivedFor(tool: Tool) {
        open(tool, work.value.sources)
        viewModelScope.launch { _effects.send(Effect.OpenTool) }
    }

    private fun open(tool: Tool, sources: List<SourceFile>) {
        val signature = SignatureOptions()
        handle[KEY] = WorkState(
            tool = tool,
            sources = sources,
            signature = if (tool == Tool.SIGNATURE) signature.withCrop(Crop(), sources.first()) else signature,
        )
    }

    private suspend fun importAll(uris: List<Uri>, pdf: Boolean): List<SourceFile> =
        uris.map { uri ->
            val imported = files.import(uri)
            withContext(Dispatchers.IO) {
                val file = imported.file
                if (pdf) {
                    SourceFile(file.path, imported.name, file.length(), pages = PdfInspector.inspect(file, files.tempDir))
                } else {
                    val info = ImageLoader.readInfo(file)
                    SourceFile(file.path, imported.name, file.length(), info.width, info.height)
                }
            }
        }

    // --- Réglages

    fun change(update: WorkState.() -> WorkState) {
        handle[KEY] = work.value.update()
    }

    fun changeSignature(update: SignatureOptions.(SourceFile) -> SignatureOptions) {
        val source = work.value.source ?: return
        change { copy(signature = signature.update(source)) }
    }

    fun movePhoto(index: Int, offset: Int) = change {
        val target = index + offset
        if (index !in sources.indices || target !in sources.indices) return@change this
        copy(sources = sources.toMutableList().apply { add(target, removeAt(index)) })
    }

    fun rotatePhoto(index: Int) = change {
        copy(sources = sources.mapIndexed { i, s -> if (i == index) s.copy(rotation = (s.rotation + 90) % 360) else s })
    }

    fun removePhoto(index: Int) {
        val removed = work.value.sources.getOrNull(index) ?: return
        change { copy(sources = sources - removed) }
        viewModelScope.launch(Dispatchers.IO) { File(removed.path).delete() }
    }

    // --- Traitement

    fun process(allowSigned: Boolean = false) {
        val state = work.value
        if (!state.isReady) return
        ads.preload()
        runBusy(importing = false) {
            val result = when (state.tool) {
                Tool.PHOTO -> reducePhoto(state)
                Tool.PDF -> compressPdf(state, allowSigned)
                Tool.PHOTOS_TO_PDF -> createPdf(state)
                Tool.SIGNATURE -> resizeSignature(state)
                null -> return@runBusy
            }
            change { copy(result = result) }
            _effects.send(Effect.OpenResult)
        }
    }

    fun useLimit(kb: Int) {
        dismissProblem()
        when (work.value.tool) {
            Tool.PHOTO -> change { copy(photoLimit = LimitChoice.of(kb)) }
            Tool.SIGNATURE -> change { copy(signature = signature.copy(limit = LimitChoice.of(kb))) }
            else -> return
        }
        process()
    }

    fun cancel() {
        job?.cancel()
    }

    private suspend fun reducePhoto(state: WorkState): WorkResult {
        val source = state.sources.first()
        val limit = checkNotNull(state.photoLimit.bytes)
        val output = files.newFile("jpg")
        val photo = producing(output) { PhotoEngine().reduce(File(source.path), output, limit) }
        return WorkResult(
            path = output.path,
            name = FileNames.photo(source.name, photo.bytes, text(R.string.name_photo)),
            mime = MIME_JPEG,
            bytes = photo.bytes,
            beforeBytes = source.bytes,
            width = photo.width,
            height = photo.height,
            beforeWidth = source.width,
            beforeHeight = source.height,
            limitBytes = limit,
            note = if (photo.alreadyCompliant) ResultNote.ALREADY_COMPLIANT else ResultNote.NONE,
            beforePath = source.path,
        )
    }

    private suspend fun compressPdf(state: WorkState, allowSigned: Boolean): WorkResult {
        val source = state.sources.first()
        val output = files.newFile("pdf")
        val pdf = producing(output) {
            PdfCompressor(files.tempDir)
                .compress(File(source.path), output, state.pdfLevel, allowSigned, ::onProgress)
        }
        return WorkResult(
            path = output.path,
            name = FileNames.compressedPdf(source.name, text(R.string.name_compressed), text(R.string.name_document)),
            mime = MIME_PDF,
            bytes = pdf.bytes,
            beforeBytes = source.bytes,
            pages = pdf.pages,
            note = if (pdf.alreadyOptimized) ResultNote.ALREADY_OPTIMIZED else ResultNote.NONE,
            beforePath = source.path,
        )
    }

    private suspend fun createPdf(state: WorkState): WorkResult {
        val output = files.newFile("pdf")
        val photos = state.sources.map { PdfPhoto(File(it.path), it.rotation) }
        producing(output) {
            PhotosToPdfEngine(files.tempDir).create(photos, output, state.a4, state.pdfLevel, ::onProgress)
        }
        return WorkResult(
            path = output.path,
            name = "${text(R.string.name_photos)}.pdf",
            mime = MIME_PDF,
            bytes = output.length(),
            beforeBytes = state.sources.sumOf { it.bytes },
            pages = photos.size,
        )
    }

    private suspend fun resizeSignature(state: WorkState): WorkResult {
        val source = state.sources.first()
        val options = state.signature
        val width = checkNotNull(options.width)
        val height = checkNotNull(options.height)
        val output = files.newFile(if (options.png) "png" else "jpg")
        val comparison = files.newFile("jpg")
        val request = SignatureRequest(
            crop = options.crop.run { CropArea(left, top, right, bottom) },
            width = width,
            height = height,
            cleanBackground = options.clean,
            png = options.png,
            limitBytes = options.limit.bytes,
        )
        val bytes = producing(output) { SignatureEngine().process(File(source.path), output, comparison, request) }
        return WorkResult(
            path = output.path,
            name = FileNames.signature(width, height, options.png),
            mime = if (options.png) MIME_PNG else MIME_JPEG,
            bytes = bytes,
            beforeBytes = source.bytes,
            width = width,
            height = height,
            beforeWidth = source.width,
            beforeHeight = source.height,
            limitBytes = options.limit.bytes,
            beforePath = comparison.path,
        )
    }

    /** Efface le fichier incomplet si le traitement échoue ou est annulé. */
    private inline fun <T> producing(output: File, block: () -> T): T {
        var done = false
        try {
            return block().also { done = true }
        } finally {
            if (!done) output.delete()
        }
    }

    private fun onProgress(value: Float) = _screen.update { it.copy(busy = it.busy?.copy(progress = value)) }

    // --- Résultat

    fun save(destination: Uri) {
        val result = work.value.result ?: return
        viewModelScope.launch {
            if (files.save(File(result.path), destination)) {
                _screen.update { it.copy(justSaved = true) }
                markDelivered()
            } else {
                report(Problem.SaveFailed)
            }
        }
    }

    fun share() {
        val result = work.value.result ?: return
        viewModelScope.launch {
            try {
                _effects.send(Effect.Share(files.share(File(result.path), result.name), result.mime))
            } catch (e: ProcessingException) {
                report(Problem.Processing(e))
            }
        }
    }

    fun onShared() {
        viewModelScope.launch { markDelivered() }
    }

    private suspend fun markDelivered() {
        val result = work.value.result ?: return
        if (result.delivered) return
        change { copy(result = result.copy(delivered = true)) }
        ads.onOperationCompleted()
    }

    fun savedMessageShown() = _screen.update { it.copy(justSaved = false) }

    /** Retour au réglage : le fichier produit n'est plus utile. */
    fun discardResult() {
        val path = work.value.result?.path ?: return
        change { copy(result = null) }
        viewModelScope.launch(Dispatchers.IO) { File(path).delete() }
    }

    /** Retour à l'accueil : plus rien n'est affiché, les copies de travail sont effacées. */
    fun onHome() {
        if (job?.isActive == true || work.value.sources.isEmpty()) return
        handle[KEY] = WorkState()
        runBusy(importing = true) { files.clearWork() }
    }

    fun dismissProblem() = _screen.update { it.copy(problem = null) }

    private fun report(problem: Problem) = _screen.update { it.copy(problem = problem) }

    /** Un seul travail à la fois. [replace] annule le travail en cours et attend sa fin. */
    private fun runBusy(importing: Boolean, replace: Boolean = false, block: suspend () -> Unit) {
        val previous = job
        if (previous?.isActive == true && !replace) return
        val busy = Busy(importing)
        job = viewModelScope.launch {
            previous?.cancelAndJoin()
            startup.join()
            _screen.update { it.copy(busy = busy, problem = null, justSaved = false) }
            val reveal = launch {
                delay(REVEAL_DELAY_MS)
                _screen.update { it.copy(busy = it.busy?.copy(visible = true)) }
            }
            try {
                block()
            } catch (e: ProcessingException) {
                report(Problem.Processing(e))
            } catch (e: CancellationException) {
                throw e
            } catch (e: RuntimeException) {
                // Décodeurs et pilotes graphiques peuvent échouer de façon imprévue sur un fichier abîmé.
                report(Problem.Processing(ProcessingException.UnreadableImage(e)))
            } finally {
                reveal.cancel()
                _screen.update { it.copy(busy = null) }
            }
        }
    }

    /** Le contexte de l'application ignore la langue choisie dans l'application avant Android 13. */
    private fun text(id: Int): String {
        val locale = AppCompatDelegate.getApplicationLocales()[0] ?: return texts.getString(id)
        val configuration = Configuration(texts.resources.configuration).apply { setLocale(locale) }
        return texts.createConfigurationContext(configuration).getString(id)
    }

    companion object {
        private const val KEY = "work"
        private const val REVEAL_DELAY_MS = 300L

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as DossizoApp
                WorkViewModel(createSavedStateHandle(), app.files, app.ads, app)
            }
        }
    }
}
