package com.example.media

import android.graphics.Bitmap
import android.os.Build
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

object AnimatedWebpMuxer {

    const val STICKER_SIZE = 512
    const val TRAY_SIZE = 96
    const val MAX_STATIC_BYTES = 100 * 1024
    const val MAX_ANIMATED_BYTES = 500 * 1024
    const val MAX_TRAY_BYTES = 50 * 1024
    const val MAX_DURATION_MS = 10_000
    /** Safety margins below WhatsApp limits (500 KB / 10 s) so a pack is never refused at the border. */
    const val SAFE_ANIMATED_BYTES = 480_000
    const val SAFE_DURATION_MS = 9_500

    fun encodeStaticWebp(
        bitmap: Bitmap,
        maxBytes: Int = MAX_STATIC_BYTES,
    ): ByteArray {
        val scaled = ensureSize(bitmap, STICKER_SIZE)
        val qualities = intArrayOf(90, 78, 65, 50, 35, 22, 12)
        var best = compressSingleWebp(scaled, 90)
        for (q in qualities) {
            val candidate = compressSingleWebp(scaled, q)
            best = candidate
            if (candidate.size <= maxBytes) break
        }
        return best
    }

    fun encodeTrayIconPng(
        bitmap: Bitmap,
        maxBytes: Int = MAX_TRAY_BYTES,
    ): ByteArray {
        val scaled = ensureSize(bitmap, TRAY_SIZE)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
        val png = out.toByteArray()
        if (png.size <= maxBytes) return png

        // Fallback to WebP if PNG somehow exceeds 50 KB
        val qualities = intArrayOf(85, 70, 50, 30)
        var best = compressSingleWebp(scaled, 85)
        for (q in qualities) {
            val candidate = compressSingleWebp(scaled, q)
            best = candidate
            if (candidate.size <= maxBytes) break
        }
        return best
    }

    fun encodeAnimatedWebp(
        frames: List<Bitmap>,
        frameDurationsMs: List<Int>,
        maxBytes: Int = MAX_ANIMATED_BYTES,
    ): ByteArray {
        require(frames.isNotEmpty()) { "Animated WebP requires at least 1 frame" }
        val normalizedFrames = frames.map { ensureSize(it, STICKER_SIZE) }
        val normalizedDurations = clampTotalDuration(
            durations = if (frameDurationsMs.size == normalizedFrames.size) {
                frameDurationsMs.map { it.coerceAtLeast(20) }
            } else {
                List(normalizedFrames.size) { 80 }
            },
            maxTotalMs = MAX_DURATION_MS,
        )

        var currentFrames = normalizedFrames
        var currentDurations = normalizedDurations
        val qualities = intArrayOf(60, 42, 28)

        var bestBytes = muxFrames(currentFrames, currentDurations, qualities.first())
        if (bestBytes.size <= maxBytes) return bestBytes

        // Step 1: reduce quality (max 2 extra passes)
        for (q in qualities.drop(1)) {
            val candidate = muxFrames(currentFrames, currentDurations, q)
            bestBytes = candidate
            if (candidate.size <= maxBytes) return candidate
        }

        // Step 2: thin frames (halve FPS while keeping total duration intact) and retry quality
        while (currentFrames.size > 4 && bestBytes.size > maxBytes) {
            val thinnedFrames = mutableListOf<Bitmap>()
            val thinnedDurations = mutableListOf<Int>()
            var i = 0
            while (i < currentFrames.size) {
                thinnedFrames += currentFrames[i]
                val combinedDur = if (i + 1 < currentDurations.size) {
                    currentDurations[i] + currentDurations[i + 1]
                } else {
                    currentDurations[i]
                }
                thinnedDurations += combinedDur
                i += 2
            }
            currentFrames = thinnedFrames
            currentDurations = thinnedDurations
            val candidate = muxFrames(currentFrames, currentDurations, 25)
            bestBytes = candidate
            if (candidate.size <= maxBytes) return candidate
        }

        return bestBytes
    }

