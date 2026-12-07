package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import android.media.ExifInterface
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.model.MediaKind
import com.example.model.StickerDraft
import com.example.model.StickerFont
import com.example.model.StickerTextLayer
import com.example.model.TextAnimationEngine
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

class StickerMediaProcessor(private val context: Context) {

    private companion object {
        const val MAX_RENDER_FRAMES = 60
        const val QUICK_RENDER_FRAMES = 24
    }

    private val typefaceCache = mutableMapOf<String, Typeface>()

    private fun getCachedTypeface(fontId: String): Typeface {
        return typefaceCache.getOrPut(fontId) {
            val font = StickerFont.fromId(fontId)
            runCatching { ResourcesCompat.getFont(context, font.fontRes) }.getOrNull()
                ?: Typeface.DEFAULT_BOLD
        }
    }

    data class ImportedMedia(
        val mediaKind: MediaKind,
        val sourceFileName: String,
        val durationMs: Int,
        val initialDraft: StickerDraft,
    )

    data class RenderedStickerResult(
        val webpBytes: ByteArray,
        val isAnimated: Boolean,
        val durationMs: Int,
    )

    fun getPackDir(packId: String): File =
        File(context.filesDir, "packs/$packId").apply { mkdirs() }

    fun getStickerSourceFile(packId: String, fileName: String): File =
        File(getPackDir(packId), fileName)

    fun createDefaultTrayIcon(packId: String): String {
        val packDir = getPackDir(packId)
        val trayName = "tray.png"
        val outFile = File(packDir, trayName)
        val logoBitmap = BitmapFactory.decodeResource(context.resources, R.drawable.img_moh_logo_1796348855704)
        val pngBytes = AnimatedWebpMuxer.encodeTrayIconPng(logoBitmap)
        outFile.writeBytes(pngBytes)
        return trayName
    }

    fun updateTrayIconFromBitmap(packId: String, bitmap: Bitmap): String {
        val packDir = getPackDir(packId)
        val trayName = "tray.png"
        val square = cropCenterSquare(bitmap, AnimatedWebpMuxer.TRAY_SIZE)
        val pngBytes = AnimatedWebpMuxer.encodeTrayIconPng(square)
        File(packDir, trayName).writeBytes(pngBytes)
        return trayName
    }

    fun updateTrayIconFromUri(packId: String, uri: Uri): String? {
        val bmp = decodeBitmapFromUri(uri, 512) ?: return null
        return updateTrayIconFromBitmap(packId, bmp)
    }

