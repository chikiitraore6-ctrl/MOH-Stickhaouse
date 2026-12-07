package com.example.model

import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

data class EvaluatedTextFrame(
    val visibleText: String,
    val alpha: Float,
    val scaleX: Float,
    val scaleY: Float,
    val offsetXFraction: Float,
    val offsetYFraction: Float,
    val rotationDeg: Float,
    val blurRadiusPx: Float,
    val overrideColor: Color?,
    val shimmerProgress: Float?,
    val glitchOffsetPx: Float,
    val letterWavePhase: Float?,
)

object TextAnimationEngine {

    fun evaluate(
        layer: StickerTextLayer,
        elapsedSec: Float,
        totalCycleSec: Float = 3.2f,
    ): EvaluatedTextFrame {
        val text = layer.text
        var visibleText = text
        var alpha = 1f
        var scaleX = 1f
        var scaleY = 1f
        var offsetX = 0f
        var offsetY = 0f
        var rotation = 0f
        var blurPx = 0f
        var overrideColor: Color? = null
        var shimmerProgress: Float? = null
        var glitchOffsetPx = 0f
        var letterWavePhase: Float? = null

        val cycleTime = if (totalCycleSec > 0.1f) elapsedSec % totalCycleSec else elapsedSec

        // 1. Entrance animation
        val ent = layer.entranceAnim
        if (ent.type != TextAnimationType.NONE) {
            val dur = (ent.durationSec / ent.speed.coerceAtLeast(0.25f)).coerceAtLeast(0.15f)
            val rawT = ((cycleTime - ent.delaySec) / dur).coerceIn(0f, 1f)
            when (ent.type) {
                TextAnimationType.FADE_IN -> {
                    alpha *= rawT
                }
                TextAnimationType.ZOOM_IN -> {
                    val s = easeOutCubic(rawT)
                    scaleX *= s
                    scaleY *= s
                    alpha *= rawT.coerceIn(0f, 1f)
                }
                TextAnimationType.SLIDE_UP -> {
                    offsetY += (1f - easeOutCubic(rawT)) * 0.35f
                    alpha *= rawT
                }
                TextAnimationType.SLIDE_DOWN -> {
                    offsetY -= (1f - easeOutCubic(rawT)) * 0.35f
                    alpha *= rawT
                }
                TextAnimationType.SLIDE_LEFT -> {
                    offsetX += (1f - easeOutCubic(rawT)) * 0.45f
                    alpha *= rawT
                }
                TextAnimationType.SLIDE_RIGHT -> {
                    offsetX -= (1f - easeOutCubic(rawT)) * 0.45f
                    alpha *= rawT
                }
                TextAnimationType.BOUNCE_IN -> {
                    val b = easeOutBounce(rawT)
                    scaleX *= b
                    scaleY *= b
                    alpha *= (rawT * 3f).coerceAtMost(1f)
                }
                TextAnimationType.ROTATE_IN -> {
                    val e = easeOutCubic(rawT)
                    rotation -= (1f - e) * 180f
                    scaleX *= e
                    scaleY *= e
                    alpha *= rawT
                }
                TextAnimationType.TYPEWRITER,
                TextAnimationType.LETTER_BY_LETTER -> {
                    val count = ((text.length) * rawT).toInt().coerceIn(0, text.length)
                    visibleText = if (rawT >= 0.99f) text else text.take(count)
                }
                TextAnimationType.WORD_BY_WORD -> {
                    val words = text.split(" ")
                    val count = (words.size * rawT).toInt().coerceIn(0, words.size)
                    visibleText = if (rawT >= 0.99f) text else words.take(count).joinToString(" ")
                }
                TextAnimationType.BLUR_TO_SHARP -> {
                    blurPx = (1f - easeOutCubic(rawT)) * 18f
                    alpha *= (0.25f + 0.75f * rawT)
                }
                else -> Unit
            }
        }

        // 2. Loop animation
        val loop = layer.loopAnim
        if (loop.type != TextAnimationType.NONE && loop.loopEnabled) {
            val speed = loop.speed.coerceAtLeast(0.25f)
            val loopT = ((elapsedSec - loop.delaySec).coerceAtLeast(0f)) * speed
            val dur = loop.durationSec.coerceAtLeast(0.25f)
            val phase = (loopT / dur) * 2f * PI.toFloat()

            when (loop.type) {
                TextAnimationType.PULSE -> {
                    val s = 1f + 0.14f * sin(phase)
                    scaleX *= s
                    scaleY *= s
                }
                TextAnimationType.HEARTBEAT -> {
                    val u = (loopT % dur) / dur
                    val beat = when {
                        u < 0.14f -> 1f + 0.24f * sin(u / 0.14f * PI.toFloat())
                        u in 0.20f..0.34f -> 1f + 0.16f * sin((u - 0.20f) / 0.14f * PI.toFloat())
                        else -> 1f
                    }
                    scaleX *= beat
                    scaleY *= beat
                }
                TextAnimationType.FLOAT -> {
                    offsetY += 0.045f * sin(phase)
                }
                TextAnimationType.WAVE -> {
                    letterWavePhase = phase
                    offsetY += 0.02f * sin(phase)
                }
                TextAnimationType.SWING -> {
                    rotation += 14f * sin(phase)
                }
                TextAnimationType.SHAKE -> {
                    offsetX += 0.028f * sin(phase * 4f)
                    rotation += 4f * cos(phase * 4f)
                }
                TextAnimationType.SPIN -> {
                    rotation += ((loopT / dur) * 360f) % 360f
                }
                TextAnimationType.BLINK -> {
                    alpha *= if (sin(phase) >= 0f) 1f else 0.18f
                }
                TextAnimationType.NEON_FLICKER -> {
                    val flick = abs(sin(phase * 3.1f) * cos(phase * 1.7f))
                    alpha *= if (flick < 0.22f) 0.3f else 1f
                }
                TextAnimationType.RAINBOW -> {
                    val hue = ((loopT / dur) * 360f) % 360f
                    overrideColor = Color.hsv(hue, 0.92f, 1f)
                }
                TextAnimationType.SHIMMER -> {
                    shimmerProgress = (loopT % dur) / dur
                }
                TextAnimationType.GLITCH -> {
                    val burst = sin(phase * 3.7f)
                    if (abs(burst) > 0.72f) {
                        glitchOffsetPx = burst * 10f
                        offsetX += burst * 0.018f
                    }
                }
                else -> Unit
            }
        }

        // 3. Exit animation
        val exit = layer.exitAnim
        if (exit.type != TextAnimationType.NONE) {
            val dur = (exit.durationSec / exit.speed.coerceAtLeast(0.25f)).coerceAtLeast(0.15f)
            val exitStart = (totalCycleSec - dur).coerceAtLeast(exit.delaySec)
            if (cycleTime >= exitStart) {
                val rawT = ((cycleTime - exitStart) / dur).coerceIn(0f, 1f)
                when (exit.type) {
                    TextAnimationType.FADE_OUT -> {
                        alpha *= (1f - rawT)
                    }
                    TextAnimationType.ZOOM_OUT -> {
                        val s = 1f - easeInCubic(rawT)
                        scaleX *= s.coerceAtLeast(0.01f)
                        scaleY *= s.coerceAtLeast(0.01f)
                        alpha *= (1f - rawT)
                    }
                    TextAnimationType.SLIDE_OUT -> {
                        offsetX += easeInCubic(rawT) * 0.55f
                        alpha *= (1f - rawT)
                    }
                    TextAnimationType.LETTER_FADE_OUT -> {
                        val keep = (visibleText.length * (1f - rawT)).toInt().coerceIn(0, visibleText.length)
                        visibleText = visibleText.take(keep)
                    }
                    else -> Unit
                }
            }
        }

        return EvaluatedTextFrame(
            visibleText = visibleText,
            alpha = alpha.coerceIn(0f, 1f),
            scaleX = scaleX.coerceAtLeast(0.01f),
            scaleY = scaleY.coerceAtLeast(0.01f),
            offsetXFraction = offsetX,
            offsetYFraction = offsetY,
            rotationDeg = rotation,
            blurRadiusPx = blurPx,
            overrideColor = overrideColor,
            shimmerProgress = shimmerProgress,
            glitchOffsetPx = glitchOffsetPx,
            letterWavePhase = letterWavePhase,
        )
    }

    /**
     * Sequential ocean-wave vertical offset (fraction of sticker canvas height) per character index.
     * Negative phase step moves the wave crest smoothly from left to right across letters.
     */
    fun evaluateWaveLetterOffsetFraction(phase: Float, charIndex: Int): Float =
        -0.045f * sin(phase - charIndex * 0.72f)

    private fun easeOutCubic(t: Float): Float {
        val inv = 1f - t.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }

    private fun easeInCubic(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * c
    }

    private fun easeOutBounce(t: Float): Float {
        var x = t.coerceIn(0f, 1f)
        val n1 = 7.5625f
        val d1 = 2.75f
        return when {
            x < 1f / d1 -> n1 * x * x
            x < 2f / d1 -> {
                x -= 1.5f / d1
                n1 * x * x + 0.75f
            }
            x < 2.5f / d1 -> {
                x -= 2.25f / d1
                n1 * x * x + 0.9375f
            }
            else -> {
                x -= 2.625f / d1
                n1 * x * x + 0.984375f
            }
        }
    }
}
