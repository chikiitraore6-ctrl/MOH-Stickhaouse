package com.example.model

import androidx.annotation.FontRes
import androidx.annotation.StringRes
import com.example.R
import com.squareup.moshi.JsonClass
import java.util.UUID

object AuthorFormatter {
    const val SUFFIX = "MOH"

    fun extractPrefix(fullAuthor: String): String {
        val trimmed = fullAuthor.trim()
        return when {
            trimmed.endsWith(" $SUFFIX", ignoreCase = true) ->
                trimmed.dropLast(SUFFIX.length + 1).trimEnd()
            trimmed.equals(SUFFIX, ignoreCase = true) -> ""
            else -> trimmed
        }
    }

    fun formatAuthor(prefixInput: String): String {
        val clean = extractPrefix(prefixInput).trim()
        return if (clean.isEmpty()) SUFFIX else "$clean $SUFFIX"
    }
}

enum class StickerFont(
    val id: String,
    val displayName: String,
    @FontRes val fontRes: Int,
    @StringRes val categoryRes: Int,
) {
    PLAYFAIR("playfair", "Playfair", R.font.playfair_display, R.string.font_cat_elegant),
    CINZEL("cinzel", "Cinzel", R.font.cinzel, R.string.font_cat_elegant),
    PACIFICO("pacifico", "Pacifico", R.font.pacifico, R.string.font_cat_script),
    DANCING("dancing", "Dancing Script", R.font.dancing_script, R.string.font_cat_script),
    CAVEAT("caveat", "Caveat", R.font.caveat, R.string.font_cat_handwritten),
    MARKER("marker", "Marker", R.font.permanent_marker, R.string.font_cat_handwritten),
    ANTON("anton", "Anton", R.font.anton, R.string.font_cat_bold),
    BEBAS("bebas", "Bebas Neue", R.font.bebas_neue, R.string.font_cat_bold),
    OSWALD("oswald", "Oswald", R.font.oswald, R.string.font_cat_bold),
    BANGERS("bangers", "Bangers", R.font.bangers, R.string.font_cat_cartoon),
    FREDOKA("fredoka", "Fredoka", R.font.fredoka, R.string.font_cat_cartoon),
    PRESS_START("retro", "Arcade 8-Bit", R.font.press_start_2p, R.string.font_cat_retro),
    ORBITRON("orbitron", "Orbitron", R.font.orbitron, R.string.font_cat_neon),
    MONOTON("monoton", "Monoton Neon", R.font.monoton, R.string.font_cat_neon),
    ;

    companion object {
        fun fromId(id: String): StickerFont = entries.firstOrNull { it.id == id } ?: ANTON
    }
}

enum class AnimationCategory(@StringRes val labelRes: Int) {
    ENTRANCE(R.string.anim_cat_entrance),
    LOOP(R.string.anim_cat_loop),
    EXIT(R.string.anim_cat_exit),
}

