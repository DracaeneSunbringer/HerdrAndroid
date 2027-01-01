package dev.herdr.android.ui.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HerdrMotionTest {
    @Test
    fun sanitizeAnimatorDurationScaleHandlesValidAndInvalidValues() {
        assertEquals(0f, sanitizeAnimatorDurationScale(0f), 0.0001f)
        assertEquals(0.5f, sanitizeAnimatorDurationScale(0.5f), 0.0001f)
        assertEquals(1f, sanitizeAnimatorDurationScale(1f), 0.0001f)
        assertEquals(2f, sanitizeAnimatorDurationScale(2f), 0.0001f)

        // Negative finite values remain finite (treated as <= 0f reduced motion);
        // NaN and infinite values fall back to default 1f.
        assertEquals(-1f, sanitizeAnimatorDurationScale(-1f), 0.0001f)
        assertEquals(1f, sanitizeAnimatorDurationScale(Float.NaN), 0.0001f)
        assertEquals(1f, sanitizeAnimatorDurationScale(Float.POSITIVE_INFINITY), 0.0001f)
        assertEquals(1f, sanitizeAnimatorDurationScale(Float.NEGATIVE_INFINITY), 0.0001f)
    }

    @Test
    fun isReducedMotionEnabledWhenScaleIsZeroOrNegative() {
        assertTrue(isReducedMotionEnabled(0f))
        assertTrue(isReducedMotionEnabled(-1f))
        assertFalse(isReducedMotionEnabled(0.5f))
        assertFalse(isReducedMotionEnabled(1f))
        assertFalse(isReducedMotionEnabled(Float.NaN))
        assertFalse(isReducedMotionEnabled(Float.POSITIVE_INFINITY))
    }

    @Test
    fun shouldPulseDisablesAnimationUnderReducedMotion() {
        assertTrue(HerdrMotion.shouldPulse(pulsing = true, reducedMotion = false))
        assertFalse(HerdrMotion.shouldPulse(pulsing = true, reducedMotion = true))
        assertFalse(HerdrMotion.shouldPulse(pulsing = false, reducedMotion = false))
        assertFalse(HerdrMotion.shouldPulse(pulsing = false, reducedMotion = true))
    }

    @Test
    fun asymmetricDurationsExitFasterThanEnter() {
        assertTrue(
            "Expand exit (${HerdrMotion.EXPAND_EXIT_DURATION_MS}ms) should be shorter than " +
                "enter (${HerdrMotion.EXPAND_ENTER_DURATION_MS}ms)",
            HerdrMotion.EXPAND_EXIT_DURATION_MS < HerdrMotion.EXPAND_ENTER_DURATION_MS,
        )
        assertTrue(
            "Floating exit (${HerdrMotion.FLOATING_EXIT_DURATION_MS}ms) should be shorter than " +
                "enter (${HerdrMotion.FLOATING_ENTER_DURATION_MS}ms)",
            HerdrMotion.FLOATING_EXIT_DURATION_MS < HerdrMotion.FLOATING_ENTER_DURATION_MS,
        )
    }

    @Test
    fun transitionsReturnNoneWhenReducedMotionEnabled() {
        assertEquals(EnterTransition.None, HerdrMotion.expandEnter(reducedMotion = true))
        assertEquals(ExitTransition.None, HerdrMotion.expandExit(reducedMotion = true))
        assertEquals(EnterTransition.None, HerdrMotion.floatingEnter(reducedMotion = true))
        assertEquals(ExitTransition.None, HerdrMotion.floatingExit(reducedMotion = true))

        assertNotEquals(EnterTransition.None, HerdrMotion.expandEnter(reducedMotion = false))
        assertNotEquals(ExitTransition.None, HerdrMotion.expandExit(reducedMotion = false))
        assertNotEquals(EnterTransition.None, HerdrMotion.floatingEnter(reducedMotion = false))
        assertNotEquals(ExitTransition.None, HerdrMotion.floatingExit(reducedMotion = false))
    }
}
