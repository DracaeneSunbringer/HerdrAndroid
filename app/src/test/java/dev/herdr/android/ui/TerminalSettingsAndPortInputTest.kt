package dev.herdr.android.ui

import dev.herdr.android.connection.HostPlatform
import dev.herdr.android.protocol.AttachMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalSettingsAndPortInputTest {
    @Test
    fun parseHostPlatformOrDefaultRestoresKnownPlatformsAndFallsBackOnUnknown() {
        assertEquals(HostPlatform.WINDOWS, parseHostPlatformOrDefault("WINDOWS"))
        assertEquals(HostPlatform.UNIX, parseHostPlatformOrDefault("UNIX"))
        assertEquals(HostPlatform.AUTO, parseHostPlatformOrDefault("AUTO"))
        assertEquals(HostPlatform.UNIX, parseHostPlatformOrDefault(" UNIX "))
        assertEquals(HostPlatform.WINDOWS, parseHostPlatformOrDefault(null))
        assertEquals(HostPlatform.WINDOWS, parseHostPlatformOrDefault(""))
        assertEquals(HostPlatform.WINDOWS, parseHostPlatformOrDefault("FREEBSD"))
    }

    @Test
    fun validateZeroTierNetworkIdDraftAllowsEmptyAnd16HexAndBlocksIncompleteOrInvalid() {
        val empty = validateZeroTierNetworkIdDraft("   ")
        assertEquals("", empty.normalizedDraft)
        assertNull(empty.errorMessage)
        assertEquals("", empty.committedValue)

        val partial = validateZeroTierNetworkIdDraft("8056c2e2")
        assertEquals("8056c2e2", partial.normalizedDraft)
        assertEquals("请输入完整的 16 位 Network ID", partial.errorMessage)
        assertNull(partial.committedValue)

        val invalidChars = validateZeroTierNetworkIdDraft("8056c2e2zzzzzzzz")
        assertEquals("8056c2e2zzzzzzzz", invalidChars.normalizedDraft)
        assertEquals("仅支持十六进制字符（0-9、a-f）", invalidChars.errorMessage)
        assertNull(invalidChars.committedValue)

        val tooLong = validateZeroTierNetworkIdDraft("8056c2e21c0000010")
        assertEquals("8056c2e21c0000010", tooLong.normalizedDraft)
        assertEquals("Network ID 最多 16 位十六进制字符", tooLong.errorMessage)
        assertNull(tooLong.committedValue)

        val valid = validateZeroTierNetworkIdDraft(" 8056C2E21C000001 ")
        assertEquals("8056c2e21c000001", valid.normalizedDraft)
        assertNull(valid.errorMessage)
        assertEquals("8056c2e21c000001", valid.committedValue)
    }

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
