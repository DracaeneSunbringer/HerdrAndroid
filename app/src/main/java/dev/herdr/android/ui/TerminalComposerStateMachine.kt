package dev.herdr.android.ui

import java.util.UUID

sealed interface ComposerSendStatus {
    data object Idle : ComposerSendStatus
    data object Sending : ComposerSendStatus
    data object Sent : ComposerSendStatus
    data class Failed(val message: String) : ComposerSendStatus
}

enum class QueuedItemDeliveryState {
    PENDING,
    SENDING,
    FAILED
}

data class TerminalComposerState(
    val draftText: String = "",
    val draftRevision: Long = 0L,
    val stagedAttachments: List<StagedImageAttachment> = emptyList(),
    val queuedPrompts: List<QueuedPromptItem> = emptyList(),
    val sendStatus: ComposerSendStatus = ComposerSendStatus.Idle,
    val inFlightQueuedItemId: String? = null,
    val lastConfirmedReceipt: DispatchedReceipt? = null
) {
    val isBusySending: Boolean
        get() = sendStatus is ComposerSendStatus.Sending || inFlightQueuedItemId != null
}

/**
 * Pure transactional state reducer for per-terminal composer drafts, staged attachments,
 * prompt queues, in-flight sends, and confirmed delivery receipts.
 */
object TerminalComposerReducer {

    private fun stateOf(
        states: Map<String, TerminalComposerState>,
        address: String
    ): TerminalComposerState = states[address] ?: TerminalComposerState()

    private fun putState(
        states: Map<String, TerminalComposerState>,
        address: String,
        next: TerminalComposerState
    ): Map<String, TerminalComposerState> = states + (address to next)

    fun updateUserDraft(
        states: Map<String, TerminalComposerState>,
        address: String,
        draft: String
    ): Map<String, TerminalComposerState> {
        val current = stateOf(states, address)
        if (current.draftText == draft) return states
        val nextStatus = if (current.sendStatus is ComposerSendStatus.Failed || current.sendStatus is ComposerSendStatus.Sent) {
            ComposerSendStatus.Idle
        } else {
            current.sendStatus
        }
        return putState(states, address, current.copy(draftText = draft, sendStatus = nextStatus))
    }

    fun setProgrammaticDraft(
        states: Map<String, TerminalComposerState>,
        address: String,
        draft: String
    ): Map<String, TerminalComposerState> {
        val current = stateOf(states, address)
        return putState(
            states,
            address,
            current.copy(
                draftText = draft,
                draftRevision = current.draftRevision + 1L
            )
        )
    }

    fun updateAttachments(
        states: Map<String, TerminalComposerState>,
        address: String,
        transform: (List<StagedImageAttachment>) -> List<StagedImageAttachment>
    ): Map<String, TerminalComposerState> {
        val current = stateOf(states, address)
        val updated = transform(current.stagedAttachments)
        if (updated == current.stagedAttachments) return states
        return putState(states, address, current.copy(stagedAttachments = updated))
    }

