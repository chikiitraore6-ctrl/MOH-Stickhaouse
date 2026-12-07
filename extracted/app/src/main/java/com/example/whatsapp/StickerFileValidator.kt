package com.example.whatsapp

/** Mirrors the checks of WhatsApp's official sample validator, so problems are caught before WhatsApp refuses the pack. */
object StickerFileValidator {
    private const val STATIC_MAX_BYTES = 100 * 1024
    private const val ANIMATED_MAX_BYTES = 500 * 1024

    fun problems(bytes: ByteArray, animatedPack: Boolean): List<String> {
        val out = ArrayList<String>()
        if (bytes.size < 12 ||
            String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF" ||
            String(bytes, 8, 4, Charsets.US_ASCII) != "WEBP"
        ) {
            out += "fichier WebP invalide"
            return out
        }
        val limit = if (animatedPack) ANIMATED_MAX_BYTES else STATIC_MAX_BYTES
        if (bytes.size > limit) {
            out += "fichier trop lourd (${bytes.size / 1024} Ko, maximum ${limit / 1024} Ko)"
        }
        var pos = 12
        var hasAnim = false
        var frames = 0
        var totalMs = 0L
        var minFrameMs = Int.MAX_VALUE
        var w = 0
        var h = 0
        while (pos + 8 <= bytes.size) {
            val cc = String(bytes, pos, 4, Charsets.US_ASCII)
            val size = le32(bytes, pos + 4)
            if (size < 0 || pos + 8 + size > bytes.size) {
                out += "structure WebP corrompue"
                break
            }
            when (cc) {
                "VP8X" -> if (size >= 10) {
                    w = le24(bytes, pos + 12) + 1
                    h = le24(bytes, pos + 15) + 1
                }
                "ANIM" -> hasAnim = true
                "ANMF" -> if (size >= 16) {
                    val d = le24(bytes, pos + 8 + 12)
                    frames++
                    totalMs += d
                    if (d < minFrameMs) minFrameMs = d
                }
            }
            pos += 8 + size + (size and 1)
        }
        if (w != 0 && (w != 512 || h != 512)) {
            out += "dimensions ${w}x$h au lieu de 512x512"
        }
        if (animatedPack) {
            if (!hasAnim || frames < 2) out += "le sticker n'est pas animé"
            if (totalMs > 10_000L) out += "animation trop longue (${totalMs} ms, maximum 10000 ms)"
            if (frames > 0 && minFrameMs < 8) out += "image d'animation trop courte (${minFrameMs} ms, minimum 8 ms)"
        } else if (hasAnim) {
            out += "sticker animé dans un pack statique"
        }
        return out
    }

    private fun le32(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or
            ((b[o + 1].toInt() and 0xFF) shl 8) or
            ((b[o + 2].toInt() and 0xFF) shl 16) or
            ((b[o + 3].toInt() and 0xFF) shl 24)

    private fun le24(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or
            ((b[o + 1].toInt() and 0xFF) shl 8) or
            ((b[o + 2].toInt() and 0xFF) shl 16)
}
