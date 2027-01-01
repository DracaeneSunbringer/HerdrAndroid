package dev.herdr.android.ui

import dev.herdr.android.protocol.AttachMode

internal const val DEFAULT_SSH_PORT = 22
internal const val MAX_SSH_PORT_DIGITS = 5
internal const val RAW_TOOLBAR_AUTO_HIDE_DELAY_MS = 2600L

internal fun sanitizeSshPortDraft(raw: String): String =
    raw.filter { it.isDigit() }.take(MAX_SSH_PORT_DIGITS)

internal fun parseValidSshPortOrNull(draft: String): Int? {
    val parsed = draft.toIntOrNull() ?: return null
    return parsed.takeIf { it in 1..65535 }
}

internal fun commitSshPort(draft: String, fallback: Int = DEFAULT_SSH_PORT): Int =
    parseValidSshPortOrNull(sanitizeSshPortDraft(draft)) ?: fallback

internal fun initialShowKeyStrip(
    attachMode: AttachMode,
    autoHideObserveKeyStrip: Boolean
): Boolean = when (attachMode) {
    AttachMode.OBSERVE -> !autoHideObserveKeyStrip
    AttachMode.TAKEOVER -> true
}

internal fun shouldAutoHideRawToolbar(
    readerMode: Boolean,
    autoHideTerminalTopBar: Boolean
): Boolean = !readerMode && autoHideTerminalTopBar
