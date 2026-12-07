package com.example

import com.example.media.AnimatedWebpMuxer
import com.example.model.AnimationCategory
import com.example.model.AnimationSpec
import com.example.model.AuthorFormatter
import com.example.model.StickerDraft
import com.example.model.StickerTextLayer
import com.example.model.TextAnimationEngine
import com.example.model.TextAnimationType
import com.example.ui.viewmodel.EditorHistoryStack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun authorFormatter_appendsMohSuffixCorrectly() {
        assertEquals("Karim MOH", AuthorFormatter.formatAuthor("Karim"))
        assertEquals("Karim MOH", AuthorFormatter.formatAuthor("Karim MOH"))
        assertEquals("Karim MOH", AuthorFormatter.formatAuthor("  Karim moh  "))
        assertEquals("Karim", AuthorFormatter.extractPrefix("Karim MOH"))
    }

    @Test
    fun undoRedoHistory_supportsMoreThan30Actions() {
        val stack = EditorHistoryStack<StickerDraft>(maxHistory = 60)
        var current = StickerDraft()
        repeat(40) { step ->
            val next = current.copy(
                mediaTransform = current.mediaTransform.copy(offsetX = (step + 1) * 0.01f),
            )
            stack.pushState(current)
            current = next
        }
        assertTrue(stack.canUndo)
        assertFalse(stack.canRedo)
        assertEquals(40, stack.undoCount)

        repeat(35) {
            current = stack.undo(current)!!
        }
        assertTrue(stack.canUndo)
        assertTrue(stack.canRedo)

        repeat(10) {
            current = stack.redo(current)!!
        }
        assertTrue(stack.canUndo)
        assertTrue(stack.canRedo)
    }

    @Test
    fun animations_haveAtLeast20TypesAndCombineProperly() {
        val allTypes = TextAnimationType.entries.filter { it != TextAnimationType.NONE }
        assertTrue("Expected >= 20 animations, got ${allTypes.size}", allTypes.size >= 20)
        assertTrue(TextAnimationType.forCategory(AnimationCategory.ENTRANCE).size > 10)
        assertTrue(TextAnimationType.forCategory(AnimationCategory.LOOP).size > 10)
        assertTrue(TextAnimationType.forCategory(AnimationCategory.EXIT).size > 3)

        val combined = StickerTextLayer(
            text = "MOH STIK",
            entranceAnim = AnimationSpec(typeId = TextAnimationType.BOUNCE_IN.id, durationSec = 0.8f),
            loopAnim = AnimationSpec(typeId = TextAnimationType.PULSE.id, durationSec = 1.0f, loopEnabled = true),
            exitAnim = AnimationSpec(typeId = TextAnimationType.FADE_OUT.id, durationSec = 0.5f, delaySec = 2.5f),
        )
        val frameMid = TextAnimationEngine.evaluate(combined, elapsedSec = 1.4f, totalCycleSec = 3.2f)
        assertTrue(frameMid.alpha > 0.5f)
        assertEquals("MOH STIK", frameMid.visibleText)
    }

    @Test
    fun clampDuration_respectsWhatsApp10SecondLimit() {
        val longDurations = List(100) { 200 } // 20s total
        val clamped = AnimatedWebpMuxer.clampTotalDuration(longDurations, AnimatedWebpMuxer.MAX_DURATION_MS)
        assertTrue(clamped.sum() <= AnimatedWebpMuxer.MAX_DURATION_MS)
    }

    @Test
    fun waveAnimation_movesLettersSequentiallyUpAndDown() {
        val layer = StickerTextLayer(
            text = "VAGUE",
            loopAnim = AnimationSpec(typeId = TextAnimationType.WAVE.id, durationSec = 1.0f),
        )
        val eval = TextAnimationEngine.evaluate(layer, elapsedSec = 0.25f)
        val phase = eval.letterWavePhase!!
        val offsets = (0..4).map { idx ->
            TextAnimationEngine.evaluateWaveLetterOffsetFraction(phase, idx)
        }
        // Adjacent letters have distinct vertical positions (rising & falling sequentially)
        assertTrue(offsets.toSet().size >= 4)
        assertTrue(offsets.any { it < 0f } && offsets.any { it > 0f })
    }
}