    fun importMediaUri(
        packId: String,
        stickerId: String,
        uri: Uri,
        trimStartSec: Float = 0f,
        trimDurationSec: Float? = null,
    ): ImportedMedia {
        val packDir = getPackDir(packId)
        val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
        val displayName = queryDisplayName(uri) ?: "media"
        val ext = displayName.substringAfterLast('.', "").lowercase()

        val tempFile = File(packDir, "tmp_${stickerId}_raw")
        context.contentResolver.openInputStream(uri)?.use { input ->
            tempFile.outputStream().use { output -> input.copyTo(output) }
        } ?: error("Cannot read URI $uri")

        val mediaKind = detectMediaKind(mime, ext, tempFile)
        val finalExt = when (mediaKind) {
            MediaKind.GIF -> "gif"
            MediaKind.VIDEO -> if (ext.isNotBlank()) ext else "mp4"
            MediaKind.IMAGE -> "png"
        }
        val storedName = "src_$stickerId.$finalExt"
        val destFile = File(packDir, storedName)

        var durationMs = 0
        var rawVideoDurationMs = 0L
        when (mediaKind) {
            MediaKind.IMAGE -> {
                val decoded = decodeBitmapWithExif(tempFile)
                    ?: error("Unsupported image format")
                val centered512 = fitAndCenterIn512(decoded)
                destFile.outputStream().use { out ->
                    centered512.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                tempFile.delete()
            }
            MediaKind.GIF -> {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
                durationMs = probeGifDurationMs(destFile).coerceIn(800, AnimatedWebpMuxer.MAX_DURATION_MS)
            }
            MediaKind.VIDEO -> {
                if (!tempFile.renameTo(destFile)) {
                    tempFile.copyTo(destFile, overwrite = true)
                    tempFile.delete()
                }
                rawVideoDurationMs = probeVideoDurationMs(destFile).toLong()
                durationMs = rawVideoDurationMs.toInt().coerceIn(800, AnimatedWebpMuxer.SAFE_DURATION_MS)
            }
        }

        val initialDraft = if (mediaKind == MediaKind.VIDEO) {
            val maxStart = (rawVideoDurationMs / 1000f - 1f).coerceAtLeast(0f)
            val start = trimStartSec.coerceIn(0f, maxStart)
            val available = (rawVideoDurationMs / 1000f - start).coerceAtLeast(1f)
            StickerDraft(
                trimDurationSec = (trimDurationSec ?: 10f).coerceIn(1f, minOf(9.5f, available)),
                trimStartSec = start,
                sourceDurationMs = rawVideoDurationMs,
            )
        } else {
            StickerDraft(
                trimDurationSec = if (durationMs > 0) (durationMs / 1000f).coerceIn(1f, 9.5f) else 3.0f,
            )
        }

        return ImportedMedia(
            mediaKind = mediaKind,
            sourceFileName = storedName,
            durationMs = durationMs,
            initialDraft = initialDraft,
        )
    }

    fun loadPreviewFrames(
        packId: String,
        sourceFileName: String,
        mediaKind: MediaKind,
        maxFrames: Int = 50,
        maxDurationSec: Float = 10f,
        startSec: Float = 0f,
    ): Pair<List<Bitmap>, List<Int>> {
        val file = getStickerSourceFile(packId, sourceFileName)
        if (!file.exists()) {
            val fallback = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
            return listOf(fallback) to listOf(100)
        }
        return when (mediaKind) {
            MediaKind.IMAGE -> {
                val bmp = BitmapFactory.decodeFile(file.absolutePath)
                    ?: Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
                listOf(fitAndCenterIn512(bmp)) to listOf(100)
            }
            MediaKind.GIF -> extractGifFrames(file, maxFrames)
            MediaKind.VIDEO -> extractVideoFrames(file, maxFrames, maxDurationSec, startSec)
        }
    }

    fun renderStickerToWebp(
        packId: String,
        sourceFileName: String,
        mediaKind: MediaKind,
        draft: StickerDraft,
        forceAnimatedWrapper: Boolean = false,
        quick: Boolean = false,
        onProgress: ((Int) -> Unit)? = null,
    ): RenderedStickerResult {
        val isAnimated = mediaKind != MediaKind.IMAGE || draft.hasAnimatedText() || forceAnimatedWrapper
        val sourceFile = getStickerSourceFile(packId, sourceFileName)

        if (!isAnimated) {
            val baseBmp = BitmapFactory.decodeFile(sourceFile.absolutePath)
                ?.let { fitAndCenterIn512(it) }
                ?: Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
            val composited = compositeFrame(baseBmp, draft, elapsedSec = 0f, totalCycleSec = 3.2f)
            val bytes = try {
                AnimatedWebpMuxer.encodeStaticWebp(composited)
            } finally {
                if (composited !== baseBmp && !composited.isRecycled) composited.recycle()
                if (!baseBmp.isRecycled) baseBmp.recycle()
            }
            return RenderedStickerResult(webpBytes = bytes, isAnimated = false, durationMs = 0)
        }

        val targetDurationMs = when (mediaKind) {
            MediaKind.VIDEO -> (draft.trimDurationSec * 1000f).roundToInt().coerceIn(800, AnimatedWebpMuxer.SAFE_DURATION_MS)
            MediaKind.GIF -> probeGifDurationMs(sourceFile).coerceIn(800, AnimatedWebpMuxer.SAFE_DURATION_MS)
            MediaKind.IMAGE -> 3200
        }

        // 1) Analyse the source: real frame timestamps of THIS video / GIF (no fixed fps).
        onProgress?.invoke(1)
        val startMs = if (mediaKind == MediaKind.VIDEO) (draft.trimStartSec * 1000f).roundToInt().coerceAtLeast(0) else 0
        val timeline: VideoTimeline? =
            if (mediaKind == MediaKind.VIDEO) videoTimeline(sourceFile, startMs, startMs + targetDurationMs) else null
        val sourceTimes: List<Int> = when (mediaKind) {
            MediaKind.VIDEO -> timeline?.times ?: emptyList()
            MediaKind.GIF -> gifFrameTimesMs(sourceFile, targetDurationMs)
            MediaKind.IMAGE -> List((targetDurationMs / 40).coerceAtLeast(8)) { it * 40 }
        }.ifEmpty { List((targetDurationMs / 100).coerceAtLeast(8)) { it * 100 } }
        val t0 = sourceTimes.first()
        val relTimes = sourceTimes.map { it - t0 }
        onProgress?.invoke(2)

        val staticBase: Bitmap? = if (mediaKind == MediaKind.IMAGE) {
            BitmapFactory.decodeFile(sourceFile.absolutePath)?.let { fitAndCenterIn512(it) }
                ?: Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        } else null
        val retriever: MediaMetadataRetriever? = if (mediaKind == MediaKind.VIDEO) {
            runCatching { MediaMetadataRetriever().apply { setDataSource(sourceFile.absolutePath) } }.getOrNull()
        } else null
        @Suppress("DEPRECATION")
        val movie: Movie? = if (mediaKind == MediaKind.GIF) {
            runCatching { FileInputStream(sourceFile).use { Movie.decodeStream(it) } }.getOrNull()
        } else null
        val movieDur = movie?.duration() ?: 0
        val videoFetcher: VideoFrameFetcher? =
            if (retriever != null && timeline != null) VideoFrameFetcher(retriever, timeline) else null

        // Video decoding runs on its own thread with a time limit, so a stuck codec can never freeze the import.
        val fetchExecutor = if (mediaKind == MediaKind.VIDEO) Executors.newSingleThreadExecutor() else null
        var hung = false
        fun fetchBase(pos: Int): Bitmap? = when (mediaKind) {
            MediaKind.IMAGE -> null
            MediaKind.VIDEO -> {
                val f = videoFetcher
                if (f == null || fetchExecutor == null || hung) {
                    null
                } else {
                    val future = fetchExecutor.submit(Callable<Bitmap?> { f.frameAt(pos) })
                    try {
                        future.get(20, TimeUnit.SECONDS)
                    } catch (_: TimeoutException) {
                        hung = true
                        future.cancel(true)
                        null
                    } catch (_: Throwable) {
                        null
                    }
                }
            }
            MediaKind.GIF -> {
                if (movie != null && movieDur > 0) {
                    movie.setTime(sourceTimes[pos] % movieDur)
                    val raw = Bitmap.createBitmap(
                        movie.width().coerceAtLeast(1),
                        movie.height().coerceAtLeast(1),
                        Bitmap.Config.ARGB_8888,
                    )
                    movie.draw(Canvas(raw), 0f, 0f)
                    val fitted = fitAndCenterIn512(raw)
                    if (fitted !== raw && !raw.isRecycled) raw.recycle()
                    fitted
                } else null
            }
        }

        val totalSec = targetDurationMs / 1000f
        val sizeBudget = AnimatedWebpMuxer.SAFE_ANIMATED_BYTES * 0.96f - 200f
        val deadline = SystemClock.elapsedRealtime() + if (quick) 25_000L else 120_000L
        val pool = Executors.newFixedThreadPool(2)

        var prevBase: Bitmap? = null
        var probeBase: Bitmap? = null
        try {
            val last = sourceTimes.lastIndex
            val n = if (quick) {
                minOf(sourceTimes.size, QUICK_RENDER_FRAMES)
            } else {
                // 2) Weigh the first frame to learn how heavy THIS content is once compressed.
                probeBase = fetchBase(0)
                val base0 = staticBase ?: probeBase ?: Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
                val frame0 = compositeFrame(base0, draft, 0f, totalSec)
                val avgBytes = (AnimatedWebpMuxer.encodeFramePayload(frame0, Int.MAX_VALUE, 3).payload.size + 40L)
                    .coerceAtLeast(2_000L)
                if (!frame0.isRecycled) frame0.recycle()
                onProgress?.invoke(4)
                // 3) How many frames fit the WhatsApp size limit? Keep the source's own rate if possible.
                val fitAtMidQuality = (sizeBudget / avgBytes).toInt()
                minOf(sourceTimes.size, (fitAtMidQuality * 1.4f).toInt().coerceAtLeast(8), MAX_RENDER_FRAMES)
            }
            val picked = if (n >= sourceTimes.size) {
                sourceTimes.indices.toList()
            } else {
                (0 until n).map { k -> Math.round(k * last.toFloat() / (n - 1).coerceAtLeast(1)) }.distinct()
            }
            videoFetcher?.setNeeded(picked)

            onProgress?.invoke(6)
            val budgetPerFrame = (sizeBudget / picked.size).toInt()
            val pending = ArrayList<Future<AnimatedWebpMuxer.FramePayload>>()
            val payloads = ArrayList<ByteArray>(picked.size)
            val durations = ArrayList<Int>(picked.size)
            val qualityHint = AtomicInteger(2)
            var collected = 0
            fun drainOne() {
                val r = pending[collected++].get()
                qualityHint.set(r.nextQualityIndex)
                payloads += r.payload
            }

            for ((k, idx) in picked.withIndex()) {
                if (k > 0 && SystemClock.elapsedRealtime() > deadline) break
                var fresh: Bitmap? = null
                if (k == 0 && probeBase != null) {
                    fresh = probeBase
                    probeBase = null
                } else {
                    fresh = fetchBase(idx)
                }
                if (fresh != null) {
                    val old = prevBase
                    prevBase = fresh
                    if (old != null && old !== fresh && !old.isRecycled) old.recycle()
                }
                val base = staticBase ?: prevBase ?: Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
                val frame = compositeFrame(base, draft, relTimes[idx] / 1000f, totalSec)
                val hint = qualityHint.get()
                // compressing runs on worker threads while the next frame is being decoded
                pending += pool.submit(Callable<AnimatedWebpMuxer.FramePayload> {
                    try {
                        AnimatedWebpMuxer.encodeFramePayload(frame, budgetPerFrame, hint)
                    } finally {
                        if (!frame.isRecycled) frame.recycle()
                    }
                })
                val nextRel = if (k + 1 < picked.size) relTimes[picked[k + 1]] else targetDurationMs
                durations += (nextRel - relTimes[idx]).coerceAtLeast(20)
                if (pending.size - collected >= 3) drainOne()
                onProgress?.invoke(6 + ((k + 1) * 92) / picked.size)
            }
            while (collected < pending.size) drainOne()

            val webpBytes = AnimatedWebpMuxer.muxFitted(
                payloads,
                durations.take(payloads.size),
                AnimatedWebpMuxer.SAFE_ANIMATED_BYTES,
            )
            val total = durations.take(payloads.size).sum().coerceAtMost(AnimatedWebpMuxer.SAFE_DURATION_MS)
            onProgress?.invoke(100)
            return RenderedStickerResult(webpBytes = webpBytes, isAnimated = true, durationMs = total)
        } finally {
            runCatching { pool.shutdownNow() }
            runCatching { fetchExecutor?.shutdownNow() }
            runCatching { videoFetcher?.release() }
            runCatching { retriever?.release() }
            staticBase?.let { if (!it.isRecycled) it.recycle() }
            prevBase?.let { if (!it.isRecycled) it.recycle() }
            probeBase?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    /** Frame decoded directly at <=512 px (much faster and lighter than full resolution). */
    private fun retrieverFrame(r: MediaMetadataRetriever, absMs: Int, dstW: Int, dstH: Int): Bitmap? {
        val tUs = absMs * 1000L
        for (opt in intArrayOf(MediaMetadataRetriever.OPTION_CLOSEST, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)) {
            val b = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && dstW > 0 && dstH > 0) {
                    r.getScaledFrameAtTime(tUs, opt, dstW, dstH)
                } else {
                    r.getFrameAtTime(tUs, opt)
                }
            }.getOrNull()
            if (b != null) return b
        }
        return null
    }

    private fun videoScaleDims(r: MediaMetadataRetriever): Pair<Int, Int> {
        val vw = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        val vh = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        val w = if (rot == 90 || rot == 270) vh else vw
        val h = if (rot == 90 || rot == 270) vw else vh
        if (w <= 0 || h <= 0) return 0 to 0
        val sc = minOf(1f, 512f / minOf(w, h))
        return (w * sc).roundToInt().coerceAtLeast(1) to (h * sc).roundToInt().coerceAtLeast(1)
    }

    private class VideoTimeline(val times: List<Int>, val firstFrameIndex: Int)

    /**
     * Real presentation timestamps (ms) of the video frames inside [startMs, endMs], read without decoding,
     * plus the index of the first one in the whole file (used for fast sequential decoding).
     */
    private fun videoTimeline(file: File, startMs: Int, endMs: Int): VideoTimeline {
        val ex = MediaExtractor()
        val all = ArrayList<Int>()
        try {
            ex.setDataSource(file.absolutePath)
            var track = -1
            for (i in 0 until ex.trackCount) {
                val mime = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/")) { track = i; break }
            }
            if (track >= 0) {
                ex.selectTrack(track)
                while (all.size < 60_000) {
                    val tUs = ex.sampleTime
                    if (tUs < 0) break
                    val ms = (tUs / 1000L).toInt()
                    if (ms > endMs + 1000) break
                    all += ms
                    if (!ex.advance()) break
                }
            }
        } catch (_: Throwable) {
        } finally {
            runCatching { ex.release() }
        }
        val sorted = all.sorted().distinct()
        val inRange = sorted.filter { it in startMs..endMs }
        if (inRange.size >= 2) {
            return VideoTimeline(inRange, sorted.count { it < startMs })
        }
        // Fallback: declared frame rate, else 30 fps (no sequential decoding in this case).
        val fps = runCatching {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(file.absolutePath)
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()
            } finally { runCatching { r.release() } }
        }.getOrNull()?.takeIf { it in 1f..120f } ?: 30f
        val step = 1000f / fps
        val count = ((endMs - startMs) / step).toInt().coerceAtLeast(2)
        return VideoTimeline(List(count) { startMs + (it * step).toInt() }, -1)
    }

