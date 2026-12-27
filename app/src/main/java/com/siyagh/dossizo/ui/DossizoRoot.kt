package com.siyagh.dossizo.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.siyagh.dossizo.BuildConfig
import com.siyagh.dossizo.DossizoApp
import com.siyagh.dossizo.R
import com.siyagh.dossizo.billing.Entitlements
import com.siyagh.dossizo.data.ThemeChoice
import com.siyagh.dossizo.ui.screens.HomeScreen
import com.siyagh.dossizo.ui.screens.LeaveDialog
import com.siyagh.dossizo.ui.screens.LicensesScreen
import com.siyagh.dossizo.ui.screens.OfferScreen
import com.siyagh.dossizo.ui.screens.PrivacyScreen
import com.siyagh.dossizo.ui.screens.ProblemDialog
import com.siyagh.dossizo.ui.screens.ProcessingScreen
import com.siyagh.dossizo.ui.screens.ReceivedScreen
import com.siyagh.dossizo.ui.screens.ResultScreen
import com.siyagh.dossizo.ui.screens.SettingsScreen
import com.siyagh.dossizo.ui.screens.ToolActions
import com.siyagh.dossizo.ui.screens.ToolScreen
import kotlinx.coroutines.launch

private object Routes {
    const val HOME = "home"
    const val RECEIVED = "received"
    const val TOOL = "tool"
    const val RESULT = "result"
    const val SETTINGS = "settings"
    const val OFFER = "offer"
    const val PRIVACY = "privacy"
    const val LICENSES = "licenses"
}

@Composable
fun DossizoRoot(activity: AppCompatActivity, app: DossizoApp, vm: WorkViewModel, theme: ThemeChoice) {
    val nav = rememberNavController()
    val scope = rememberCoroutineScope()
    val work by vm.work.collectAsStateWithLifecycle()
    val screen by vm.screen.collectAsStateWithLifecycle()
    val entitlements by app.billing.entitlements.collectAsStateWithLifecycle()
    val busy = screen.busy != null

    val pick = rememberFilePicker(vm)
    val addPhotos = rememberLauncherForActivityResult(PickMultipleVisualMedia(MAX_PHOTOS)) { vm.addPhotos(it) }
    val savePhoto = rememberLauncherForActivityResult(CreateDocument(MIME_JPEG)) { uri -> uri?.let(vm::save) }
    val savePng = rememberLauncherForActivityResult(CreateDocument(MIME_PNG)) { uri -> uri?.let(vm::save) }
    val savePdf = rememberLauncherForActivityResult(CreateDocument(MIME_PDF)) { uri -> uri?.let(vm::save) }

    LaunchedEffect(nav) {
        vm.effects.collect { effect ->
            when (effect) {
                Effect.OpenTool -> nav.openFromHome(Routes.TOOL)
                Effect.OpenReceived -> nav.openFromHome(Routes.RECEIVED)
                Effect.OpenResult -> nav.navigate(Routes.RESULT) { launchSingleTop = true }
                is Effect.Share -> activity.attempt {
                    startActivity(shareIntent(effect))
                    vm.onShared()
                }
            }
        }
    }
    // L'entrée courante ne change qu'à la fin du geste retour, pas pendant son aperçu.
    // Seul un retour compte : au lancement, un fichier partagé peut déjà être importé.
    LaunchedEffect(nav) {
        var previous: String? = null
        nav.currentBackStackEntryFlow.collect { entry ->
            val route = entry.destination.route
            if (route == Routes.HOME && previous != null && previous != Routes.HOME) vm.onHome()
            previous = route
        }
    }

    Box(Modifier.fillMaxSize()) {
        NavHost(nav, startDestination = Routes.HOME) {
            composable(Routes.HOME) {
                HomeScreen(onTool = { if (!busy) activity.attempt { pick(it) } }, onSettings = { nav.openOnce(Routes.SETTINGS) })
            }
            composable(Routes.RECEIVED) {
                ReceivedScreen(onTool = vm::useReceivedFor, onBack = { nav.home() })
            }
            composable(Routes.TOOL) {
                // Pendant l'animation de sortie, le travail est déjà effacé : on garde le dernier état affiché.
                val shown = rememberLast(work.takeIf { it.tool != null })
                if (shown == null) return@composable
                val actions = ToolActions(
                    change = vm::change,
                    changeSignature = vm::changeSignature,
                    movePhoto = vm::movePhoto,
                    rotatePhoto = vm::rotatePhoto,
                    removePhoto = vm::removePhoto,
                    addPhotos = { activity.attempt { addPhotos.launch(imagesOnly) } },
                    process = { vm.process() },
                    back = { nav.home() },
                )
                ToolScreen(shown, busy, actions)
            }
            composable(Routes.RESULT) {
                val result = rememberLast(work.result) ?: return@composable
                ResultScreen(
                    result = result,
                    justSaved = screen.justSaved,
                    onSavedShown = vm::savedMessageShown,
                    onSave = {
                        activity.attempt {
                            when (result.mime) {
                                MIME_PDF -> savePdf
                                MIME_PNG -> savePng
                                else -> savePhoto
                            }.launch(result.name)
                        }
                    },
                    onShare = vm::share,
                    onChangeSettings = {
                        nav.popBackStack(Routes.TOOL, inclusive = false)
                        vm.discardResult()
                    },
                    onLeave = {
                        nav.home()
                        if (result.delivered) scope.launch { app.ads.showIfAllowed(activity) }
                    },
                )
            }
            composable(Routes.SETTINGS) {
                val adChoices by app.ads.privacyOptionsRequired.collectAsStateWithLifecycle()
                SettingsScreen(
                    theme = theme,
                    adsRemoved = entitlements?.adsRemoved == true,
                    showAdChoices = adChoices,
                    onTheme = { scope.launch { app.preferences.setTheme(it) } },
                    onOffer = { nav.openOnce(Routes.OFFER) },
                    onAdChoices = { app.ads.showPrivacyOptions(activity) },
                    onPrivacy = { nav.openOnce(Routes.PRIVACY) },
                    onLicenses = { nav.openOnce(Routes.LICENSES) },
                    onBack = { nav.popBackStack(Routes.SETTINGS, inclusive = true) },
                )
            }
            composable(Routes.OFFER) {
                val offer by app.billing.offer.collectAsStateWithLifecycle()
                OfferScreen(
                    offer = offer,
                    entitlements = entitlements ?: Entitlements(),
                    onLoad = { app.scope.launch { app.billing.loadOffer() } },
                    onBuy = { app.billing.buy(activity) },
                    onRestore = { app.scope.launch { app.billing.restore() } },
                    onBack = { nav.popBackStack(Routes.OFFER, inclusive = true) },
                )
            }
            composable(Routes.PRIVACY) {
                PrivacyScreen(
                    onOpenPolicy = { activity.attempt { startActivity(Intent(Intent.ACTION_VIEW, BuildConfig.PRIVACY_URL.toUri())) } },
                    onBack = { nav.popBackStack(Routes.PRIVACY, inclusive = true) },
                )
            }
            composable(Routes.LICENSES) {
                LicensesScreen(onBack = { nav.popBackStack(Routes.LICENSES, inclusive = true) })
            }
        }
        screen.busy?.takeIf { it.visible }?.let { ProcessingScreen(it, vm::cancel) }
    }

    screen.problem?.let { problem ->
        ProblemDialog(
            problem = problem,
            onDismiss = vm::dismissProblem,
            onUseLimit = vm::useLimit,
            onCompressSigned = {
                vm.dismissProblem()
                vm.process(allowSigned = true)
            },
        )
    }
    if (screen.confirmIncoming) LeaveDialog(onLeave = vm::acceptIncoming, onStay = vm::declineIncoming)
}

