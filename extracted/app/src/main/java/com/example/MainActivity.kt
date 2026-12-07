package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.components.BackupRestoreDialog
import com.example.ui.components.BusyOverlay
import com.example.ui.components.MohSplashOverlay
import com.example.ui.components.RestoreModeDialog
import com.example.ui.components.SettingsDialog
import com.example.ui.screens.ChatPreviewScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PackEditorScreen
import com.example.ui.screens.StickerStudioScreen
import com.example.ui.theme.MohBorderGray
import com.example.ui.theme.MohCardSurface
import com.example.ui.theme.MohCrimson
import com.example.ui.theme.MohSoftGray
import com.example.ui.theme.MohStikHaouseTheme
import com.example.ui.theme.MohWhite
import com.example.ui.util.LocaleHelper
import com.example.ui.viewmodel.AppViewModel
import com.example.ui.viewmodel.UiMessage
import com.example.whatsapp.WhatsAppExporter
import com.example.whatsapp.WhatsAppTarget

object Routes {
    const val HOME = "home"
    const val PACK_EDITOR = "pack_editor/{packId}"
    const val STICKER_STUDIO = "sticker_studio/{packId}/{stickerId}"
    const val CHAT_PREVIEW = "chat_preview/{packId}/{stickerId}"

    fun packEditor(packId: String) = "pack_editor/$packId"
    fun stickerStudio(packId: String, stickerId: String) = "sticker_studio/$packId/$stickerId"
    fun chatPreview(packId: String, stickerId: String) = "chat_preview/$packId/$stickerId"
}

class MainActivity : ComponentActivity() {
    private var incomingMohPackUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        incomingMohPackUri = extractViewUri(intent)