    /** Decodes frames in order (one decoder pass per small batch) instead of seeking for every single frame. */
    private inner class VideoFrameFetcher(
        private val retriever: MediaMetadataRetriever,
        private val timeline: VideoTimeline,
    ) {
        private val times = timeline.times
        private val dims = runCatching { videoScaleDims(retriever) }.getOrDefault(0 to 0)
        private val cache = HashMap<Int, Bitmap>()
        private var needed: Set<Int> = emptySet()
        private var lastNeeded = 0
        private val batchSize: Int
        private var sequential: Boolean

        init {
            val vw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toLongOrNull() ?: 0L
            val vh = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toLongOrNull() ?: 0L
            batchSize = if (vw * vh > 2_100_000L) 3 else 8
            sequential = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && timeline.firstFrameIndex >= 0 && run {
                val frameCount = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull()
                val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                if (frameCount == null || durMs == null || durMs <= 0L || times.size < 3) {
                    false
                } else {
                    val fpsMeta = frameCount * 1000f / durMs
                    val span = (times.last() - times.first()).coerceAtLeast(1)
                    val fpsTimes = (times.size - 1) * 1000f / span
                    kotlin.math.abs(fpsMeta - fpsTimes) / fpsTimes < 0.25f
                }
            }
        }

        fun setNeeded(positions: List<Int>) {
            needed = positions.toHashSet()
            lastNeeded = positions.maxOrNull() ?: 0
        }

        fun frameAt(pos: Int): Bitmap? {
            if (sequential) {
                val b = sequentialFrame(pos)
                if (b != null) return b
                sequential = false
            }
            val raw = retrieverFrame(retriever, times[pos], dims.first, dims.second) ?: return null
            val fitted = fitAndCenterIn512(raw)
            if (fitted !== raw && !raw.isRecycled) raw.recycle()
            return fitted
        }

        private fun sequentialFrame(pos: Int): Bitmap? {
            cache.remove(pos)?.let { return it }
            releaseCache()
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
            val count = minOf(batchSize, lastNeeded - pos + 1).coerceAtLeast(1)
            val raws = runCatching { retriever.getFramesAtIndex(timeline.firstFrameIndex + pos, count) }.getOrNull()
            if (raws == null || raws.isEmpty()) return null
            raws.forEachIndexed { k, raw ->
                if ((pos + k) in needed) {
                    val fitted = fitAndCenterIn512(raw)
                    if (fitted !== raw && !raw.isRecycled) raw.recycle()
                    cache[pos + k] = fitted
                } else if (!raw.isRecycled) {
                    raw.recycle()
                }
            }
            return cache.remove(pos)
        }

        private fun releaseCache() {
            for (v in cache.values) if (!v.isRecycled) v.recycle()
            cache.clear()
        }

        fun release() = releaseCache()
    }

