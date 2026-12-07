package com.example.backup

import android.content.Context
import com.example.data.local.PackEntity
import com.example.data.local.StickerMappers
import com.example.data.local.StickerMappers.toEntity
import com.example.model.StickerItem
import com.example.model.StickerPack
import com.squareup.moshi.JsonClass
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@JsonClass(generateAdapter = true)
data class MohPackManifest(
    val formatVersion: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val packs: List<MohPackSerializedPack>,
)

@JsonClass(generateAdapter = true)
data class MohPackSerializedPack(
    val id: String,
    val name: String,
    val author: String,
    val trayIconName: String,
    val createdAt: Long,
    val updatedAt: Long,
    val stickers: List<MohPackSerializedSticker>,
)

@JsonClass(generateAdapter = true)
data class MohPackSerializedSticker(
    val id: String,
    val slotIndex: Int,
    val mediaKind: String,
    val sourceFileName: String,
    val renderedWebpName: String,
    val fileSizeBytes: Long,
    val isAnimated: Boolean,
    val durationMs: Int,
    val emojis: List<String>,
    val draftJson: String,
)

data class ParsedMohBackup(
    val manifest: MohPackManifest,
    val tempExtractDir: File,
)

class MohPackBackupManager(private val context: Context) {

    private val manifestAdapter = StickerMappers.moshi.adapter(MohPackManifest::class.java)

    fun getAutoBackupFile(): File {
        val dir = File(context.filesDir, "backups").apply { mkdirs() }
        return File(dir, "auto_backup.mohpack")
    }

    fun exportPacksToStream(packs: List<StickerPack>, outputStream: OutputStream) {
        val serializedPacks = packs.map { pack ->
            MohPackSerializedPack(
                id = pack.id,
                name = pack.name,
                author = pack.author,
                trayIconName = pack.trayIconName,
                createdAt = pack.createdAt,
                updatedAt = pack.updatedAt,
                stickers = pack.stickers.map { s ->
                    MohPackSerializedSticker(
                        id = s.id,
                        slotIndex = s.slotIndex,
                        mediaKind = s.mediaKind.name,
                        sourceFileName = s.sourceFileName,
                        renderedWebpName = s.renderedWebpName,
                        fileSizeBytes = s.fileSizeBytes,
                        isAnimated = s.isAnimated,
                        durationMs = s.durationMs,
                        emojis = s.emojis,
                        draftJson = StickerMappers.draftToJson(s.draft),
                    )
                },
            )
        }
        val manifest = MohPackManifest(packs = serializedPacks)
        val manifestJson = manifestAdapter.toJson(manifest)

        ZipOutputStream(outputStream.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifestJson.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            for (pack in packs) {
                val packDir = File(context.filesDir, "packs/${pack.id}")
                if (!packDir.exists()) continue
                packDir.listFiles()?.forEach { file ->
                    if (file.isFile) {
                        zip.putNextEntry(ZipEntry("packs/${pack.id}/${file.name}"))
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }
        }
    }

    fun parseBackupStream(inputStream: InputStream): ParsedMohBackup {
        val extractDir = File(context.cacheDir, "mohpack_import_${System.currentTimeMillis()}").apply {
            mkdirs()
        }
        ZipInputStream(inputStream.buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val outFile = File(extractDir, entry.name)
                // Guard against Zip Slip
                if (!outFile.canonicalPath.startsWith(extractDir.canonicalPath)) {
                    throw SecurityException("Invalid zip entry path")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    outFile.outputStream().use { zip.copyTo(it) }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val manifestFile = File(extractDir, "manifest.json")
        if (!manifestFile.exists()) error("Missing manifest.json")
        val manifest = manifestAdapter.fromJson(manifestFile.readText(Charsets.UTF_8))
            ?: error("Invalid manifest.json")
        return ParsedMohBackup(manifest = manifest, tempExtractDir = extractDir)
    }

    fun deduplicateForMerge(
        incoming: List<MohPackSerializedPack>,
        existingPacks: List<StickerPack>,
    ): List<MohPackSerializedPack> {
        val existingIds = existingPacks.map { it.id }.toSet()
        val existingSignatures = existingPacks.map {
            "${it.name.trim().lowercase()}|${it.author.trim().lowercase()}|${it.stickers.size}"
        }.toSet()
        return incoming.filter { candidate ->
            val sig = "${candidate.name.trim().lowercase()}|${candidate.author.trim().lowercase()}|${candidate.stickers.size}"
            candidate.id !in existingIds && sig !in existingSignatures
        }
    }
}