        setContent {
            val appViewModel: AppViewModel = viewModel()
            val settings by appViewModel.settings.collectAsStateWithLifecycle()
            val localizedContext = remember(this@MainActivity, settings.language) {
                LocaleHelper.localizedContext(this@MainActivity, settings.language)
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedContext.resources.configuration,
                LocalActivityResultRegistryOwner provides this@MainActivity,
                LocalOnBackPressedDispatcherOwner provides this@MainActivity,
            ) {
                MohStikHaouseTheme {
                    MohStikHaouseApp(
                        appViewModel = appViewModel,
                        incomingBackupUri = incomingMohPackUri,
                        onConsumedIncomingUri = { incomingMohPackUri = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        incomingMohPackUri = extractViewUri(intent)
    }

    private fun extractViewUri(intent: Intent?): Uri? {
        return if (intent?.action == Intent.ACTION_VIEW) intent.data else null
    }
}

@Composable
private fun MohStikHaouseApp(
    appViewModel: AppViewModel,
    incomingBackupUri: Uri?,
    onConsumedIncomingUri: () -> Unit,
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val packs by appViewModel.packs.collectAsStateWithLifecycle()
    val settings by appViewModel.settings.collectAsStateWithLifecycle()
    val isBusy by appViewModel.isBusy.collectAsStateWithLifecycle()
    val busyProgress by appViewModel.busyProgress.collectAsStateWithLifecycle()
    val busyTextRes by appViewModel.busyTextRes.collectAsStateWithLifecycle()
    val busyLines by appViewModel.busyLines.collectAsStateWithLifecycle()
    val toastMessage by appViewModel.toastMessage.collectAsStateWithLifecycle()
    val pendingBackup by appViewModel.pendingBackupImport.collectAsStateWithLifecycle()
    val whatsAppChooserPack by appViewModel.whatsAppChooserPack.collectAsStateWithLifecycle()

    var whatsAppError by remember { mutableStateOf<String?>(null) }
    var exportProblem by remember { mutableStateOf<String?>(null) }
    val pendingVideoTrim by appViewModel.pendingVideoTrim.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        appViewModel.exportProblems.collect { exportProblem = it }
    }
    exportProblem?.let { message ->
        AlertDialog(
            onDismissRequest = { exportProblem = null },
            title = { Text(stringResource(R.string.export_problem_title)) },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { exportProblem = null }) { Text("OK") }
            },
        )
    }
    pendingVideoTrim?.let { pending ->
        com.example.ui.components.VideoTrimDialog(
            uri = pending.uri,
            durationMs = pending.durationMs,
            onConfirm = { start, duration -> appViewModel.confirmVideoTrim(start, duration) },
            onDismiss = { appViewModel.cancelVideoTrim() },
        )
    }
    val addPackLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_CANCELED) {
            result.data?.getStringExtra("validation_error")?.let { whatsAppError = it }
        }
    }
    LaunchedEffect(Unit) {
        appViewModel.addPackIntents.collect { intent ->
            try {
                addPackLauncher.launch(intent)
            } catch (_: Throwable) {
                appViewModel.onWhatsAppLaunchFailed()
            }
        }
    }
    whatsAppError?.let { message ->
        AlertDialog(
            onDismissRequest = { whatsAppError = null },
            title = { Text(stringResource(R.string.whatsapp_rejected_title)) },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { whatsAppError = null }) { Text("OK") }
            },
        )
    }

    var showSplash by remember { mutableStateOf(true) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var packsPendingExportBackup by remember { mutableStateOf<List<com.example.model.StickerPack>>(emptyList()) }

    val snackbarHostState = remember { SnackbarHostState() }

    val createBackupDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null && packsPendingExportBackup.isNotEmpty()) {
            appViewModel.exportBackupToUri(
                packsPendingExportBackup,
                uri,
                R.string.backup_success,
            )
        }
        packsPendingExportBackup = emptyList()
    }

    val openBackupDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            appViewModel.inspectBackupUri(uri, R.string.restore_error)
        }
    }

    LaunchedEffect(incomingBackupUri) {
        if (incomingBackupUri != null) {
            appViewModel.inspectBackupUri(incomingBackupUri, R.string.restore_error)
            onConsumedIncomingUri()
        }
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        val text = when (msg) {
            is UiMessage.Res -> {
                if (msg.arg != null) context.getString(msg.resId, msg.arg)
                else context.getString(msg.resId)
            }
        }
        snackbarHostState.showSnackbar(text)
        appViewModel.consumeMessage()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    packs = packs,
                    onCreatePack = { name, authorPrefix ->
                        appViewModel.createPack(name, authorPrefix) { packId ->
                            navController.navigate(Routes.packEditor(packId))
                        }
                    },
                    onOpenPack = { packId ->
                        navController.navigate(Routes.packEditor(packId))
                    },
                    onRenamePack = { packId, name, authorPrefix ->
                        appViewModel.renamePack(packId, name, authorPrefix)
                    },
                    onDuplicatePack = { packId ->
                        appViewModel.duplicatePack(packId, context.getString(R.string.copy_suffix))
                    },
                    onDeletePack = { packId ->
                        appViewModel.deletePack(packId)
                    },
                    onAddToWhatsApp = { pack ->
                        appViewModel.exportPackToWhatsApp(
                            packId = pack.id,
                            preparingRes = R.string.export_preparing,
                            minStickersRes = R.string.export_min_stickers,
                            notInstalledRes = R.string.whatsapp_not_installed,
                        )
                    },
                    onSharePack = { pack ->
                        WhatsAppExporter.sharePackStickers(context, pack)
                    },
                    onBackupSinglePack = { pack ->
                        packsPendingExportBackup = listOf(pack)
                        val safe = pack.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifEmpty { "pack" }
                        createBackupDocLauncher.launch("$safe.mohpack")
                    },
                    onOpenBackupRestore = { showBackupDialog = true },
                    onOpenSettings = { showSettingsDialog = true },
                )
            }

            composable(
                route = Routes.PACK_EDITOR,
                arguments = listOf(navArgument("packId") { type = NavType.StringType }),
            ) { entry ->
                val packId = entry.arguments?.getString("packId").orEmpty()
                val pack = packs.firstOrNull { it.id == packId }
                if (pack != null) {
                    PackEditorScreen(
                        pack = pack,
                        onBack = { navController.popBackStack() },
                        onRenamePack = { name, author ->
                            appViewModel.renamePack(packId, name, author)
                        },
                        onImportUriIntoSlot = { slotIndex, uri ->
                            appViewModel.importMediaIntoSlot(
                                packId = packId,
                                slotIndex = slotIndex,
                                uri = uri,
                                importingRes = R.string.importing_media,
                                errorRes = R.string.import_error,
                                onImported = { imported ->
                                    navController.navigate(Routes.stickerStudio(packId, imported.id))
                                },
                            )
                        },
                        onOpenStickerStudio = { stickerId ->
                            navController.navigate(Routes.stickerStudio(packId, stickerId))
                        },
                        onOpenChatPreview = { stickerId ->
                            navController.navigate(Routes.chatPreview(packId, stickerId))
                        },
                        onDeleteSticker = { sticker ->
                            appViewModel.deleteSticker(packId, sticker)
                        },
                        onSetAsTrayIcon = { sticker ->
                            appViewModel.setStickerAsTrayIcon(packId, sticker)
                        },
                        onUpdateTrayIconUri = { uri ->
                            appViewModel.updateTrayIcon(packId, uri)
                        },
                        onAddToWhatsApp = {
                            appViewModel.exportPackToWhatsApp(
                                packId = packId,
                                preparingRes = R.string.export_preparing,
                                minStickersRes = R.string.export_min_stickers,
                                notInstalledRes = R.string.whatsapp_not_installed,
                            )
                        },
                        onSharePack = {
                            WhatsAppExporter.sharePackStickers(context, pack)
                        },
                        onBackupPack = {
                            packsPendingExportBackup = listOf(pack)
                            val safe = pack.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifEmpty { "pack" }
                            createBackupDocLauncher.launch("$safe.mohpack")
                        },
                        onShowError = { errRes ->
                            appViewModel.showMessage(errRes)
                        },
                    )
                }
            }

            composable(
                route = Routes.STICKER_STUDIO,
                arguments = listOf(
                    navArgument("packId") { type = NavType.StringType },
                    navArgument("stickerId") { type = NavType.StringType },
                ),
            ) { entry ->
                val packId = entry.arguments?.getString("packId").orEmpty()
                val stickerId = entry.arguments?.getString("stickerId").orEmpty()
                StickerStudioScreen(
                    packId = packId,
                    stickerId = stickerId,
                    onBack = {
                        if (navController.currentBackStackEntry?.destination?.route == Routes.STICKER_STUDIO) {
                            navController.popBackStack()
                        }
                    },
                    onSavedToPack = {
                        if (navController.currentBackStackEntry?.destination?.route == Routes.STICKER_STUDIO) {
                            navController.popBackStack()
                        }
                    },
                    onOpenChatPreview = { saved ->
                        navController.navigate(Routes.chatPreview(packId, saved.id))
                    },
                )
            }

            composable(
                route = Routes.CHAT_PREVIEW,
                arguments = listOf(
                    navArgument("packId") { type = NavType.StringType },
                    navArgument("stickerId") { type = NavType.StringType },
                ),
            ) { entry ->
                val packId = entry.arguments?.getString("packId").orEmpty()
                val stickerId = entry.arguments?.getString("stickerId").orEmpty()
                val pack = packs.firstOrNull { it.id == packId }
                val sticker = pack?.stickers?.firstOrNull { it.id == stickerId }
                if (pack != null && sticker != null) {
                    ChatPreviewScreen(
                        pack = pack,
                        sticker = sticker,
                        onModify = {
                            if (navController.previousBackStackEntry?.destination?.route == Routes.STICKER_STUDIO) {
                                navController.popBackStack()
                            } else {
                                navController.navigate(Routes.stickerStudio(packId, stickerId))
                            }
                        },
                        onValidate = {
                            navController.popBackStack(Routes.packEditor(packId), inclusive = false)
                        },
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 84.dp, start = 16.dp, end = 16.dp),
        )

        if (isBusy) {
            BusyOverlay(
                text = busyLines ?: (
                    stringResource(busyTextRes ?: R.string.export_preparing) +
                        (busyProgress?.let { " $it%" } ?: "")
                    ),
            )
        }

        if (showBackupDialog) {
            BackupRestoreDialog(
                onDismiss = { showBackupDialog = false },
                onBackupAll = {
                    if (packs.isNotEmpty()) {
                        packsPendingExportBackup = packs
                        createBackupDocLauncher.launch("MOH-StikHaouse-Library.mohpack")
                    } else {
                        appViewModel.showMessage(R.string.no_packs_title)
                    }
                },
                onRestoreFile = {
                    openBackupDocLauncher.launch(arrayOf("*/*"))
                },
                onShareAutoBackup = {
                    if (packs.isNotEmpty()) {
                        appViewModel.shareAllPacksMohFile(packs)
                    } else {
                        appViewModel.showMessage(R.string.no_packs_title)
                    }
                },
            )
        }

        pendingBackup?.let { parsed ->
            RestoreModeDialog(
                parsed = parsed,
                onDismiss = { appViewModel.dismissPendingBackup() },
                onConfirm = { replace ->
                    appViewModel.confirmBackupImport(replace, R.string.restore_success)
                },
            )
        }

        if (showSettingsDialog) {
            SettingsDialog(
                settings = settings,
                onSelectLanguage = { appViewModel.setLanguage(it) },
                onToggleAutoBackup = { appViewModel.setAutoBackupEnabled(it) },
                onShareAutoBackup = {
                    showSettingsDialog = false
                    appViewModel.shareAutoBackupFile()
                },
                onDismiss = { showSettingsDialog = false },
            )
        }

        whatsAppChooserPack?.let { _ ->
            AlertDialog(
                onDismissRequest = { appViewModel.dismissWhatsAppChooser() },
                containerColor = MohCardSurface,
                titleContentColor = MohWhite,
                title = { Text(stringResource(R.string.choose_whatsapp_app)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { appViewModel.launchChosenWhatsApp(WhatsAppTarget.MESSENGER) },
                            colors = ButtonDefaults.buttonColors(containerColor = MohCrimson),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.whatsapp_messenger), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { appViewModel.launchChosenWhatsApp(WhatsAppTarget.BUSINESS) },
                            border = BorderStroke(1.dp, MohBorderGray),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.whatsapp_business), color = MohWhite, maxLines = 1)
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { appViewModel.dismissWhatsAppChooser() }) {
                        Text(stringResource(R.string.cancel), color = MohSoftGray)
                    }
                },
            )
        }

        MohSplashOverlay(
            visible = showSplash,
            onFinished = { showSplash = false },
        )
    }
}
