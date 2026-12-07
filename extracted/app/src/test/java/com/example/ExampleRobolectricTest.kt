package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.backup.MohPackBackupManager
import com.example.data.local.AppDatabase
import com.example.data.local.PackEntity
import com.example.data.local.StickerEntity
import com.example.data.preferences.AppLanguage
import com.example.media.AnimatedWebpMuxer
import com.example.model.MediaKind
import com.example.model.StickerDraft
import com.example.model.StickerItem
import com.example.model.StickerPack
import com.example.ui.util.LocaleHelper
import com.example.whatsapp.StickerContentProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    @Test
    fun appName_andFrEnLocalization_workCorrectly() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("MOH-StikHaouse", base.getString(R.string.app_name))

        val frCtx = LocaleHelper.localizedContext(base, AppLanguage.FR)
        val enCtx = LocaleHelper.localizedContext(base, AppLanguage.EN)
        assertEquals("Créer un nouveau pack", frCtx.getString(R.string.create_new_pack))
        assertEquals("Create New Pack", enCtx.getString(R.string.create_new_pack))
    }

    @Test
    fun trayIconEncoder_produces96x96Under50Kb_andMuxerProducesRiffHeader() {
        val bmp1 = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.RED)
        }
        val bmp2 = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLACK)
        }

        val trayBytes = AnimatedWebpMuxer.encodeTrayIconPng(bmp1)
        assertTrue(trayBytes.isNotEmpty())
        assertTrue(trayBytes.size <= AnimatedWebpMuxer.MAX_TRAY_BYTES)

        val animBytes = AnimatedWebpMuxer.encodeAnimatedWebp(listOf(bmp1, bmp2), listOf(150, 150))
        assertTrue(animBytes.size <= AnimatedWebpMuxer.MAX_ANIMATED_BYTES)
        assertEquals("RIFF", String(animBytes, 0, 4, Charsets.US_ASCII))
        assertEquals("WEBP", String(animBytes, 8, 4, Charsets.US_ASCII))
        val headerStr = String(animBytes, 0, minOf(animBytes.size, 64), Charsets.US_ASCII)
        assertTrue(headerStr.contains("VP8X"))
        assertTrue(headerStr.contains("ANIM"))
        assertTrue(headerStr.contains("ANMF"))
    }

    @Test
    fun mohPackBackup_roundTripsAndDeduplicates() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val manager = MohPackBackupManager(ctx)
        val packId = "pack-test-1"
        val packDir = File(ctx.filesDir, "packs/$packId").apply { mkdirs() }
        File(packDir, "tray.png").writeBytes(byteArrayOf(1, 2, 3))
        File(packDir, "stk_1.webp").writeBytes(byteArrayOf(4, 5, 6))

        val pack = StickerPack(
            id = packId,
            name = "Test Pack",
            author = "Karim MOH",
            trayIconName = "tray.png",
            createdAt = 1000L,
            updatedAt = 2000L,
            stickers = listOf(
                StickerItem(
                    id = "1",
                    packId = packId,
                    slotIndex = 0,
                    mediaKind = MediaKind.IMAGE,
                    sourceFileName = "src_1.png",
                    renderedWebpName = "stk_1.webp",
                    fileSizeBytes = 3L,
                    isAnimated = false,
                    durationMs = 0,
                    emojis = listOf("🔥"),
                    draft = StickerDraft(),
                )
            ),
        )

        val baos = ByteArrayOutputStream()
        manager.exportPacksToStream(listOf(pack), baos)
        val parsed = manager.parseBackupStream(ByteArrayInputStream(baos.toByteArray()))
        assertEquals(1, parsed.manifest.packs.size)
        assertEquals("Karim MOH", parsed.manifest.packs.first().author)

        val deduped = manager.deduplicateForMerge(parsed.manifest.packs, listOf(pack))
        assertEquals(0, deduped.size)
        parsed.tempExtractDir.deleteRecursively()
    }

    @Test
    fun stickerContentProvider_servesMetadataAndStickers() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val dao = AppDatabase.getInstance(ctx).stickerDao()
        runBlocking {
            dao.upsertPack(
                PackEntity(
                    id = "p1",
                    name = "Rose Pack",
                    author = "Karim MOH",
                    trayIconName = "tray.png",
                    createdAt = 1000L,
                    updatedAt = 2000L,
                )
            )
            dao.upsertSticker(
                StickerEntity(
                    id = "s1",
                    packId = "p1",
                    slotIndex = 0,
                    mediaKind = MediaKind.IMAGE.name,
                    sourceFileName = "src_s1.png",
                    renderedWebpName = "stk_s1.webp",
                    fileSizeBytes = 1234L,
                    isAnimated = true,
                    durationMs = 1500,
                    emojisCsv = "🔥,❤️",
                    draftJson = "{}",
                )
            )
        }

        val provider = Robolectric.setupContentProvider(
            StickerContentProvider::class.java,
            StickerContentProvider.AUTHORITY,
        )
        val metaUri = Uri.parse("content://${StickerContentProvider.AUTHORITY}/metadata")
        provider.query(metaUri, null, null, null, null).use { cursor ->
            assertNotNull(cursor)
            assertTrue(cursor!!.moveToFirst())
            assertEquals("p1", cursor.getString(cursor.getColumnIndexOrThrow("sticker_pack_identifier")))
            assertEquals("Rose Pack", cursor.getString(cursor.getColumnIndexOrThrow("sticker_pack_name")))
            assertEquals("Karim MOH", cursor.getString(cursor.getColumnIndexOrThrow("sticker_pack_publisher")))
            assertEquals(1, cursor.getInt(cursor.getColumnIndexOrThrow("animated_sticker_pack")))
        }

        val stickersUri = Uri.parse("content://${StickerContentProvider.AUTHORITY}/stickers/p1")
        provider.query(stickersUri, null, null, null, null).use { cursor ->
            assertNotNull(cursor)
            assertTrue(cursor!!.moveToFirst())
            assertEquals("stk_s1.webp", cursor.getString(cursor.getColumnIndexOrThrow("sticker_image")))
        }

        // Verify openAssetFile serves actual tray & sticker files
        val packDir = File(ctx.filesDir, "packs/p1").apply { mkdirs() }
        File(packDir, "tray.png").writeBytes(byteArrayOf(10, 20, 30))
        File(packDir, "stk_s1.webp").writeBytes(byteArrayOf(40, 50, 60))

        val trayAssetUri = Uri.parse("content://${StickerContentProvider.AUTHORITY}/stickers_asset/p1/tray.png")
        provider.openAssetFile(trayAssetUri, "r").use { afd ->
            assertNotNull(afd)
            assertEquals(3L, afd!!.length)
        }
        val stickerAssetUri = Uri.parse("content://${StickerContentProvider.AUTHORITY}/stickers_asset/p1/stk_s1.webp")
        provider.openAssetFile(stickerAssetUri, "r").use { afd ->
            assertNotNull(afd)
            assertEquals(3L, afd!!.length)
        }
    }

    @Test
    fun repository_createRenameDuplicateDelete_worksEndToEnd() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val repo = com.example.data.StickerRepository(ctx)
        runBlocking {
            val created = repo.createPack("Mon Pack", "Karim")
            assertEquals("Karim MOH", created.author)
            assertTrue(File(ctx.filesDir, "packs/${created.id}/${created.trayIconName}").exists())

            repo.renamePack(created.id, "Pack Renommé", "Ali")
            val renamed = repo.getPackOnce(created.id)!!
            assertEquals("Pack Renommé", renamed.name)
            assertEquals("Ali MOH", renamed.author)

            val dup = repo.duplicatePack(created.id, "(Copie)")!!
            assertEquals("Pack Renommé (Copie)", dup.name)
            assertEquals("Ali MOH", dup.author)

            repo.deletePack(created.id)
            repo.deletePack(dup.id)
        }
    }

    @Test
    fun repository_saveAnimatedTextSticker_producesAnimatedWebpAndUpdatesPack() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val repo = com.example.data.StickerRepository(ctx)
        val tmpImg = File(ctx.cacheDir, "sample_sticker.png")
        val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
        }
        tmpImg.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

        runBlocking {
            val pack = repo.createPack("Anim Pack", "Karim")
            val imported = repo.importStickerIntoSlot(pack.id, 0, Uri.fromFile(tmpImg))
            assertEquals(MediaKind.IMAGE, imported.mediaKind)

            val animLayer = com.example.model.StickerTextLayer(
                text = "MOH",
                strokeWidth = 6f,
                hasShadow = true,
                loopAnim = com.example.model.AnimationSpec(
                    typeId = com.example.model.TextAnimationType.SPIN.id,
                    durationSec = 1.0f,
                    speed = 1.0f,
                    loopEnabled = true,
                ),
            )
            val updatedDraft = imported.draft.copy(textLayers = listOf(animLayer))
            val saved = repo.saveEditedSticker(pack.id, imported, updatedDraft)

            assertTrue(saved.isAnimated)
            assertTrue(saved.fileSizeBytes in 1..AnimatedWebpMuxer.MAX_ANIMATED_BYTES.toLong())
            val outFile = File(ctx.filesDir, "packs/${pack.id}/${saved.renderedWebpName}")
            assertTrue(outFile.exists())
            val bytes = outFile.readBytes()
            assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
            assertEquals("WEBP", String(bytes, 8, 4, Charsets.US_ASCII))

            val reloadedPack = repo.getPackOnce(pack.id)!!
            assertEquals(1, reloadedPack.stickers.size)
            assertTrue(reloadedPack.stickers.first().isAnimated)

            repo.deletePack(pack.id)
        }
    }

    @Test
    fun mainActivity_launchesWithoutCrashing() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertNotNull(activity)
    }
}