    fun wrapSingleBitmapAsAnimatedWebp(
        bitmap: Bitmap,
        durationMs: Int = 1000,
    ): ByteArray = encodeAnimatedWebp(listOf(bitmap, bitmap), listOf(durationMs / 2, durationMs / 2))

    internal fun clampTotalDuration(durations: List<Int>, maxTotalMs: Int): List<Int> {
        val total = durations.sum()
        if (total <= maxTotalMs || total <= 0) return durations
        val scale = maxTotalMs.toFloat() / total.toFloat()
        return durations.map { (it * scale).toInt().coerceAtLeast(20) }
    }

    class FramePayload(val payload: ByteArray, val nextQualityIndex: Int)

    private val FRAME_QUALITIES = intArrayOf(82, 70, 58, 46, 36, 28, 20, 14, 10)

    /** Encode one frame, picking the best quality that fits the per-frame byte budget. */
    fun encodeFramePayload(bitmap: Bitmap, maxBytes: Int, startIndex: Int = 1): FramePayload {
        val scaled = ensureSize(bitmap, STICKER_SIZE)
        var idx = startIndex.coerceIn(0, FRAME_QUALITIES.lastIndex)
        var payload = extractFrameBitstreamChunks(compressSingleWebp(scaled, FRAME_QUALITIES[idx]))
        while (payload.size > maxBytes && idx < FRAME_QUALITIES.lastIndex) {
            idx++
            payload = extractFrameBitstreamChunks(compressSingleWebp(scaled, FRAME_QUALITIES[idx]))
        }
        val next = if (payload.size < maxBytes * 0.6f) (idx - 1).coerceAtLeast(0) else idx
        return FramePayload(payload, next)
    }

    /**
     * Mux pre-encoded frames and measure the REAL file size; while it exceeds maxBytes,
     * drop every 4th frame (merging its duration into the previous one) and try again.
     */
    fun muxFitted(payloads: List<ByteArray>, durationsMs: List<Int>, maxBytes: Int): ByteArray {
        var p = payloads
        var d = durationsMs
        while (true) {
            // never exceed the safe duration: trim the overshoot from the last frames
            var excess = d.sum() - SAFE_DURATION_MS
            if (excess > 0) {
                val fixed = d.toMutableList()
                var i = fixed.lastIndex
                while (excess > 0 && i >= 0) {
                    val cut = minOf(excess, fixed[i] - 20).coerceAtLeast(0)
                    fixed[i] = fixed[i] - cut
                    excess -= cut
                    i--
                }
                d = fixed
            }
            val bytes = muxPayloads(p, d)
            if (bytes.size <= maxBytes || p.size <= 4) return bytes
            val np = ArrayList<ByteArray>()
            val nd = ArrayList<Int>()
            for (i in p.indices) {
                if (i % 4 == 3 && nd.isNotEmpty()) {
                    nd[nd.lastIndex] = nd.last() + d[i]
                } else {
                    np += p[i]
                    nd += d[i]
                }
            }
            p = np
            d = nd
        }
    }

    internal fun muxFrames(
        frames: List<Bitmap>,
        durationsMs: List<Int>,
        quality: Int,
    ): ByteArray {
        val framePayloads = frames.map { bmp ->
            val singleWebp = compressSingleWebp(bmp, quality)
            extractFrameBitstreamChunks(singleWebp)
        }
        return muxPayloads(framePayloads, durationsMs)
    }