    /** Real per-frame delays read from the GIF file itself. */
    private fun gifFrameTimesMs(file: File, limitMs: Int): List<Int> {
        val b = runCatching { file.readBytes() }.getOrNull() ?: return emptyList()
        val times = ArrayList<Int>()
        var t = 0
        var i = 0
        while (i + 7 < b.size && t < limitMs && times.size < 2000) {
            if (b[i] == 0x21.toByte() && b[i + 1] == 0xF9.toByte() && b[i + 2] == 0x04.toByte() && b[i + 7] == 0.toByte()) {
                val cs = (b[i + 4].toInt() and 0xFF) or ((b[i + 5].toInt() and 0xFF) shl 8)
                val d = if (cs <= 1) 100 else cs * 10
                times += t
                t += d
                i += 8
            } else {
                i++
            }
        }
        return if (times.size >= 2) times else emptyList()
    }

    private fun compositeFrame(
        baseBmp: Bitmap,
        draft: StickerDraft,
        elapsedSec: Float,
        totalCycleSec: Float,
    ): Bitmap {
        val out = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        // Draw transformed media layer
        canvas.save()
        val m = draft.mediaTransform
        canvas.translate(256f + m.offsetX * 512f, 256f + m.offsetY * 512f)
        canvas.rotate(m.rotationDeg)
        canvas.scale(m.scale, m.scale)
        canvas.translate(-baseBmp.width / 2f, -baseBmp.height / 2f)
        canvas.drawBitmap(baseBmp, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        canvas.restore()

        // Draw each text layer with matching TextAnimationEngine evaluation
        for (layer in draft.textLayers) {
            drawTextLayer(canvas, layer, elapsedSec, totalCycleSec)
        }
        return out
    }

    private fun drawTextLayer(
        canvas: Canvas,
        layer: StickerTextLayer,
        elapsedSec: Float,
        totalCycleSec: Float,
    ) {
        if (layer.text.isBlank()) return
        val eval = TextAnimationEngine.evaluate(layer, elapsedSec, totalCycleSec)
        if (eval.alpha <= 0.01f || eval.visibleText.isEmpty()) return

        val typeface = getCachedTypeface(layer.fontId)

        // Scale sp proportionally to 512x512 canvas
        val textSizePx = layer.fontSizeSp * 2.15f
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            this.textSize = textSizePx
            textAlign = Paint.Align.CENTER
            color = (eval.overrideColor?.toArgbInt() ?: layer.colorArgb.toInt())
            alpha = (eval.alpha * 255).roundToInt().coerceIn(0, 255)
            if (eval.blurRadiusPx > 0.5f) {
                maskFilter = BlurMaskFilter(eval.blurRadiusPx, BlurMaskFilter.Blur.NORMAL)
            }
        }

        if (eval.shimmerProgress != null) {
            val p = eval.shimmerProgress
            val baseColor = layer.colorArgb.toInt()
            val x0 = -256f + p * 512f
            fillPaint.shader = LinearGradient(
                x0 - 80f, 0f, x0 + 80f, 0f,
                intArrayOf(baseColor, Color.WHITE, baseColor),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
        }

        val strokePaint = if (layer.strokeWidth > 0.5f) {
            Paint(fillPaint).apply {
                shader = null
                style = Paint.Style.STROKE
                strokeWidth = layer.strokeWidth * 1.4f
                strokeJoin = Paint.Join.ROUND
                color = layer.strokeColorArgb.toInt()
                alpha = (eval.alpha * 255).roundToInt().coerceIn(0, 255)
            }
        } else null

        if (layer.hasShadow) {
            fillPaint.setShadowLayer(
                8f,
                3f,
                3f,
                applyAlphaToColor(layer.shadowColorArgb.toInt(), eval.alpha),
            )
        }

        canvas.save()
        val cx = 256f + (layer.offsetX + eval.offsetXFraction) * 512f
        val cy = 256f + (layer.offsetY + eval.offsetYFraction) * 512f
        canvas.translate(cx, cy)
        canvas.rotate(layer.rotationDeg + eval.rotationDeg)
        canvas.scale(layer.scale * eval.scaleX, layer.scale * eval.scaleY)

        val lines = eval.visibleText.split("\n")
        val lineHeight = textSizePx * 1.15f
        val startY = -((lines.size - 1) * lineHeight) / 2f + textSizePx * 0.35f

        lines.forEachIndexed { lineIdx, line ->
            val y = startY + lineIdx * lineHeight
            if (eval.glitchOffsetPx != 0f) {
                val redPaint = Paint(fillPaint).apply { color = Color.RED; alpha = 170 }
                val cyanPaint = Paint(fillPaint).apply { color = Color.CYAN; alpha = 170 }
                canvas.drawText(line, -eval.glitchOffsetPx, y, redPaint)
                canvas.drawText(line, eval.glitchOffsetPx, y, cyanPaint)
            }

            if (eval.letterWavePhase != null) {
                drawWaveLine(canvas, line, y, eval.letterWavePhase, fillPaint, strokePaint)
            } else {
                strokePaint?.let { canvas.drawText(line, 0f, y, it) }
                canvas.drawText(line, 0f, y, fillPaint)
            }
        }
        canvas.restore()
    }

    private fun drawWaveLine(
        canvas: Canvas,
        line: String,
        baseY: Float,
        phase: Float,
        fillPaint: Paint,
        strokePaint: Paint?,
    ) {
        val totalWidth = fillPaint.measureText(line)
        var xCursor = -totalWidth / 2f
        line.forEachIndexed { idx, ch ->
            val s = ch.toString()
            val w = fillPaint.measureText(s)
            val dy = TextAnimationEngine.evaluateWaveLetterOffsetFraction(phase, idx) * 512f
            val oldAlign = fillPaint.textAlign
            fillPaint.textAlign = Paint.Align.LEFT
            strokePaint?.let {
                it.textAlign = Paint.Align.LEFT
                canvas.drawText(s, xCursor, baseY + dy, it)
            }
            canvas.drawText(s, xCursor, baseY + dy, fillPaint)
            fillPaint.textAlign = oldAlign
            xCursor += w
        }
    }

    private fun androidx.compose.ui.graphics.Color.toArgbInt(): Int {
        return Color.argb(
            (alpha * 255).roundToInt(),
            (red * 255).roundToInt(),
            (green * 255).roundToInt(),
            (blue * 255).roundToInt(),
        )
    }

    private fun applyAlphaToColor(argb: Int, alphaFrac: Float): Int {
        val a = ((Color.alpha(argb)) * alphaFrac).roundToInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(argb), Color.green(argb), Color.blue(argb))
    }

