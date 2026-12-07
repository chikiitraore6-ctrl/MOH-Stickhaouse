package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.backup.ParsedMohBackup
import com.example.data.StickerRepository
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.AppSettings
import com.example.model.StickerItem
import com.example.model.StickerPack
import com.example.whatsapp.WhatsAppExporter
import com.example.whatsapp.WhatsAppTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed class UiMessage {
    data class Res(val resId: Int, val arg: Any? = null) : UiMessage()
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
    val repository = StickerRepository(application.applicationContext)

    val packs: StateFlow<List<StickerPack>> = repository.allPacks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<AppSettings> = repository.settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _busyTextRes = MutableStateFlow<Int?>(null)
    val busyTextRes: StateFlow<Int?> = _busyTextRes.asStateFlow()

    private val _busyProgress = MutableStateFlow<Int?>(null)
    val busyProgress: StateFlow<Int?> = _busyProgress.asStateFlow()

    private val _addPackIntents = MutableSharedFlow<android.content.Intent>(extraBufferCapacity = 1)
    val addPackIntents: SharedFlow<android.content.Intent> = _addPackIntents.asSharedFlow()

    fun onWhatsAppLaunchFailed() {
        _toastMessage.value = UiMessage.Res(com.example.R.string.whatsapp_launch_failed)
    }

    private val _exportProblems = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val exportProblems: SharedFlow<String> = _exportProblems.asSharedFlow()

    private val _busyLines = MutableStateFlow<String?>(null)
    val busyLines: StateFlow<String?> = _busyLines.asStateFlow()

    private val _toastMessage = MutableStateFlow<UiMessage?>(null)
    val toastMessage: StateFlow<UiMessage?> = _toastMessage.asStateFlow()

    private val _pendingBackupImport = MutableStateFlow<ParsedMohBackup?>(null)
    val pendingBackupImport: StateFlow<ParsedMohBackup?> = _pendingBackupImport.asStateFlow()

    private val _whatsAppChooserPack = MutableStateFlow<StickerPack?>(null)
    val whatsAppChooserPack: StateFlow<StickerPack?> = _whatsAppChooserPack.asStateFlow()

    fun consumeMessage() {
        _toastMessage.value = null
    }

    fun showMessage(resId: Int) {
        _toastMessage.value = UiMessage.Res(resId)
    }

    fun createPack(name: String, authorPrefix: String, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val created = repository.createPack(name, authorPrefix)
            onCreated(created.id)
        }
    }

    fun renamePack(packId: String, newName: String, newAuthorPrefix: String) {
        viewModelScope.launch {
            repository.renamePack(packId, newName, newAuthorPrefix)
        }
    }

    fun duplicatePack(packId: String, copySuffix: String) {
        viewModelScope.launch {
            repository.duplicatePack(packId, copySuffix)
        }
    }

    fun deletePack(packId: String) {
        viewModelScope.launch {
            repository.deletePack(packId)
        }
    }

    class PendingVideoTrim(
        val packId: String,
        val slotIndex: Int,
        val uri: Uri,
        val durationMs: Long,
        val importingRes: Int,
        val errorRes: Int,
        val onImported: (StickerItem) -> Unit,
    )

    private val _pendingVideoTrim = MutableStateFlow<PendingVideoTrim?>(null)
    val pendingVideoTrim: StateFlow<PendingVideoTrim?> = _pendingVideoTrim.asStateFlow()

    fun importMediaIntoSlot(
        packId: String,
        slotIndex: Int,
        uri: Uri,
        importingRes: Int,
        errorRes: Int,
        onImported: (StickerItem) -> Unit,
    ) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val mime = ctx.contentResolver.getType(uri)?.lowercase().orEmpty()
            if (mime.startsWith("video/")) {
                val durationMs = withContext(Dispatchers.IO) { probeUriDurationMs(ctx, uri) }
                if (durationMs > 1500L) {
                    // ask which part of the video to convert before doing any work
                    _pendingVideoTrim.value = PendingVideoTrim(
                        packId, slotIndex, uri, durationMs, importingRes, errorRes, onImported,
                    )
                    return@launch
                }
            }
            runImport(packId, slotIndex, uri, importingRes, errorRes, onImported, 0f, null)
        }
    }

    fun confirmVideoTrim(startSec: Float, durationSec: Float) {
        val p = _pendingVideoTrim.value ?: return
        _pendingVideoTrim.value = null
        viewModelScope.launch {
            runImport(p.packId, p.slotIndex, p.uri, p.importingRes, p.errorRes, p.onImported, startSec, durationSec)
        }
    }

    fun cancelVideoTrim() {
        _pendingVideoTrim.value = null
    }

    private fun probeUriDurationMs(ctx: android.content.Context, uri: Uri): Long = runCatching {
        val r = android.media.MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, uri)
            r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally {
            runCatching { r.release() }
        }
    }.getOrDefault(0L)

    private suspend fun runImport(
        packId: String,
        slotIndex: Int,
        uri: Uri,
        importingRes: Int,
        errorRes: Int,
        onImported: (StickerItem) -> Unit,
        trimStartSec: Float,
        trimDurationSec: Float?,
    ) {
        _isBusy.value = true
        _busyTextRes.value = importingRes
        try {
            val item = repository.importStickerIntoSlot(packId, slotIndex, uri, trimStartSec, trimDurationSec) { pct ->
                _busyProgress.value = pct
            }
            onImported(item)
        } catch (_: Throwable) {
            _toastMessage.value = UiMessage.Res(errorRes)
        } finally {
            _isBusy.value = false
            _busyTextRes.value = null
            _busyProgress.value = null
        }
    }

    fun updateTrayIcon(packId: String, uri: Uri) {
        viewModelScope.launch {
            repository.updateTrayIcon(packId, uri)
        }
    }

    fun setStickerAsTrayIcon(packId: String, sticker: StickerItem) {
        viewModelScope.launch {
            repository.setStickerAsTrayIcon(packId, sticker)
        }
    }

    fun deleteSticker(packId: String, sticker: StickerItem) {
        viewModelScope.launch {
            repository.deleteSticker(packId, sticker)
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            repository.settingsRepo.setLanguage(language)
        }
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.settingsRepo.setAutoBackupEnabled(enabled)
            if (enabled) repository.triggerAutoBackupIfEnabled()
        }
    }

    fun exportBackupToUri(packsToExport: List<StickerPack>, uri: Uri, successRes: Int) {
        viewModelScope.launch {
            _isBusy.value = true
            val ok = repository.exportBackupToUri(packsToExport, uri)
            _isBusy.value = false
            if (ok) _toastMessage.value = UiMessage.Res(successRes)
        }
    }

    fun shareSinglePackMohFile(pack: StickerPack) {
        viewModelScope.launch {
            _isBusy.value = true
            val outFile = withContext(Dispatchers.IO) {
                val dir = File(getApplication<Application>().cacheDir, "exports").apply { mkdirs() }
                val safeName = pack.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifEmpty { "pack" }
                val f = File(dir, "$safeName.mohpack")
                f.outputStream().use { repository.backupManager.exportPacksToStream(listOf(pack), it) }
                f
            }
            _isBusy.value = false
            WhatsAppExporter.shareMohPackFile(getApplication(), outFile)
        }
    }

    fun shareAllPacksMohFile(packsToShare: List<StickerPack>) {
        if (packsToShare.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            val outFile = withContext(Dispatchers.IO) {
                val dir = File(getApplication<Application>().cacheDir, "exports").apply { mkdirs() }
                val f = File(dir, "MOH-StikHaouse-Library.mohpack")
                f.outputStream().use { repository.backupManager.exportPacksToStream(packsToShare, it) }
                f
            }
            _isBusy.value = false
            WhatsAppExporter.shareMohPackFile(getApplication(), outFile)
        }
    }

    fun shareAutoBackupFile() {
        viewModelScope.launch {
            val packsSnapshot = repository.getAllPacksOnce()
            if (packsSnapshot.isEmpty()) return@launch
            val file = withContext(Dispatchers.IO) {
                val f = repository.backupManager.getAutoBackupFile()
                f.outputStream().use { repository.backupManager.exportPacksToStream(packsSnapshot, it) }
                f
            }
            WhatsAppExporter.shareMohPackFile(getApplication(), file)
        }
    }

    fun inspectBackupUri(uri: Uri, errorRes: Int) {
        viewModelScope.launch {
            _isBusy.value = true
            val parsed = repository.parseBackupFromUri(uri)
            _isBusy.value = false
            if (parsed == null) {
                _toastMessage.value = UiMessage.Res(errorRes)
            } else {
                _pendingBackupImport.value = parsed
            }
        }
    }

    fun dismissPendingBackup() {
        _pendingBackupImport.value?.tempExtractDir?.deleteRecursively()
        _pendingBackupImport.value = null
    }

    fun confirmBackupImport(replaceExisting: Boolean, successRes: Int) {
        val parsed = _pendingBackupImport.value ?: return
        _pendingBackupImport.value = null
        viewModelScope.launch {
            _isBusy.value = true
            val count = repository.applyBackup(parsed, replaceExisting)
            _isBusy.value = false
            _toastMessage.value = UiMessage.Res(successRes, count)
        }
    }

    fun exportPackToWhatsApp(
        packId: String,
        preparingRes: Int,
        minStickersRes: Int,
        notInstalledRes: Int,
    ) {
        viewModelScope.launch {
            val currentPack = repository.getPackOnce(packId) ?: return@launch
            if (!currentPack.isReadyForWhatsApp) {
                _toastMessage.value = UiMessage.Res(minStickersRes)
                return@launch
            }
            val ctx = getApplication<Application>()
            val installed = WhatsAppExporter.getInstalledTargets(ctx)
            if (installed.isEmpty()) {
                _toastMessage.value = UiMessage.Res(notInstalledRes)
                return@launch
            }

            _isBusy.value = true
            _busyTextRes.value = preparingRes
            val labels = listOf(
                ctx.getString(com.example.R.string.export_phase_convert),
                ctx.getString(com.example.R.string.export_phase_compress),
                ctx.getString(com.example.R.string.export_phase_save),
            )
            val pcts = IntArray(3)
            fun renderLines() {
                _busyLines.value = labels.indices.joinToString("\n") { "${labels[it]} : ${pcts[it]}%" }
            }
            renderLines()
            val prep = try {
                repository.prepareForWhatsApp(packId) { phase, pct ->
                    for (p in 0 until phase) pcts[p] = 100
                    pcts[phase.coerceIn(0, 2)] = pct.coerceIn(0, 100)
                    renderLines()
                }
            } catch (_: Throwable) {
                null
            }
            val normalized = prep?.pack ?: currentPack
            _busyLines.value = null
            _isBusy.value = false
            _busyTextRes.value = null
            if (prep != null && prep.problems.isNotEmpty()) {
                _exportProblems.tryEmit(prep.problems.joinToString("\n"))
                return@launch
            }

            if (installed.size == 1) {
                _addPackIntents.tryEmit(WhatsAppExporter.buildAddPackIntent(normalized, installed.first()))
            } else {
                _whatsAppChooserPack.value = normalized
            }
        }
    }

    fun launchChosenWhatsApp(target: WhatsAppTarget) {
        val pack = _whatsAppChooserPack.value ?: return
        _whatsAppChooserPack.value = null
        _addPackIntents.tryEmit(WhatsAppExporter.buildAddPackIntent(pack, target))
    }

    fun dismissWhatsAppChooser() {
        _whatsAppChooserPack.value = null
    }
}
