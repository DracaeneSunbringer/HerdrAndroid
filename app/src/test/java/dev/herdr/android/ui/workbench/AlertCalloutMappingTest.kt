package dev.herdr.android.ui.workbench

import dev.herdr.android.ui.components.AlertCalloutTone
import dev.herdr.android.ui.components.HerdrIcons
import dev.herdr.android.ui.components.resolveAlertCalloutSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlertCalloutMappingTest {

    @Test
    fun resolvesAllFiveAlertCalloutTypes() {
        val caution = resolveAlertCalloutSpec("CAUTION")
        assertEquals(AlertCalloutTone.BLOCKED, caution.tone)
        assertEquals(HerdrIcons.AlertTriangle, caution.icon)
        assertEquals("注意", caution.label)

        val warning = resolveAlertCalloutSpec("WARNING")
        assertEquals(AlertCalloutTone.WORKING, warning.tone)
        assertEquals(HerdrIcons.AlertTriangle, warning.icon)
        assertEquals("警告", warning.label)

        val tip = resolveAlertCalloutSpec("TIP")
        assertEquals(AlertCalloutTone.DONE, tip.tone)
        assertEquals(HerdrIcons.Sparkle, tip.icon)
        assertEquals("提示", tip.label)

        val important = resolveAlertCalloutSpec("IMPORTANT")
        assertEquals(AlertCalloutTone.ACCENT, important.tone)
        assertEquals(HerdrIcons.InfoCircle, important.icon)
        assertEquals("重要", important.label)

        val note = resolveAlertCalloutSpec("NOTE")
        assertEquals(AlertCalloutTone.ACCENT, note.tone)
        assertEquals(HerdrIcons.InfoCircle, note.icon)
        assertEquals("说明", note.label)
    }

    @Test
    fun normalizesCaseAndWhitespace() {
        val lowerTip = resolveAlertCalloutSpec("  tip ")
        assertEquals(AlertCalloutTone.DONE, lowerTip.tone)
        assertEquals(HerdrIcons.Sparkle, lowerTip.icon)
        assertEquals("提示", lowerTip.label)

        val mixedWarning = resolveAlertCalloutSpec("Warning")
        assertEquals(AlertCalloutTone.WORKING, mixedWarning.tone)
        assertEquals(HerdrIcons.AlertTriangle, mixedWarning.icon)
        assertEquals("警告", mixedWarning.label)
    }

    @Test
    fun fallsBackToAccentWithoutHeaderForNullBlankOrUnknown() {
        for (input in listOf(null, "", "   ", "UNKNOWN", "INFO")) {
            val spec = resolveAlertCalloutSpec(input)
            assertEquals(AlertCalloutTone.ACCENT, spec.tone)
            assertNull(spec.icon)
            assertNull(spec.label)
        }
    }
}