private val imagesOnly = PickVisualMediaRequest(PickVisualMedia.ImageOnly)

/** Ouvre le sélecteur adapté à l'outil. L'outil choisi survit à la fermeture du processus pendant la sélection. */
@Composable
private fun rememberFilePicker(vm: WorkViewModel): (Tool) -> Unit {
    var pending by rememberSaveable { mutableStateOf(Tool.PHOTO) }
    val image = rememberLauncherForActivityResult(PickVisualMedia()) { uri -> uri?.let { vm.pick(pending, listOf(it)) } }
    val images = rememberLauncherForActivityResult(PickMultipleVisualMedia(MAX_PHOTOS)) { vm.pick(Tool.PHOTOS_TO_PDF, it) }
    val pdf = rememberLauncherForActivityResult(OpenDocument()) { uri -> uri?.let { vm.pick(Tool.PDF, listOf(it)) } }
    return { tool ->
        pending = tool
        when (tool) {
            Tool.PHOTO, Tool.SIGNATURE -> image.launch(imagesOnly)
            Tool.PHOTOS_TO_PDF -> images.launch(imagesOnly)
            Tool.PDF -> pdf.launch(arrayOf(MIME_PDF))
        }
    }
}

@Composable
private fun <T : Any> rememberLast(value: T?): T? {
    val holder = remember { arrayOfNulls<Any>(1) }
    if (value != null) holder[0] = value
    @Suppress("UNCHECKED_CAST")
    return holder[0] as T?
}

private fun NavController.openFromHome(route: String) = navigate(route) {
    popUpTo(Routes.HOME)
    launchSingleTop = true
}

private fun NavController.openOnce(route: String) = navigate(route) { launchSingleTop = true }

private fun NavController.home() {
    popBackStack(Routes.HOME, inclusive = false)
}

private fun shareIntent(effect: Effect.Share): Intent {
    val send = Intent(Intent.ACTION_SEND)
        .setType(effect.mime)
        .putExtra(Intent.EXTRA_STREAM, effect.uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, effect.uri)
    return Intent.createChooser(send, null)
}

private inline fun AppCompatActivity.attempt(action: AppCompatActivity.() -> Unit) {
    try {
        action()
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, R.string.no_app_found, Toast.LENGTH_LONG).show()
    }
}
