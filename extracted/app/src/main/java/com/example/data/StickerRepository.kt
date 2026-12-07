package com.example.data

import android.content.Context
import android.net.Uri
import com.example.backup.MohPackBackupManager
import com.example.backup.ParsedMohBackup
import com.example.data.local.AppDatabase
import com.example.data.local.PackEntity
import com.example.data.local.StickerEntity
import com.example.data.local.StickerMappers.toDomain
import com.example.data.local.StickerMappers.toEntity
import com.example.data.preferences.SettingsRepository
import com.example.media.AnimatedWebpMuxer
import com.example.media.StickerMediaProcessor
import com.example.whatsapp.StickerFileValidator
import com.example.model.AuthorFormatter
import com.example.model.MediaKind
import com.example.model.StickerDraft
import com.example.model.StickerItem
import com.example.model.StickerPack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class StickerRepository(
    private val context: Context,
) {
    private val db = AppDatabase.getInstance(context)
    private val dao = db.stickerDao()
    val mediaProcessor = StickerMediaProcessor(context)
    val backupManager = MohPackBackupManager(context)
    val settingsRepo = SettingsRepository(context)

    val allPacks: Flow<List<StickerPack>> = dao.observeAllPacks().map { list ->
        list.map { it.toDomain() }
    }

    fun observePack(packId: String): Flow<StickerPack?> =
        dao.observePack(packId).map { it?.toDomain() }

    suspend fun getPackOnce(packId: String): StickerPack? = withContext(Dispatchers.IO) {
        dao.getPackOnce(packId)?.toDomain()
    }

    suspend fun getAllPacksOnce(): List<StickerPack> = withContext(Dispatchers.IO) {
        dao.getAllPacksOnce().map { it.toDomain() }
    }

    suspend fun createPack(name: String, authorPrefix: String): StickerPack = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val trayName = mediaProcessor.createDefaultTrayIcon(id)
        val formattedAuthor = AuthorFormatter.formatAuthor(authorPrefix)
        val entity = PackEntity(
            id = id,
            name = name.trim(),
            author = formattedAuthor,
            trayIconName = trayName,
            createdAt = now,
            updatedAt = now,
        )
        dao.upsertPack(entity)
        scheduleAutoBackupIfEnabled()
        dao.getPackOnce(id)!!.toDomain()
    }

    suspend fun renamePack(packId: String, newName: String, newAuthorPrefix: String) =
        withContext(Dispatchers.IO) {
            val current = dao.getPackOnce(packId)?.pack ?: return@withContext
            dao.upsertPack(
                current.copy(
                    name = newName.trim().ifEmpty { current.name },
                    author = AuthorFormatter.formatAuthor(newAuthorPrefix),
                    updatedAt = System.currentTimeMillis(),
                )
            )
            scheduleAutoBackupIfEnabled()
        }

    suspend fun duplicatePack(packId: String, copySuffix: String): StickerPack? =
        withContext(Dispatchers.IO) {
            val source = dao.getPackOnce(packId)?.toDomain() ?: return@withContext null
            val newPackId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val srcDir = mediaProcessor.getPackDir(source.id)
            val dstDir = mediaProcessor.getPackDir(newPackId)
            srcDir.listFiles()?.forEach { file ->
                if (file.isFile) {
                    file.copyTo(File(dstDir, file.name), overwrite = true)
                }
            }
            dao.upsertPack(
                PackEntity(
                    id = newPackId,
                    name = "${source.name} $copySuffix",
                    author = source.author,
                    trayIconName = source.trayIconName,
                    createdAt = now,
                    updatedAt = now,
                )
            )
            val clonedStickers = source.stickers.map { st ->
                val newStickerId = UUID.randomUUID().toString()
                val newSrcName = "src_$newStickerId.${st.sourceFileName.substringAfterLast('.', "png")}"
                val newWebpName = "stk_$newStickerId.webp"
                File(dstDir, st.sourceFileName).takeIf { it.exists() }
                    ?.renameTo(File(dstDir, newSrcName))
                File(dstDir, st.renderedWebpName).takeIf { it.exists() }
                    ?.renameTo(File(dstDir, newWebpName))
                st.copy(
                    id = newStickerId,
                    packId = newPackId,
                    sourceFileName = newSrcName,
                    renderedWebpName = newWebpName,
                ).toEntity()
            }
            dao.upsertStickers(clonedStickers)
            scheduleAutoBackupIfEnabled()
            dao.getPackOnce(newPackId)?.toDomain()
        }

    suspend fun deletePack(packId: String) = withContext(Dispatchers.IO) {
        dao.deleteStickersForPack(packId)
        dao.deletePackById(packId)
        mediaProcessor.getPackDir(packId).deleteRecursively()
        scheduleAutoBackupIfEnabled()
    }

    suspend fun updateTrayIcon(packId: String, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val trayName = mediaProcessor.updateTrayIconFromUri(packId, uri) ?: return@withContext false
        val current = dao.getPackOnce(packId)?.pack ?: return@withContext false
        dao.upsertPack(current.copy(trayIconName = trayName, updatedAt = System.currentTimeMillis()))
        scheduleAutoBackupIfEnabled()
        true
    }

    suspend fun setStickerAsTrayIcon(packId: String, sticker: StickerItem): Boolean =
        withContext(Dispatchers.IO) {
            val frames = mediaProcessor.loadPreviewFrames(
                packId = packId,
                sourceFileName = sticker.sourceFileName,
                mediaKind = sticker.mediaKind,
                maxFrames = 1,
            ).first
            val bmp = frames.firstOrNull() ?: return@withContext false
            val trayName = mediaProcessor.updateTrayIconFromBitmap(packId, bmp)
            val current = dao.getPackOnce(packId)?.pack ?: return@withContext false
            dao.upsertPack(current.copy(trayIconName = trayName, updatedAt = System.currentTimeMillis()))
            scheduleAutoBackupIfEnabled()
            true
        }

    suspend fun importStickerIntoSlot(
        packId: String,
        slotIndex: Int,
        uri: Uri,
        trimStartSec: Float = 0f,
        trimDurationSec: Float? = null,
        onProgress: ((Int) -> Unit)? = null,
    ): StickerItem = withContext(Dispatchers.IO) {
        val stickerId = UUID.randomUUID().toString()
        val imported = mediaProcessor.importMediaUri(packId, stickerId, uri, trimStartSec, trimDurationSec)
        val rendered = mediaProcessor.renderStickerToWebp(
            packId = packId,
            sourceFileName = imported.sourceFileName,
            mediaKind = imported.mediaKind,
            draft = imported.initialDraft,
            quick = true,
            onProgress = onProgress,
        )
        val webpName = "stk_$stickerId.webp"
        File(mediaProcessor.getPackDir(packId), webpName).writeBytes(rendered.webpBytes)

        val item = StickerItem(
            id = stickerId,
            packId = packId,
            slotIndex = slotIndex,
            mediaKind = imported.mediaKind,
            sourceFileName = imported.sourceFileName,
            renderedWebpName = webpName,
            fileSizeBytes = rendered.webpBytes.size.toLong(),
            isAnimated = rendered.isAnimated,
            durationMs = rendered.durationMs,
            emojis = listOf("😎", "🔥", "✨"),
            draft = imported.initialDraft,
        )

        // Delete any previous sticker occupying this slot
        dao.getPackOnce(packId)?.stickers?.firstOrNull { it.slotIndex == slotIndex }?.let { prev ->
            dao.deleteStickerById(prev.id)
        }
        dao.upsertSticker(item.toEntity())
        touchPackTimestamp(packId)
        scheduleAutoBackupIfEnabled()
        item
    }

    suspend fun saveEditedSticker(
        packId: String,
        sticker: StickerItem,
        newDraft: StickerDraft,
    ): StickerItem = withContext(Dispatchers.IO) {
        val rendered = mediaProcessor.renderStickerToWebp(
            packId = packId,
            sourceFileName = sticker.sourceFileName,
            mediaKind = sticker.mediaKind,
            draft = newDraft,
        )
        val webpFile = File(mediaProcessor.getPackDir(packId), sticker.renderedWebpName)
        webpFile.writeBytes(rendered.webpBytes)
        if (rendered.isAnimated) {
            runCatching { File(mediaProcessor.getPackDir(packId), "full_${sticker.id}").writeText("1") }
        }
        val updated = sticker.copy(
            draft = newDraft,
            fileSizeBytes = rendered.webpBytes.size.toLong(),
            isAnimated = rendered.isAnimated,
            durationMs = rendered.durationMs,
        )
        dao.upsertSticker(updated.toEntity())
        touchPackTimestamp(packId)
        scheduleAutoBackupIfEnabled()
        updated
    }

    suspend fun deleteSticker(packId: String, sticker: StickerItem) = withContext(Dispatchers.IO) {
        dao.deleteStickerById(sticker.id)
        val packDir = mediaProcessor.getPackDir(packId)
        File(packDir, sticker.sourceFileName).delete()
        File(packDir, sticker.renderedWebpName).delete()
        // Re-index slots cleanly or preserve slot positions? Preserving compact order is cleaner for grid
        val remaining = dao.getPackOnce(packId)?.stickers?.sortedBy { it.slotIndex }.orEmpty()
        val reindexed = remaining.mapIndexed { idx, entity -> entity.copy(slotIndex = idx) }
        dao.upsertStickers(reindexed)
        touchPackTimestamp(packId)
        scheduleAutoBackupIfEnabled()
    }

    /**
     * Ensures all stickers in an animated pack are valid animated WebPs so WhatsApp accepts mixed packs.
     */
    suspend fun normalizePackForWhatsApp(packId: String): StickerPack? = withContext(Dispatchers.IO) {
        val pack = getPackOnce(packId) ?: return@withContext null
        if (!pack.isAnimatedPack) return@withContext pack
        val packDir = mediaProcessor.getPackDir(packId)
        val updatedStickers = pack.stickers.map { st ->
            if (st.isAnimated) {
                st
            } else {
                val rendered = mediaProcessor.renderStickerToWebp(
                    packId = packId,
                    sourceFileName = st.sourceFileName,
                    mediaKind = st.mediaKind,
                    draft = st.draft,
                    forceAnimatedWrapper = true,
                )
                File(packDir, st.renderedWebpName).writeBytes(rendered.webpBytes)
                val updated = st.copy(
                    isAnimated = true,
                    fileSizeBytes = rendered.webpBytes.size.toLong(),
                    durationMs = rendered.durationMs,
                )
                dao.upsertSticker(updated.toEntity())
                updated
            }
        }
        pack.copy(stickers = updatedStickers)
    }

    /**
     * Same pipeline as Free Sticker Maker: Conversion -> Compression -> Sauvegarde.
     * Phases are reported as (phase 0..2, percent 0..100).
     */
    class WhatsAppPrep(val pack: StickerPack?, val problems: List<String>)

    suspend fun prepareForWhatsApp(
        packId: String,
        onProgress: (Int, Int) -> Unit,
    ): WhatsAppPrep = withContext(Dispatchers.IO) {
        val pack = getPackOnce(packId) ?: return@withContext WhatsAppPrep(null, emptyList())
        val packDir = mediaProcessor.getPackDir(packId)
        val total = pack.stickers.size.coerceAtLeast(1)

        // Phase 0 - Conversion: full-quality render of animated stickers (and static -> animated wrapper in animated packs)
        onProgress(0, 0)
        var current = pack.stickers.mapIndexed { i, st ->
            val marker = File(packDir, "full_${st.id}")
            val needsFull = st.isAnimated && !marker.exists()
            val needsWrap = pack.isAnimatedPack && !st.isAnimated
            val result = if (needsFull || needsWrap) {
                val rendered = mediaProcessor.renderStickerToWebp(
                    packId = packId,
                    sourceFileName = st.sourceFileName,
                    mediaKind = st.mediaKind,
                    draft = st.draft,
                    forceAnimatedWrapper = pack.isAnimatedPack,
                    onProgress = { p -> onProgress(0, (i * 100 + p) / total) },
                )
                File(packDir, st.renderedWebpName).writeBytes(rendered.webpBytes)
                if (rendered.isAnimated) runCatching { marker.writeText("1") }
                st.copy(
                    isAnimated = rendered.isAnimated,
                    fileSizeBytes = rendered.webpBytes.size.toLong(),
                    durationMs = rendered.durationMs,
                )
            } else {
                st
            }
            onProgress(0, ((i + 1) * 100) / total)
            result
        }

        // Phase 1 - Compression: every file must pass the same checks as WhatsApp's official validator
        onProgress(1, 0)
        val animatedPack = current.any { it.isAnimated }
        val problems = ArrayList<String>()
        current = current.mapIndexed { i, st ->
            val file = File(packDir, st.renderedWebpName)
            var item = st
            var issues = if (file.exists()) StickerFileValidator.problems(file.readBytes(), animatedPack) else listOf("fichier introuvable")
            if (issues.isNotEmpty() && file.exists()) {
                val rendered = mediaProcessor.renderStickerToWebp(
                    packId = packId,
                    sourceFileName = st.sourceFileName,
                    mediaKind = st.mediaKind,
                    draft = st.draft,
                    forceAnimatedWrapper = animatedPack,
                )
                file.writeBytes(rendered.webpBytes)
                item = st.copy(
                    isAnimated = rendered.isAnimated,
                    fileSizeBytes = rendered.webpBytes.size.toLong(),
                    durationMs = rendered.durationMs,
                )
                issues = StickerFileValidator.problems(rendered.webpBytes, animatedPack)
            }
            if (issues.isNotEmpty()) {
                problems += "Sticker ${st.slotIndex + 1} : " + issues.joinToString(", ")
            }
            onProgress(1, ((i + 1) * 100) / total)
            item
        }

        // Phase 2 - Sauvegarde
        onProgress(2, 0)
        current.forEachIndexed { i, st ->
            dao.upsertSticker(st.toEntity())
            onProgress(2, ((i + 1) * 100) / total)
        }
        touchPackTimestamp(packId)
        onProgress(2, 100)
        WhatsAppPrep(getPackOnce(packId) ?: pack.copy(stickers = current), problems)
    }

    suspend fun exportBackupToUri(packs: List<StickerPack>, uri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    backupManager.exportPacksToStream(packs, out)
                } ?: error("Cannot open output stream")
            }.isSuccess
        }

    suspend fun parseBackupFromUri(uri: Uri): ParsedMohBackup? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                backupManager.parseBackupStream(input)
            }
        }.getOrNull()
    }

    suspend fun applyBackup(parsed: ParsedMohBackup, replaceExisting: Boolean): Int =
        withContext(Dispatchers.IO) {
            val existing = getAllPacksOnce()
            val toImport = if (replaceExisting) {
                existing.forEach { old ->
                    mediaProcessor.getPackDir(old.id).deleteRecursively()
                }
                dao.deleteAllStickers()
                dao.deleteAllPacks()
                parsed.manifest.packs
            } else {
                backupManager.deduplicateForMerge(parsed.manifest.packs, existing)
            }

            for (sp in toImport) {
                val srcPackDir = File(parsed.tempExtractDir, "packs/${sp.id}")
                val dstPackDir = mediaProcessor.getPackDir(sp.id)
                if (srcPackDir.exists()) {
                    srcPackDir.listFiles()?.forEach { f ->
                        if (f.isFile) f.copyTo(File(dstPackDir, f.name), overwrite = true)
                    }
                }
                if (!File(dstPackDir, sp.trayIconName).exists()) {
                    mediaProcessor.createDefaultTrayIcon(sp.id)
                }
                dao.upsertPack(
                    PackEntity(
                        id = sp.id,
                        name = sp.name,
                        author = sp.author,
                        trayIconName = sp.trayIconName,
                        createdAt = sp.createdAt,
                        updatedAt = sp.updatedAt,
                    )
                )
                val stickerEntities = sp.stickers.map { st ->
                    StickerEntity(
                        id = st.id,
                        packId = sp.id,
                        slotIndex = st.slotIndex,
                        mediaKind = st.mediaKind,
                        sourceFileName = st.sourceFileName,
                        renderedWebpName = st.renderedWebpName,
                        fileSizeBytes = st.fileSizeBytes,
                        isAnimated = st.isAnimated,
                        durationMs = st.durationMs,
                        emojisCsv = st.emojis.joinToString(","),
                        draftJson = st.draftJson,
                    )
                }
                dao.upsertStickers(stickerEntities)
            }
            parsed.tempExtractDir.deleteRecursively()
            scheduleAutoBackupIfEnabled()
            toImport.size
        }

    private suspend fun touchPackTimestamp(packId: String) {
        val pack = dao.getPackOnce(packId)?.pack ?: return
        dao.upsertPack(pack.copy(updatedAt = System.currentTimeMillis()))
    }

    private fun scheduleAutoBackupIfEnabled() {
        autoBackupScope.launch {
            triggerAutoBackupIfEnabled()
        }
    }

    suspend fun triggerAutoBackupIfEnabled() = withContext(Dispatchers.IO) {
        autoBackupMutex.withLock {
            val settings = settingsRepo.settingsFlow.first()
            if (!settings.autoBackupEnabled) return@withLock
            val packs = getAllPacksOnce()
            val file = backupManager.getAutoBackupFile()
            runCatching {
                file.outputStream().use { out ->
                    backupManager.exportPacksToStream(packs, out)
                }
                settingsRepo.updateLastAutoBackup(System.currentTimeMillis())
            }
        }
    }

    companion object {
        private val autoBackupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val autoBackupMutex = Mutex()
    }
}