    fun enqueueFromComposer(
        states: Map<String, TerminalComposerState>,
        address: String,
        text: String,
        isAgentTui: Boolean,
        mode: QueuedDispatchMode,
        currentTurn: Int,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<Map<String, TerminalComposerState>, QueuedPromptItem?> {
        val current = stateOf(states, address)
        if (current.stagedAttachments.any { it.uploading }) return states to null
        val ready = current.stagedAttachments.filter { !it.remotePath.isNullOrBlank() }
        val cleanText = text.trim()
        if (cleanText.isEmpty() && ready.isEmpty()) return states to null

        val item = QueuedPromptItem(
            address = address,
            text = cleanText,
            attachmentPaths = ready.mapNotNull { it.remotePath },
            attachmentNames = ready.map { it.displayName },
            isAgentTui = isAgentTui,
            mode = mode,
            createdAtMs = nowMs,
            enqueuedAtTurn = currentTurn
        )
        val remainingAttachments = current.stagedAttachments.filter { it.remotePath.isNullOrBlank() }
        val next = current.copy(
            draftText = "",
            draftRevision = current.draftRevision + 1L,
            stagedAttachments = remainingAttachments,
            queuedPrompts = current.queuedPrompts + item,
            sendStatus = ComposerSendStatus.Idle
        )
        return putState(states, address, next) to item
    }

    /**
     * Loads a queued item back into the composer. If the composer already contains non-empty text
     * or ready attachments, preserves the current composer contents as a MANUAL queued item first
     * so no user input is lost.
     */
    fun editQueuedItem(
        states: Map<String, TerminalComposerState>,
        address: String,
        itemId: String,
        currentTurn: Int,
        isAgentTui: Boolean = true,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<Map<String, TerminalComposerState>, Boolean> {
        val current = stateOf(states, address)
        val target = current.queuedPrompts.firstOrNull { it.id == itemId } ?: return states to false
        if (current.inFlightQueuedItemId == itemId || target.deliveryState == QueuedItemDeliveryState.SENDING) {
            return states to false
        }

        val remainingQueue = current.queuedPrompts.filterNot { it.id == itemId }.toMutableList()
        val existingReadyAttachments = current.stagedAttachments.filter { !it.remotePath.isNullOrBlank() }
        val existingUploadingOrFailed = current.stagedAttachments.filter { it.remotePath.isNullOrBlank() }
        val existingDraftTrimmed = current.draftText.trim()

        if (existingDraftTrimmed.isNotEmpty() || existingReadyAttachments.isNotEmpty()) {
            val preservedItem = QueuedPromptItem(
                address = address,
                text = existingDraftTrimmed,
                attachmentPaths = existingReadyAttachments.mapNotNull { it.remotePath },
                attachmentNames = existingReadyAttachments.map { it.displayName },
                isAgentTui = isAgentTui,
                mode = QueuedDispatchMode.MANUAL,
                createdAtMs = nowMs,
                enqueuedAtTurn = currentTurn
            )
            remainingQueue.add(0, preservedItem)
        }

        val restoredAttachments = target.attachmentPaths.mapIndexed { idx, remotePath ->
            StagedImageAttachment(
                id = UUID.randomUUID().toString(),
                displayName = target.attachmentNames.getOrElse(idx) { "图片 ${idx + 1}" },
                remotePath = remotePath,
                uploading = false
            )
        }

        val next = current.copy(
            draftText = target.text,
            draftRevision = current.draftRevision + 1L,
            stagedAttachments = existingUploadingOrFailed + restoredAttachments,
            queuedPrompts = remainingQueue,
            sendStatus = ComposerSendStatus.Idle
        )
        return putState(states, address, next) to true
    }

    fun removeQueuedItem(
        states: Map<String, TerminalComposerState>,
        address: String,
        itemId: String
    ): Map<String, TerminalComposerState> {
        val current = stateOf(states, address)
        if (current.inFlightQueuedItemId == itemId) return states
        if (current.queuedPrompts.none { it.id == itemId }) return states
        return putState(
            states,
            address,
            current.copy(queuedPrompts = current.queuedPrompts.filterNot { it.id == itemId })
        )
    }

    fun moveQueuedItemToTop(
        states: Map<String, TerminalComposerState>,
        address: String,
        itemId: String
    ): Map<String, TerminalComposerState> {
        val current = stateOf(states, address)
        val target = current.queuedPrompts.firstOrNull { it.id == itemId } ?: return states
        val reordered = listOf(target) + current.queuedPrompts.filterNot { it.id == itemId }
        return putState(states, address, current.copy(queuedPrompts = reordered))
    }

    fun beginImmediateSend(
        states: Map<String, TerminalComposerState>,
        address: String
    ): Pair<Map<String, TerminalComposerState>, Boolean> {
        val current = stateOf(states, address)
        if (current.isBusySending) return states to false
        return putState(states, address, current.copy(sendStatus = ComposerSendStatus.Sending)) to true
    }

    fun completeImmediateSendSuccess(
        states: Map<String, TerminalComposerState>,
        address: String,
        sentAttachmentIds: Set<String>,
        clearDraft: Boolean,
        receipt: DispatchedReceipt?
    ): Map<String, TerminalComposerState> {
        val current = stateOf(states, address)
        val remainingAttachments = if (sentAttachmentIds.isEmpty()) {
            current.stagedAttachments
        } else {
            current.stagedAttachments.filterNot { it.id in sentAttachmentIds }
        }
        val next = current.copy(
            draftText = if (clearDraft) "" else current.draftText,
            draftRevision = if (clearDraft) current.draftRevision + 1L else current.draftRevision,
            stagedAttachments = remainingAttachments,
            sendStatus = ComposerSendStatus.Sent,
            lastConfirmedReceipt = receipt ?: current.lastConfirmedReceipt
        )
        return putState(states, address, next)
    }

    fun completeImmediateSendFailure(
        states: Map<String, TerminalComposerState>,
        address: String,
        errorMessage: String
    ): Map<String, TerminalComposerState> {
        val current = stateOf(states, address)
        // Retain draftText and stagedAttachments intact; bump draftRevision so UI stays in sync;
        // do NOT emit or update lastConfirmedReceipt.
        val next = current.copy(
            draftRevision = current.draftRevision + 1L,
            sendStatus = ComposerSendStatus.Failed(errorMessage)
        )
        return putState(states, address, next)
    }

    fun beginQueuedDispatch(
        states: Map<String, TerminalComposerState>,
        address: String,
        itemId: String
    ): Pair<Map<String, TerminalComposerState>, QueuedPromptItem?> {
        val current = stateOf(states, address)
        if (current.isBusySending) return states to null
        val target = current.queuedPrompts.firstOrNull { it.id == itemId } ?: return states to null
        val updatedQueue = current.queuedPrompts.map {
            if (it.id == itemId) it.copy(deliveryState = QueuedItemDeliveryState.SENDING, lastError = null) else it
        }
        val next = current.copy(
            queuedPrompts = updatedQueue,
            sendStatus = ComposerSendStatus.Sending,
            inFlightQueuedItemId = itemId
        )
        return putState(states, address, next) to target
    }

    fun completeQueuedDispatchSuccess(
        states: Map<String, TerminalComposerState>,
        address: String,
        itemId: String,
        receipt: DispatchedReceipt?
    ): Map<String, TerminalComposerState> {
        val current = stateOf(states, address)
        val next = current.copy(
            queuedPrompts = current.queuedPrompts.filterNot { it.id == itemId },
            sendStatus = ComposerSendStatus.Sent,
            inFlightQueuedItemId = if (current.inFlightQueuedItemId == itemId) null else current.inFlightQueuedItemId,
            lastConfirmedReceipt = receipt ?: current.lastConfirmedReceipt
        )
        return putState(states, address, next)
    }

    fun completeQueuedDispatchFailure(
        states: Map<String, TerminalComposerState>,
        address: String,
        itemId: String,
        errorMessage: String
    ): Map<String, TerminalComposerState> {
        val current = stateOf(states, address)
        // Retain item in queue as FAILED + MANUAL so it is not lost and does not auto-replay on drop.
        val updatedQueue = current.queuedPrompts.map {
            if (it.id == itemId) {
                it.copy(
                    mode = QueuedDispatchMode.MANUAL,
                    deliveryState = QueuedItemDeliveryState.FAILED,
                    lastError = errorMessage
                )
            } else {
                it
            }
        }
        val next = current.copy(
            queuedPrompts = updatedQueue,
            sendStatus = ComposerSendStatus.Failed(errorMessage),
            inFlightQueuedItemId = if (current.inFlightQueuedItemId == itemId) null else current.inFlightQueuedItemId
        )
        return putState(states, address, next)
    }

    fun clearSendError(
        states: Map<String, TerminalComposerState>,
        address: String
    ): Map<String, TerminalComposerState> {
        val current = stateOf(states, address)
        if (current.sendStatus !is ComposerSendStatus.Failed) return states
        return putState(states, address, current.copy(sendStatus = ComposerSendStatus.Idle))
    }

    /**
     * Prunes composer/queue state ONLY when connected and a settled terminal inventory confirms
     * which terminals exist on the host.
     */
    fun pruneToLiveAddresses(
        states: Map<String, TerminalComposerState>,
        liveAddresses: Set<String>
    ): Map<String, TerminalComposerState> {
        if (states.keys.all { it in liveAddresses }) return states
        return states.filterKeys { it in liveAddresses }
    }
}
