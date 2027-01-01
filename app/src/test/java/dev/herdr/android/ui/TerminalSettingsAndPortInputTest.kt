package dev.herdr.android.ui

import dev.herdr.android.protocol.AttachMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalSettingsAndPortInputTest {

    @Test
    fun sanitizeSshPortDraftAllowsEmptyStripsNonDigitsAndCapsAtFiveDigits() {
        assertEquals("", sanitizeSshPortDraft(""))
        assertEquals("2222", sanitizeSshPortDraft("ab22-22cd"))
        assertEquals("65535", sanitizeSshPortDraft("6553599"))
    }

    @Test
    fun parseValidSshPortOrNullValidatesRange1To65535() {
        assertNull(parseValidSshPortOrNull(""))
        assertNull(parseValidSshPortOrNull("0"))
        assertEquals(1, parseValidSshPortOrNull("1"))
        assertEquals(22, parseValidSshPortOrNull("22"))
        assertEquals(2222, parseValidSshPortOrNull("2222"))
        assertEquals(65535, parseValidSshPortOrNull("65535"))
        assertNull(parseValidSshPortOrNull("65536"))
        assertNull(parseValidSshPortOrNull("99999"))
    }

    @Test
    fun commitSshPortFallsBackTo22OnlyOnEmptyOrOutOfRange() {
        assertEquals(22, commitSshPort(""))
        assertEquals(22, commitSshPort("0"))
        assertEquals(22, commitSshPort("65536"))
        assertEquals(22, commitSshPort("99999"))
        assertEquals(2222, commitSshPort("2222"))
        assertEquals(443, commitSshPort("0443"))
    }

    @Test
    fun observeKeyStripVisibilityHonorsSettingAndAttachMode() {
        assertFalse(initialShowKeyStrip(AttachMode.OBSERVE, autoHideObserveKeyStrip = true))
        assertTrue(initialShowKeyStrip(AttachMode.OBSERVE, autoHideObserveKeyStrip = false))
        assertTrue(initialShowKeyStrip(AttachMode.TAKEOVER, autoHideObserveKeyStrip = true))
        assertTrue(initialShowKeyStrip(AttachMode.TAKEOVER, autoHideObserveKeyStrip = false))
    }

    @Test
    fun rawToolbarAutoHideOnlyAppliesInRawTerminalModeWhenEnabled() {
        assertTrue(shouldAutoHideRawToolbar(readerMode = false, autoHideTerminalTopBar = true))
        assertFalse(shouldAutoHideRawToolbar(readerMode = false, autoHideTerminalTopBar = false))
        assertFalse(shouldAutoHideRawToolbar(readerMode = true, autoHideTerminalTopBar = true))
        assertFalse(shouldAutoHideRawToolbar(readerMode = true, autoHideTerminalTopBar = false))
    }
}