    @Suppress("DEPRECATION")
    private fun extractGifFrames(file: File, maxFrames: Int): Pair<List<Bitmap>, List<Int>> {
        val movie = FileInputStream(file).use { Movie.decodeStream(it) }
        if (movie != null && movie.duration() > 0) {
            val dur = movie.duration().coerceIn(500, AnimatedWebpMuxer.MAX_DURATION_MS)
            val count = maxFrames.coerceIn(8, 100)
            val step = (dur / count).coerceAtLeast(40)
            val frames = mutableListOf<Bitmap>()
            val durs = mutableListOf<Int>()
            var t = 0
            while (t < dur && frames.size < maxFrames) {
                movie.setTime(t)
                val raw = Bitmap.createBitmap(
                    movie.width().coerceAtLeast(1),
                    movie.height().coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888,
                )
                val c = Canvas(raw)
                movie.draw(c, 0f, 0f)
                val fitted = fitAndCenterIn512(raw)
                if (fitted !== raw && !raw.isRecycled) raw.recycle()
                frames += fitted
                durs += step
                t += step
            }
            if (frames.isNotEmpty()) return frames to durs
        }
        val bmp = BitmapFactory.decodeFile(file.absolutePath)?.let { fitAndCenterIn512(it) }
            ?: Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        return listOf(bmp) to listOf(100)
    }