enum class TextAnimationType(
    val id: String,
    val category: AnimationCategory?,
    @StringRes val labelRes: Int,
) {
    NONE("none", null, R.string.anim_none),

    // Entrance (12)
    FADE_IN("fade_in", AnimationCategory.ENTRANCE, R.string.anim_fade_in),
    ZOOM_IN("zoom_in", AnimationCategory.ENTRANCE, R.string.anim_zoom_in),
    SLIDE_UP("slide_up", AnimationCategory.ENTRANCE, R.string.anim_slide_up),
    SLIDE_DOWN("slide_down", AnimationCategory.ENTRANCE, R.string.anim_slide_down),
    SLIDE_LEFT("slide_left", AnimationCategory.ENTRANCE, R.string.anim_slide_left),
    SLIDE_RIGHT("slide_right", AnimationCategory.ENTRANCE, R.string.anim_slide_right),
    BOUNCE_IN("bounce_in", AnimationCategory.ENTRANCE, R.string.anim_bounce_in),
    ROTATE_IN("rotate_in", AnimationCategory.ENTRANCE, R.string.anim_rotate_in),
    TYPEWRITER("typewriter", AnimationCategory.ENTRANCE, R.string.anim_typewriter),
    LETTER_BY_LETTER("letter_by_letter", AnimationCategory.ENTRANCE, R.string.anim_letter_by_letter),
    WORD_BY_WORD("word_by_word", AnimationCategory.ENTRANCE, R.string.anim_word_by_word),
    BLUR_TO_SHARP("blur_to_sharp", AnimationCategory.ENTRANCE, R.string.anim_blur_to_sharp),

    // Loop (12)
    PULSE("pulse", AnimationCategory.LOOP, R.string.anim_pulse),
    HEARTBEAT("heartbeat", AnimationCategory.LOOP, R.string.anim_heartbeat),
    FLOAT("float", AnimationCategory.LOOP, R.string.anim_float),
    WAVE("wave", AnimationCategory.LOOP, R.string.anim_wave),
    SWING("swing", AnimationCategory.LOOP, R.string.anim_swing),
    SHAKE("shake", AnimationCategory.LOOP, R.string.anim_shake),
    SPIN("spin", AnimationCategory.LOOP, R.string.anim_spin),
    BLINK("blink", AnimationCategory.LOOP, R.string.anim_blink),
    NEON_FLICKER("neon_flicker", AnimationCategory.LOOP, R.string.anim_neon_flicker),
    RAINBOW("rainbow", AnimationCategory.LOOP, R.string.anim_rainbow),
    SHIMMER("shimmer", AnimationCategory.LOOP, R.string.anim_shimmer),
    GLITCH("glitch", AnimationCategory.LOOP, R.string.anim_glitch),

    // Exit (4)
    FADE_OUT("fade_out", AnimationCategory.EXIT, R.string.anim_fade_out),
    ZOOM_OUT("zoom_out", AnimationCategory.EXIT, R.string.anim_zoom_out),
    SLIDE_OUT("slide_out", AnimationCategory.EXIT, R.string.anim_slide_out),
    LETTER_FADE_OUT("letter_fade_out", AnimationCategory.EXIT, R.string.anim_letter_fade_out),
    ;

    companion object {
        fun forCategory(category: AnimationCategory): List<TextAnimationType> =
            listOf(NONE) + entries.filter { it.category == category }

        fun fromId(id: String): TextAnimationType = entries.firstOrNull { it.id == id } ?: NONE
    }
}

@JsonClass(generateAdapter = true)
data class AnimationSpec(
    val typeId: String = TextAnimationType.NONE.id,
    val speed: Float = 1.0f,
    val durationSec: Float = 1.0f,
    val delaySec: Float = 0.0f,
    val loopEnabled: Boolean = true,
) {
    val type: TextAnimationType
        get() = TextAnimationType.fromId(typeId)
}

@JsonClass(generateAdapter = true)
data class StickerTextLayer(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "MOH",
    val fontId: String = StickerFont.ANTON.id,
    val colorArgb: Long = 0xFFFFFFFF,
    val strokeColorArgb: Long = 0xFF0A0A0C,
    val strokeWidth: Float = 8f,
    val hasShadow: Boolean = true,
    val shadowColorArgb: Long = 0xFFB8202F,
    val offsetX: Float = 0f,
    val offsetY: Float = 0.25f,
    val scale: Float = 1.0f,
    val rotationDeg: Float = 0f,
    val fontSizeSp: Float = 44f,
    val entranceAnim: AnimationSpec = AnimationSpec(),
    val loopAnim: AnimationSpec = AnimationSpec(),
    val exitAnim: AnimationSpec = AnimationSpec(delaySec = 2.0f),
) {
    val hasAnyAnimation: Boolean
        get() = entranceAnim.type != TextAnimationType.NONE ||
            (loopAnim.type != TextAnimationType.NONE && loopAnim.loopEnabled) ||
            exitAnim.type != TextAnimationType.NONE
}

enum class MediaKind {
    IMAGE,
    GIF,
    VIDEO,
}

@JsonClass(generateAdapter = true)
data class StickerTransform(
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
)

@JsonClass(generateAdapter = true)
data class StickerDraft(
    val mediaTransform: StickerTransform = StickerTransform(),
    val textLayers: List<StickerTextLayer> = emptyList(),
    val trimDurationSec: Float = 3.0f,
    val trimStartSec: Float = 0f,
    val sourceDurationMs: Long = 0L,
) {
    fun hasAnimatedText(): Boolean = textLayers.any { it.hasAnyAnimation }
}

data class StickerItem(
    val id: String,
    val packId: String,
    val slotIndex: Int,
    val mediaKind: MediaKind,
    val sourceFileName: String,
    val renderedWebpName: String,
    val fileSizeBytes: Long,
    val isAnimated: Boolean,
    val durationMs: Int,
    val emojis: List<String>,
    val draft: StickerDraft,
)

data class StickerPack(
    val id: String,
    val name: String,
    val author: String,
    val trayIconName: String,
    val createdAt: Long,
    val updatedAt: Long,
    val stickers: List<StickerItem>,
) {
    val isReadyForWhatsApp: Boolean
        get() = stickers.size >= 3

    val isAnimatedPack: Boolean
        get() = stickers.any { it.isAnimated }
}
