package dev.herdr.android.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HerdrThemeContrastTest {

    @Test
    fun colorLuminanceUsesSrgbLinearization() {
        assertEquals(0f, colorLuminance(Color(0xFF000000)), 0.0001f)
        assertEquals(1f, colorLuminance(Color(0xFFFFFFFF)), 0.0001f)
        // Mid-gray #808080 has sRGB linearized luminance ~0.2159 (linear formula would wrongly give ~0.502).
        val midGray = colorLuminance(Color(0xFF808080))
        assertEquals(0.2159f, midGray, 0.002f)
        // Pure green #00FF00 has WCAG relative luminance 0.7152.
        assertEquals(0.7152f, colorLuminance(Color(0xFF00FF00)), 0.001f)
    }

    @Test
    fun contrastOnColorPicksHigherWcagRatioForMidLuminanceAccents() {
        val darkInk = Color(0xFF09090B)
        val midToneColors = listOf(
            "emerald #059669" to Color(0xFF059669),
            "green #16A34A" to Color(0xFF16A34A),
            "blue #3B82F6" to Color(0xFF3B82F6),
            "orange #EA580C" to Color(0xFFEA580C)
        )
        midToneColors.forEach { (name, bg) ->
            val on = contrastOnColor(bg)
            val ratio = contrastRatio(on, bg)
            assertEquals("Expected dark ink on $name", darkInk, on)
            assertTrue("Expected >= 5.27:1 for $name, got $ratio", ratio >= 5.27f)
        }
    }

    @Test
    fun allSixPresetsMeetWcagAaTextAndNonTextContrast() {
        HerdrThemePreset.entries.forEach { preset ->
            val p = preset.palette(HerdrThemeTriad())
            assertPaletteMeetsWcagAa("Preset ${preset.id}", p)
        }
    }

    @Test
    fun representativeCustomTriadsMeetWcagAaTextAndNonTextContrast() {
        val customCases = listOf(
            "custom dark forest" to (HerdrThemePreset.LINEAR_OBSIDIAN to HerdrThemeTriad(canvasHex = "#161B1E", accentHex = "#34D399", secondaryHex = "#38BDF8")),
            "custom warm charcoal" to (HerdrThemePreset.CATPPUCCIN_MOCHA to HerdrThemeTriad(canvasHex = "#1C1917", accentHex = "#FB923C", secondaryHex = "#E5B266")),
            "custom cool mist light" to (HerdrThemePreset.ALABASTER_LIGHT to HerdrThemeTriad(canvasHex = "#EEF2F6", accentHex = "#1D4ED8", secondaryHex = "#166534")),
            "custom mint paper light" to (HerdrThemePreset.SOLARIZED_WARM to HerdrThemeTriad(canvasHex = "#EDF3EE", accentHex = "#0D665F", secondaryHex = "#166534"))
        )
        customCases.forEach { (label, pair) ->
            val (preset, triad) = pair
            val p = preset.palette(triad)
            assertPaletteMeetsWcagAa(label, p)
        }
    }

    @Test
    fun lightThemeDiffGreenOnSubtleSurfaceMeetsWcagAa() {
        val diffGreen = Color(0xFF166534)
        val diffGreenSubtle = Color(0xFFDCFCE7)
        val ratio = contrastRatio(diffGreen, diffGreenSubtle)
        assertTrue("Light diffGreen on #DCFCE7 should be >= 4.5:1, got $ratio", ratio >= 4.5f)
    }

    private fun assertPaletteMeetsWcagAa(label: String, p: HerdrColorPalette) {
        val textPairs = listOf(
            "foreground/canvas" to (p.foreground to p.canvas),
            "foreground/surface" to (p.foreground to p.surface),
            "foreground/raised" to (p.foreground to p.raised),
            "muted/canvas" to (p.muted to p.canvas),
            "muted/surface" to (p.muted to p.surface),
            "muted/raised" to (p.muted to p.raised),
            "dim/canvas" to (p.dim to p.canvas),
            "dim/surface" to (p.dim to p.surface),
            "dim/raised" to (p.dim to p.raised),
            "accent/canvas" to (p.accent to p.canvas),
            "accent/surface" to (p.accent to p.surface),
            "accent/raised" to (p.accent to p.raised),
            "accent/accentSubtle" to (p.accent to p.accentSubtle),
            "onAccent/accent" to (p.onAccent to p.accent),
            "working/canvas" to (p.working to p.canvas),
            "working/surface" to (p.working to p.surface),
            "working/workingSubtle" to (p.working to p.workingSubtle),
            "blocked/canvas" to (p.blocked to p.canvas),
            "blocked/surface" to (p.blocked to p.surface),
            "blocked/blockedSubtle" to (p.blocked to p.blockedSubtle),
            "onBlocked/blocked" to (p.onBlocked to p.blocked),
            "done/canvas" to (p.done to p.canvas),
            "done/surface" to (p.done to p.surface),
            "done/doneSubtle" to (p.done to p.doneSubtle),
            "onDone/done" to (contrastOnColor(p.done) to p.done)
        )
        textPairs.forEach { (pairName, colors) ->
            val ratio = contrastRatio(colors.first, colors.second)
            assertTrue(
                "$label: $pairName contrast ${"%.2f".format(ratio)} < 4.50",
                ratio >= 4.5f
            )
        }

        val borderPairs = listOf(
            "border/canvas" to (p.border to p.canvas),
            "border/surface" to (p.border to p.surface),
            "inputBorder/canvas" to (p.inputBorder to p.canvas),
            "inputBorder/surface" to (p.inputBorder to p.surface),
            "inputBorder/raised" to (p.inputBorder to p.raised)
        )
        borderPairs.forEach { (pairName, colors) ->
            val ratio = contrastRatio(colors.first, colors.second)
            assertTrue(
                "$label: $pairName non-text contrast ${"%.2f".format(ratio)} < 3.00",
                ratio >= 3.0f
            )
        }
    }
}