    private fun extractVideoFrames(
        file: File,
        maxFrames: Int,
        maxDurationSec: Float,
        startSec: Float = 0f,
    ): Pair<List<Bitmap>, List<Int>> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val (pw, ph) = runCatching { videoScaleDims(retriever) }.getOrDefault(0 to 0)
            val videoDurMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 3000L
            val startMsL = (startSec * 1000f).toLong().coerceIn(0L, (videoDurMs - 800L).coerceAtLeast(0L))
            val targetMs = min(videoDurMs - startMsL, (maxDurationSec * 1000f).toLong().coerceIn(800L, 10_000L))
            val count = maxFrames.coerceIn(10, 100)
            val stepMs = (targetMs / count).coerceAtLeast(40L)
            val frames = mutableListOf<Bitmap>()
            val durations = mutableListOf<Int>()
            var tMs = 0L
            while (tMs < targetMs && frames.size < count) {
                val frame = retrieverFrame(retriever, (startMsL + tMs).toInt(), pw, ph)
                if (frame != null) {
                    val fitted = fitAndCenterIn512(frame)
                    if (fitted !== frame && !frame.isRecycled) frame.recycle()
                    frames += fitted
                    durations += stepMs.toInt()
                }
                tMs += stepMs
            }
            if (frames.isEmpty()) {
                val fallback = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
                listOf(fallback) to listOf(100)
            } else {
                frames to durations
            }
        } catch (_: Throwable) {
            val fallback = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
            listOf(fallback) to listOf(100)
        } finally {
            runCatching { retriever.release() }
        }
    }

    @Suppress("DEPRECATION")
    private fun probeGifDurationMs(file: File): Int {
        return runCatching {
            FileInputStream(file).use { Movie.decodeStream(it)?.duration() ?: 2000 }
        }.getOrDefault(2000)
    }

    private fun probeVideoDurationMs(file: File): Int {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull() ?: 3000
        } catch (_: Throwable) {
            3000
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun detectMediaKind(mime: String, ext: String, file: File): MediaKind {
        if (mime.contains("gif") || ext == "gif") return MediaKind.GIF
        if (mime.startsWith("video/") || ext in setOf("mp4", "mov", "mkv", "avi", "3gp", "webm", "m4v")) {
            return MediaKind.VIDEO
        }
        val header = ByteArray(12)
        runCatching { file.inputStream().use { it.read(header) } }
        val headStr = String(header, Charsets.US_ASCII)
        if (headStr.startsWith("GIF87a") || headStr.startsWith("GIF89a")) return MediaKind.GIF
        if (headStr.contains("ftyp")) return MediaKind.VIDEO
        return MediaKind.IMAGE
    }

    private fun decodeBitmapFromUri(uri: Uri, maxDim: Int): Bitmap? {
        val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val src = android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
                android.graphics.ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                    decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    if (w > maxDim || h > maxDim) {
                        val scale = maxDim.toFloat() / maxOf(w, h)
                        decoder.setTargetSize((w * scale).roundToInt(), (h * scale).roundToInt())
                    }
                }
            }.getOrNull()
        } else {
            null
        }
        return decoded ?: runCatching {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        }.getOrNull()
    }

    private fun decodeBitmapWithExif(file: File): Bitmap? {
        val decoded = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val src = android.graphics.ImageDecoder.createSource(file)
                android.graphics.ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                    decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }.getOrNull()
        } else {
            null
        }) ?: BitmapFactory.decodeFile(file.absolutePath) ?: return null

        val exif = runCatching { ExifInterface(file.absolutePath) }.getOrNull()
        val orientation = exif?.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        ) ?: ExifInterface.ORIENTATION_NORMAL
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return decoded
        }
        return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    }

    /** Fills the whole 512x512 frame (center crop), like Free Sticker Maker. */
    private fun fitAndCenterIn512(src: Bitmap): Bitmap {
        val size = AnimatedWebpMuxer.STICKER_SIZE
        if (src.width == size && src.height == size && src.config == Bitmap.Config.ARGB_8888) {
            return src
        }
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val w = src.width.coerceAtLeast(1)
        val h = src.height.coerceAtLeast(1)
        val scale = maxOf(size.toFloat() / w, size.toFloat() / h)
        val srcW = (size / scale).roundToInt().coerceIn(1, w)
        val srcH = (size / scale).roundToInt().coerceIn(1, h)
        val left = (w - srcW) / 2
        val top = (h - srcH) / 2
        val srcRect = Rect(left, top, left + srcW, top + srcH)
        val dstRect = Rect(0, 0, size, size)
        canvas.drawBitmap(src, srcRect, dstRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return out
    }

    private fun cropCenterSquare(src: Bitmap, size: Int): Bitmap {
        val side = min(src.width, src.height)
        val x = (src.width - side) / 2
        val y = (src.height - side) / 2
        val cropped = Bitmap.createBitmap(src, x, y, side, side)
        return Bitmap.createScaledBitmap(cropped, size, size, true)
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }
}
