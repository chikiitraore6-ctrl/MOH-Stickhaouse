package com.example.whatsapp

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.BuildConfig
import com.example.data.local.AppDatabase
import com.example.data.local.StickerMappers.toDomain
import com.example.model.StickerPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.FileNotFoundException

class StickerContentProvider : ContentProvider() {

    companion object {
        const val AUTHORITY: String = "${BuildConfig.APPLICATION_ID}.stickercontentprovider"
        private const val METADATA = "metadata"
        private const val STICKERS = "stickers"
        private const val STICKERS_ASSET = "stickers_asset"

        private const val CODE_METADATA = 1
        private const val CODE_METADATA_ITEM = 2
        private const val CODE_STICKERS = 3
        private const val CODE_STICKER_ASSET = 4

        private val METADATA_COLUMNS = arrayOf(
            "sticker_pack_identifier",
            "sticker_pack_name",
            "sticker_pack_publisher",
            "sticker_pack_icon",
            "android_play_store_link",
            "ios_app_download_link",
            "sticker_pack_publisher_email",
            "sticker_pack_publisher_website",
            "sticker_pack_privacy_policy_website",
            "sticker_pack_license_agreement_website",
            "image_data_version",
            "whatsapp_will_not_cache_stickers",
            "animated_sticker_pack",
        )

        private val STICKER_COLUMNS = arrayOf(
            "sticker_file_name",
            "sticker_emoji",
            "sticker_accessibility_text",
        )
    }

    private val uriMatcher = UriMatcher(UriMatcher.NO_MATCH).apply {
        addURI(AUTHORITY, METADATA, CODE_METADATA)
        addURI(AUTHORITY, "$METADATA/*", CODE_METADATA_ITEM)
        addURI(AUTHORITY, "$STICKERS/*", CODE_STICKERS)
        addURI(AUTHORITY, "$STICKERS_ASSET/*/*", CODE_STICKER_ASSET)
    }

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        val ctx = context ?: return null
        val dao = AppDatabase.getInstance(ctx).stickerDao()
        return when (uriMatcher.match(uri)) {
            CODE_METADATA -> {
                val packs = runBlocking(Dispatchers.IO) {
                    dao.getAllPacksOnce().map { it.toDomain() }
                }
                buildPackMetadataCursor(packs)
            }
            CODE_METADATA_ITEM -> {
                val identifier = uri.lastPathSegment ?: return null
                val pack = runBlocking(Dispatchers.IO) {
                    dao.getPackOnce(identifier)?.toDomain()
                } ?: return buildPackMetadataCursor(emptyList())
                buildPackMetadataCursor(listOf(pack))
            }
            CODE_STICKERS -> {
                val identifier = uri.lastPathSegment ?: return null
                val pack = runBlocking(Dispatchers.IO) {
                    dao.getPackOnce(identifier)?.toDomain()
                }
                val cursor = MatrixCursor(STICKER_COLUMNS)
                pack?.stickers?.forEach { sticker ->
                    cursor.addRow(
                        arrayOf<Any>(
                            sticker.renderedWebpName,
                            sticker.emojis.filter { it.isNotBlank() }.take(3).ifEmpty { listOf("\uD83D\uDE00") }.joinToString(","),
                            pack.name,
                        )
                    )
                }
                cursor
            }
            else -> null
        }
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        if (uriMatcher.match(uri) != CODE_STICKER_ASSET) {
            throw FileNotFoundException("Unsupported asset URI: $uri")
        }
        val ctx = context ?: throw FileNotFoundException("Missing context")
        val segments = uri.pathSegments
        if (segments.size < 3) throw FileNotFoundException("Invalid asset path: $uri")
        val packId = segments[segments.size - 2]
        val fileName = segments[segments.size - 1]
        val packDir = File(ctx.filesDir, "packs/$packId")
        val targetFile = File(packDir, fileName)
        if (!targetFile.canonicalPath.startsWith(packDir.canonicalPath) || !targetFile.exists()) {
            throw FileNotFoundException("Asset not found: $packId/$fileName")
        }
        val pfd = ParcelFileDescriptor.open(targetFile, ParcelFileDescriptor.MODE_READ_ONLY)
        return AssetFileDescriptor(pfd, 0L, AssetFileDescriptor.UNKNOWN_LENGTH)
    }

    private fun buildPackMetadataCursor(packs: List<StickerPack>): MatrixCursor {
        val cursor = MatrixCursor(METADATA_COLUMNS)
        for (pack in packs) {
            cursor.addRow(
                arrayOf<Any>(
                    pack.id,
                    pack.name,
                    pack.author,
                    pack.trayIconName,
                    "",
                    "",
                    "",
                    "",
                    "",
                    "",
                    (pack.updatedAt / 1000L).toString(),
                    1,
                    if (pack.isAnimatedPack) 1 else 0,
                )
            )
        }
        return cursor
    }

    override fun getType(uri: Uri): String? = when (uriMatcher.match(uri)) {
        CODE_METADATA -> "vnd.android.cursor.dir/vnd.$AUTHORITY.$METADATA"
        CODE_METADATA_ITEM -> "vnd.android.cursor.item/vnd.$AUTHORITY.$METADATA"
        CODE_STICKERS -> "vnd.android.cursor.dir/vnd.$AUTHORITY.$STICKERS"
        CODE_STICKER_ASSET -> if (uri.lastPathSegment?.endsWith(".png", ignoreCase = true) == true) "image/png" else "image/webp"
        else -> null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}
