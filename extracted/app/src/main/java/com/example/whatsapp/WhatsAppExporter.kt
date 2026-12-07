package com.example.whatsapp

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.R
import com.example.model.StickerPack
import java.io.File

enum class WhatsAppTarget(val packageName: String) {
    MESSENGER("com.whatsapp"),
    BUSINESS("com.whatsapp.w4b"),
}

object WhatsAppExporter {
    const val ACTION_ENABLE_STICKER_PACK = "com.whatsapp.intent.action.ENABLE_STICKER_PACK"
    const val EXTRA_STICKER_PACK_ID = "sticker_pack_id"
    const val EXTRA_STICKER_PACK_AUTHORITY = "sticker_pack_authority"
    const val EXTRA_STICKER_PACK_NAME = "sticker_pack_name"

    fun getInstalledTargets(context: Context): List<WhatsAppTarget> {
        val pm = context.packageManager
        return WhatsAppTarget.entries.filter { target ->
            isPackageInstalled(pm, target.packageName)
        }
    }

    private fun isPackageInstalled(pm: PackageManager, pkg: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, 0)
            }
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    /** Same intent as the official WhatsApp sample; it must be started with startActivityForResult from an Activity. */
    fun buildAddPackIntent(pack: StickerPack, target: WhatsAppTarget): Intent =
        Intent(ACTION_ENABLE_STICKER_PACK).apply {
            setPackage(target.packageName)
            putExtra(EXTRA_STICKER_PACK_ID, pack.id)
            putExtra(EXTRA_STICKER_PACK_AUTHORITY, StickerContentProvider.AUTHORITY)
            putExtra(EXTRA_STICKER_PACK_NAME, pack.name)
        }

    fun sharePackStickers(context: Context, pack: StickerPack) {
        val authority = "${BuildConfig.APPLICATION_ID}.fileprovider"
        val packDir = File(context.filesDir, "packs/${pack.id}")
        val uris = ArrayList(
            pack.stickers.mapNotNull { st ->
                val f = File(packDir, st.renderedWebpName)
                if (f.exists()) FileProvider.getUriForFile(context, authority, f) else null
            }
        )
        if (uris.isEmpty()) return
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = "image/webp"
                putExtra(Intent.EXTRA_STREAM, uris.first())
                putExtra(Intent.EXTRA_TEXT, "${pack.name} — ${pack.author}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "image/webp"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                putExtra(Intent.EXTRA_TEXT, "${pack.name} — ${pack.author}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val chooser = Intent.createChooser(intent, context.getString(R.string.share_via)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun shareMohPackFile(context: Context, file: File) {
        if (!file.exists()) return
        val authority = "${BuildConfig.APPLICATION_ID}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, context.getString(R.string.share_mohpack_friend)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