    internal fun muxPayloads(
        framePayloads: List<ByteArray>,
        durationsMs: List<Int>,
    ): ByteArray {
        val body = ByteArrayOutputStream()
        body.write("WEBP".toByteArray(Charsets.US_ASCII))

        // VP8X chunk: flags (ALPH=0x10 if present | ANIM=0x02), 24-bit width-1, 24-bit height-1
        val hasAlphaChunk = framePayloads.any { bytes ->
            bytes.size >= 4 && String(bytes, 0, 4, Charsets.US_ASCII) == "ALPH"
        }
        val vp8x = ByteArray(10)
        vp8x[0] = if (hasAlphaChunk) 0x12 else 0x02
        writeUint24LE(vp8x, 4, STICKER_SIZE - 1)
        writeUint24LE(vp8x, 7, STICKER_SIZE - 1)
        writeChunk(body, "VP8X", vp8x)

        // ANIM chunk: 4-byte BGRA background (0x00000000), 2-byte loop count (0 = infinite)
        val anim = ByteArray(6)
        writeChunk(body, "ANIM", anim)

        // ANMF chunks
        framePayloads.forEachIndexed { index, chunkBytes ->
            val dur = durationsMs.getOrElse(index) { 80 }.coerceIn(10, 10_000)
            val anmfOut = ByteArrayOutputStream(16 + chunkBytes.size)
            val header = ByteArray(16)
            // frameX/2 = 0, frameY/2 = 0
            writeUint24LE(header, 6, STICKER_SIZE - 1)
            writeUint24LE(header, 9, STICKER_SIZE - 1)
            writeUint24LE(header, 12, dur)
            // flags: dispose to background (bit 0 = 1), do not blend (bit 1 = 1) -> 0x03 or dispose=1,blend=0 -> 0x02
            header[15] = 0x03
            anmfOut.write(header)
            anmfOut.write(chunkBytes)
            writeChunk(body, "ANMF", anmfOut.toByteArray())
        }

        val bodyBytes = body.toByteArray()
        val riffOut = ByteArrayOutputStream(8 + bodyBytes.size)
        riffOut.write("RIFF".toByteArray(Charsets.US_ASCII))
        val sizeBuf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(bodyBytes.size).array()
        riffOut.write(sizeBuf)
        riffOut.write(bodyBytes)
        return riffOut.toByteArray()
    }

    @Suppress("DEPRECATION")
    private fun compressSingleWebp(bitmap: Bitmap, quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }
        bitmap.compress(format, quality.coerceIn(1, 100), out)
        return out.toByteArray()
    }

    private fun extractFrameBitstreamChunks(webpBytes: ByteArray): ByteArray {
        if (webpBytes.size < 12) return webpBytes
        val out = ByteArrayOutputStream()
        var pos = 12 // skip RIFF <4> WEBP
        while (pos + 8 <= webpBytes.size) {
            val fourCc = String(webpBytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = ByteBuffer.wrap(webpBytes, pos + 4, 4)
                .order(ByteOrder.LITTLE_ENDIAN).int
            if (chunkSize <= 0) break
            val dataStart = pos + 8
            val paddedSize = chunkSize + (chunkSize and 1)
            if (dataStart + chunkSize > webpBytes.size) break
            if (fourCc == "ALPH" || fourCc == "VP8 " || fourCc == "VP8L") {
                out.write(webpBytes, pos, 8 + chunkSize)
                if ((chunkSize and 1) == 1) out.write(0)
            }
            pos = dataStart + paddedSize
        }
        return out.toByteArray()
    }

    private fun writeChunk(out: ByteArrayOutputStream, fourCc: String, payload: ByteArray) {
        out.write(fourCc.toByteArray(Charsets.US_ASCII))
        out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(payload.size).array())
        out.write(payload)
        if ((payload.size and 1) == 1) {
            out.write(0)
        }
    }

    private fun writeUint24LE(dst: ByteArray, offset: Int, value: Int) {
        dst[offset] = (value and 0xFF).toByte()
        dst[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        dst[offset + 2] = ((value ushr 16) and 0xFF).toByte()
    }

    private fun ensureSize(bitmap: Bitmap, size: Int): Bitmap {
        if (bitmap.width == size && bitmap.height == size && bitmap.config == Bitmap.Config.ARGB_8888) {
            return bitmap
        }
        return Bitmap.createScaledBitmap(bitmap, size, size, true)
            .let { scaled ->
                if (scaled.config == Bitmap.Config.ARGB_8888) scaled
                else scaled.copy(Bitmap.Config.ARGB_8888, false)
            }
    }
}
