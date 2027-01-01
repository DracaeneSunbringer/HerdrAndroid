package dev.herdr.android.ui

import dev.herdr.android.connection.HostPlatform
import dev.herdr.android.protocol.AttachMode

internal const val DEFAULT_SSH_PORT = 22
internal const val MAX_SSH_PORT_DIGITS = 5
internal const val ZEROTIER_NETWORK_ID_LENGTH = 16
internal const val RAW_TOOLBAR_AUTO_HIDE_DELAY_MS = 2600L

internal data class ZeroTierNetworkIdValidation(
    val normalizedDraft: String,
    val errorMessage: String?,
    val committedValue: String?,
)

internal fun parseHostPlatformOrDefault(
    raw: String?,
    fallback: HostPlatform = HostPlatform.WINDOWS,
): HostPlatform {
    val trimmed = raw?.trim().orEmpty()
    return HostPlatform.entries.firstOrNull { it.name == trimmed } ?: fallback
}

internal fun validateZeroTierNetworkIdDraft(raw: String): ZeroTierNetworkIdValidation {
    val normalized = raw.trim().lowercase()
    val hasInvalidChars = normalized.any { it !in '0'..'9' && it !in 'a'..'f' }
    val errorMessage =
        when {
            hasInvalidChars -> "仅支持十六进制字符（0-9、a-f）"
            normalized.length > ZEROTIER_NETWORK_ID_LENGTH -> "Network ID 最多 16 位十六进制字符"
            normalized.isNotEmpty() && normalized.length < ZEROTIER_NETWORK_ID_LENGTH ->
                "请输入完整的 16 位 Network ID"
            else -> null
        }
    val committedValue =
        if (errorMessage == null && (normalized.isEmpty() || normalized.length == ZEROTIER_NETWORK_ID_LENGTH)) {
            normalized
        } else {
            null
        }
    return ZeroTierNetworkIdValidation(
        normalizedDraft = normalized,
        errorMessage = errorMessage,
        committedValue = committedValue,
    )
}

internal fun sanitizeSshPortDraft(raw: String): String = raw.filter { it.isDigit() }.take(MAX_SSH_PORT_DIGITS)

internal fun parseValidSshPortOrNull(draft: String): Int? {
    val parsed = draft.toIntOrNull() ?: return null
    return parsed.takeIf { it in 1..65535 }
}

internal fun commitSshPort(
    draft: String,
    fallback: Int = DEFAULT_SSH_PORT,
): Int = parseValidSshPortOrNull(sanitizeSshPortDraft(draft)) ?: fallback

internal fun initialShowKeyStrip(
    attachMode: AttachMode,
    autoHideObserveKeyStrip: Boolean,
): Boolean =
    when (attachMode) {
        AttachMode.OBSERVE -> !autoHideObserveKeyStrip
        AttachMode.TAKEOVER -> true
    }

internal fun shouldAutoHideRawToolbar(
    readerMode: Boolean,
    autoHideTerminalTopBar: Boolean,
): Boolean = !readerMode && autoHideTerminalTopBar
