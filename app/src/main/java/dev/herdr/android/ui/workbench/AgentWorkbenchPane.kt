package dev.herdr.android.ui.workbench

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.herdr.android.protocol.AgentStateWord
import dev.herdr.android.protocol.TerminalSession
import dev.herdr.android.protocol.TerminalSummary
import dev.herdr.android.protocol.TranscriptAgentKind
import dev.herdr.android.ui.ComposerSendStatus
import dev.herdr.android.ui.DispatchedReceipt
import dev.herdr.android.ui.HerdrAppSettings
import dev.herdr.android.ui.QueuedDispatchMode
import dev.herdr.android.ui.QueuedItemDeliveryState
import dev.herdr.android.ui.QueuedPromptItem
import dev.herdr.android.ui.RAW_TOOLBAR_AUTO_HIDE_DELAY_MS
import dev.herdr.android.ui.StagedImageAttachment
import dev.herdr.android.ui.components.HerdrAdaptiveChip
import dev.herdr.android.ui.components.HerdrAlertCalloutCard
import dev.herdr.android.ui.components.HerdrBottomSheetOverlay
import dev.herdr.android.ui.components.HerdrButton
import dev.herdr.android.ui.components.HerdrButtonKind
import dev.herdr.android.ui.components.HerdrCompactActionTarget
import dev.herdr.android.ui.components.HerdrCompactChip
import dev.herdr.android.ui.components.HerdrDivider
import dev.herdr.android.ui.components.HerdrIconButton
import dev.herdr.android.ui.components.HerdrIcons
import dev.herdr.android.ui.components.HerdrSegmented
import dev.herdr.android.ui.components.HerdrShapes
import dev.herdr.android.ui.components.OneLine
import dev.herdr.android.ui.components.StatusDot
import dev.herdr.android.ui.components.StatusIndicatorShape
import dev.herdr.android.ui.components.agentAppLabel
import dev.herdr.android.ui.components.herdrAccentRail
import dev.herdr.android.ui.components.statusToneOf
import dev.herdr.android.ui.initialShowKeyStrip
import dev.herdr.android.ui.shouldAutoHideRawToolbar
import dev.herdr.android.ui.terminal.AgyAgentMode
import dev.herdr.android.ui.terminal.AgyBtwCardState
import dev.herdr.android.ui.terminal.AgyBtwTurn
import dev.herdr.android.ui.terminal.AgySlashCatalog
import dev.herdr.android.ui.terminal.AgySlashModalKind
import dev.herdr.android.ui.terminal.AnsiTerminalParser
import dev.herdr.android.ui.terminal.AskNavDirection
import dev.herdr.android.ui.terminal.BtwRichContentParser
import dev.herdr.android.ui.terminal.ConversationTurn
import dev.herdr.android.ui.terminal.IncrementalTranscriptAssemblyCache
import dev.herdr.android.ui.terminal.LiveWorkingActivity
import dev.herdr.android.ui.terminal.MarkdownBlockNode
import dev.herdr.android.ui.terminal.QuickReplyAction
import dev.herdr.android.ui.terminal.StructuredTerminalReader
import dev.herdr.android.ui.terminal.TerminalDialect
import dev.herdr.android.ui.terminal.TerminalSemanticBlock
import dev.herdr.android.ui.terminal.TerminalTranscriptUiState
import dev.herdr.android.ui.terminal.ToolActionCategory
import dev.herdr.android.ui.terminal.TranscriptSessionAssembler
import dev.herdr.android.ui.terminal.WorkbenchSnapshot
import dev.herdr.android.ui.theme.HerdrAnimatedVisibility
import dev.herdr.android.ui.theme.HerdrColors
import dev.herdr.android.ui.theme.HerdrType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val hcWrapperRegex = Regex("^<hc\\b[^>]*?(?:from=\"([^\"]*)\")?[^>]*>([\\s\\S]*?)(?:</hc>)?\\s*$")
private val whitespaceRegex = Regex("\\s+")
private val orderedBulletPrefixRegex = Regex("^(\\d{1,2}[.)、]|[（(]\\d{1,2}[)）])\\s*")
private val attachmentTagRegex = Regex("\\[📎[^\\]]*]")
private val blockquoteAlertTagRegex = Regex("^\\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)]\\s*([\\s\\S]*)$", RegexOption.IGNORE_CASE)

private fun LazyListState.distanceFromBottomPx(): Int {
    val info = layoutInfo
    val total = info.totalItemsCount
    if (total == 0) return 0
    val lastVisible = info.visibleItemsInfo.lastOrNull() ?: return 0
    if (lastVisible.index < total - 1) return 1_000
    val viewportEnd = info.viewportEndOffset - info.afterContentPadding
    return (lastVisible.offset + lastVisible.size - viewportEnd).coerceAtLeast(0)
}

/** Splits `<hc from="t1q">body</hc>` into ("t1q", "body"); plain prompts return (null, text). */
private fun splitHcPrompt(text: String): Pair<String?, String> {
    val m = hcWrapperRegex.find(text.trim()) ?: return null to text
    val from = m.groupValues[1].takeIf { it.isNotBlank() }
    return from to m.groupValues[2].trim()
}

private fun workbenchTitleOf(item: TerminalSummary): String {
    val ws = item.workspaceSubtitle.takeIf { it.isNotBlank() && it != "~" }
    return ws ?: item.name?.takeIf { it.isNotBlank() } ?: item.address
}

@Composable
fun AgentWorkbenchPane(
    session: TerminalSession?,
    summary: TerminalSummary?,
    allLiveTerminals: List<TerminalSummary>,
    acknowledgedDoneTurns: Map<String, Int>,
    draftText: String,
    draftRevision: Long = 0L,
    composerSendStatus: ComposerSendStatus = ComposerSendStatus.Idle,
    dispatchedReceipt: DispatchedReceipt?,
    stagedAttachments: List<StagedImageAttachment>,
    queuedPrompts: List<QueuedPromptItem> = emptyList(),
    requestInputFocusSignal: Long,
    sequenceStatus: SequenceExecutionStatus?,
    appSettings: HerdrAppSettings,
    savedDesktopDims: Map<String, Pair<Int, Int>>,
    mobilePtyTargetCols: Int,
    onNavigateBack: () -> Unit,
    onSwitchTerminal: (TerminalSummary) -> Unit,
    onUpdateDraft: (String) -> Unit,
    onClearComposerSendError: () -> Unit = {},
    onUploadImages: (List<Uri>) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onSendSubmission: (String, Boolean, Boolean) -> Unit,
    onEnqueuePrompt: (String, Boolean, QueuedDispatchMode) -> Unit = { _, _, _ -> },
    onSendQueuedPromptNow: (String) -> Unit = {},
    onEditQueuedPrompt: (String) -> Unit = {},
    onRemoveQueuedPrompt: (String) -> Unit = {},
    onMoveQueuedPromptToTop: (String) -> Unit = {},
    onSyncLiveAgentStatus: (AgentStateWord, Int) -> Unit = { _, _ -> },
    onTakeoverPtyWidth: (Int) -> Unit,
    onReleasePtyWidth: () -> Unit,
    onSendLine: (String, Boolean) -> Unit,
    onSendSpecialKey: (String) -> Unit,
    onInterrupt: () -> Unit,
    onCancelSequence: () -> Unit,
    onSubmitAgyAskAnswer: (questionIndex: Int, selectedNumbers: Set<Int>, writeInText: String?) -> Unit,
    onNavigateAgyAsk: (AskNavDirection, Int) -> Unit,
    onCycleAgyModeTo: (AgyAgentMode) -> Unit,
    onRunAgySlashCommand: (commandText: String, expectModal: AgySlashModalKind?) -> Unit,
    onSelectAgyModalItem: (AgySlashModalKind, Int, Boolean, String?) -> Unit,
    onStepAgyModalValue: (AgySlashModalKind, Int, Boolean, String?) -> Unit,
    onSwitchAgyModalTab: (AgySlashModalKind, Boolean) -> Unit,
    onFilterAgyModal: (AgySlashModalKind, String) -> Unit,
    onSendAgyModalKey: (AgySlashModalKind, String, Boolean) -> Unit,
    onCloseAgyModal: () -> Unit,
    onSendAgyBtwQuestion: (String) -> Unit,
    onDismissAgyBtw: () -> Unit,
    onToggleAgyBtwExpand: () -> Unit,
    btwHistory: List<AgyBtwTurn> = emptyList(),
    isViewingBtwHistory: Boolean = false,
    onSyncLiveBtwCard: (AgyBtwCardState?) -> Unit = {},
    onOpenBtwHistory: () -> Unit = {},
    cachedReaderBlocks: List<TerminalSemanticBlock> = emptyList(),
    onUpdateCachedReaderBlocks: (List<TerminalSemanticBlock>) -> Unit = {},
    transcriptState: TerminalTranscriptUiState? = null,
    onRequestTranscriptSync: (TerminalDialect, Boolean) -> Unit = { _, _ -> },
    onLoadEarlierTranscript: () -> Unit = {},
    onLoadTranscriptStepOutput: (Int) -> Unit = {},
    onPickTerminal: () -> Unit,
) {
    if (session == null || summary == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("还没有选择 Agent", style = HerdrType.Heading, color = HerdrColors.Foreground)
            Spacer(Modifier.height(6.dp))
            Text("回到牧群，选一个需要处理的 Agent。", style = HerdrType.Label, color = HerdrColors.Muted, fontWeight = FontWeight.Normal)
            Spacer(Modifier.height(18.dp))
            HerdrButton("返回牧群", onPickTerminal, kind = HerdrButtonKind.Tonal)
        }
        return
    }

    val clipboard = LocalClipboardManager.current
    val rawScreen by session.screenSnapshot.collectAsState()
    val outputEpoch = session.outputEpochCount
    val dims by session.dimensions.collectAsState()
    val attachMode by session.mode.collectAsState()

    var readerMode by remember { mutableStateOf(true) }
    var fontZoomDeltaSp by remember(session.address) { mutableFloatStateOf(0f) }
    var softWrapLines by remember(session.address) { mutableStateOf(false) }
    var showRawToolbar by remember(session.address, readerMode) { mutableStateOf(!readerMode) }
    var showKeys by remember(session.address) {
        mutableStateOf(initialShowKeyStrip(attachMode, appSettings.autoHideObserveKeyStrip))
    }
    var showSlashCenter by remember(session.address) { mutableStateOf(false) }
    var btwFollowUpFocused by remember(session.address) { mutableStateOf(false) }
    val isSequenceBusy = sequenceStatus != null && sequenceStatus.address == session.address
    val inputFocusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(session.address, attachMode, appSettings.autoHideObserveKeyStrip) {
        showKeys = initialShowKeyStrip(attachMode, appSettings.autoHideObserveKeyStrip)
    }

    LaunchedEffect(session.address, readerMode, appSettings.autoHideTerminalTopBar, showRawToolbar) {
        if (readerMode) {
            showRawToolbar = false
        } else if (!appSettings.autoHideTerminalTopBar) {
            showRawToolbar = true
        } else if (shouldAutoHideRawToolbar(readerMode, appSettings.autoHideTerminalTopBar) && showRawToolbar) {
            delay(RAW_TOOLBAR_AUTO_HIDE_DELAY_MS)
            showRawToolbar = false
        }
    }

    LaunchedEffect(requestInputFocusSignal) {
        if (requestInputFocusSignal > 0L) {
            delay(120)
            runCatching { inputFocusRequester.requestFocus() }
        }
    }

    val curCols = dims.first
    val curRows = dims.second
    val isMobilePtyLocked = curCols in 1..88
    val desktopOrigDims = savedDesktopDims[summary.address]

    var localHistoryBlocks by remember(session.address) {
        mutableStateOf(cachedReaderBlocks)
    }
    var liveSnapshot by remember(session.address) {
        mutableStateOf(
            WorkbenchSnapshot(
                blocks = emptyList(),
                quickActions = emptyList(),
                liveStatus = summary.agentStatus,
                isExpandedMode = false,
            ),
        )
    }
    var fusedSnapshot by remember(session.address) {
        mutableStateOf(liveSnapshot)
    }
    val transcriptAssemblyCache = remember(session.address) { IncrementalTranscriptAssemblyCache() }
    var assembledTranscript by remember(session.address) {
        mutableStateOf<Pair<List<TerminalSemanticBlock>, List<ConversationTurn>>?>(null)
    }
    var preferRawMarkdown by remember(session.address) { mutableStateOf(true) }
    var hasInitialSnapshot by remember(session.address) { mutableStateOf(false) }

    val latestAssembledTranscript by rememberUpdatedState(assembledTranscript)
    val latestTranscriptState by rememberUpdatedState(transcriptState)
    val currentSummary by rememberUpdatedState(summary)
    val latestOnRequestTranscriptSync by rememberUpdatedState(onRequestTranscriptSync)

    val isTranscriptRunningHint =
        liveSnapshot.liveStatus == AgentStateWord.WORKING ||
            summary.agentStatus == AgentStateWord.WORKING

    LaunchedEffect(
        session.address,
        transcriptState?.sessionId,
        transcriptState?.path,
        transcriptState?.headOffset,
        transcriptState?.tailOffset,
        transcriptState?.events?.size,
        transcriptState?.activeModel,
        isTranscriptRunningHint,
    ) {
        val state = transcriptState
        if (state == null || state.events.isEmpty()) {
            transcriptAssemblyCache.clear()
            assembledTranscript = null
            if (hasInitialSnapshot) {
                fusedSnapshot = liveSnapshot
            }
            return@LaunchedEffect
        }
        val built =
            withContext(Dispatchers.Default) {
                TranscriptSessionAssembler.assembleIncremental(
                    transcriptState = state,
                    isLatestRunning = isTranscriptRunningHint,
                    cache = transcriptAssemblyCache,
                )
            }
        assembledTranscript = built
        if (hasInitialSnapshot) {
            fusedSnapshot =
                withContext(Dispatchers.Default) {
                    TranscriptSessionAssembler.fusePreassembledWithLiveWorkbench(
                        rawBlocks = built.first,
                        rawTurns = built.second,
                        liveSnapshot = liveSnapshot,
                        summary = currentSummary,
                    )
                }
        }
    }

    LaunchedEffect(session.address, rawScreen, summary) {
        val computed =
            withContext(Dispatchers.Default) {
                StructuredTerminalReader.analyzeWorkbench(rawScreen, summary, localHistoryBlocks)
            }
        val nextCache =
            if (
                computed.blocks.any { it is TerminalSemanticBlock.SessionHeaderBlock } &&
                computed.blocks.none { it is TerminalSemanticBlock.UserPromptBlock }
            ) {
                emptyList()
            } else {
                computed.blocks.filterNot { it is TerminalSemanticBlock.SessionHeaderBlock }
            }
        localHistoryBlocks = nextCache
        onUpdateCachedReaderBlocks(computed.blocks)
        val built = latestAssembledTranscript
        val fused =
            if (built != null && built.second.isNotEmpty()) {
                withContext(Dispatchers.Default) {
                    TranscriptSessionAssembler.fusePreassembledWithLiveWorkbench(
                        rawBlocks = built.first,
                        rawTurns = built.second,
                        liveSnapshot = computed,
                        summary = summary,
                    )
                }
            } else {
                computed
            }
        liveSnapshot = computed
        fusedSnapshot = fused
        hasInitialSnapshot = true
    }

    val syncAgentKind =
        remember(summary.agentApp, liveSnapshot.dialect) {
            TranscriptAgentKind.fromAgentHint(summary.agentApp, liveSnapshot.dialect.name)
        }

    var firstTranscriptGateExpired by remember(session.address) { mutableStateOf(false) }
    LaunchedEffect(session.address) {
        firstTranscriptGateExpired = false
        delay(1_800L)
        firstTranscriptGateExpired = true
    }

    val snapshot =
        if (preferRawMarkdown && fusedSnapshot.isRawMarkdownActive) {
            fusedSnapshot
        } else {
            liveSnapshot
        }

    val isAwaitingFirstTranscriptPaint =
        readerMode &&
            preferRawMarkdown &&
            syncAgentKind != null &&
            !fusedSnapshot.isRawMarkdownActive &&
            !firstTranscriptGateExpired &&
            transcriptState?.lastError == null &&
            !(transcriptState?.locateAttempted == true && transcriptState.path.isBlank()) &&
            liveSnapshot.blocks.none {
                it is TerminalSemanticBlock.AskCardBlock || it is TerminalSemanticBlock.SessionHeaderBlock
            }
    LaunchedEffect(
        session.address,
        syncAgentKind,
        outputEpoch,
        summary.turn,
        liveSnapshot.liveStatus,
    ) {
        if (syncAgentKind == null) return@LaunchedEffect
        val cur = latestTranscriptState
        val shouldForceRelocate =
            liveSnapshot.blocks.any { it is TerminalSemanticBlock.SessionHeaderBlock } &&
                cur?.events?.isNotEmpty() == true
        val isFirstSync = cur == null || (!cur.locateAttempted && cur.path.isBlank())
        val debounceMs =
            when {
                shouldForceRelocate || isFirstSync -> 50L
                liveSnapshot.liveStatus == AgentStateWord.WORKING -> 350L
                else -> 80L
            }
        delay(debounceMs)
        latestOnRequestTranscriptSync(liveSnapshot.dialect, shouldForceRelocate)
    }

    val isAgyStreamingCard =
        snapshot.agyState?.activeBtwCard?.isRunning == true ||
            snapshot.agyState?.activeSlashModal?.isLoading == true
    LaunchedEffect(session.address, isAgyStreamingCard) {
        if (isAgyStreamingCard) {
            while (true) {
                delay(450)
                session.refreshScreenNow(screenOnly = true)
            }
        }
    }

    LaunchedEffect(session.address, snapshot.agyState?.activeBtwCard) {
        onSyncLiveBtwCard(snapshot.agyState?.activeBtwCard)
    }

    val blocks = snapshot.blocks
    val quickActions = snapshot.quickActions
    val isAgentTui =
        remember(snapshot.dialect, summary.agentApp) {
            snapshot.dialect in
                setOf(
                    TerminalDialect.ANTIGRAVITY,
                    TerminalDialect.CODEX,
                    TerminalDialect.CLAUDE,
                    TerminalDialect.PI,
                ) ||
                summary.agentApp?.lowercase()?.trim() in
                setOf(
                    "antigravity",
                    "agy",
                    "codex",
                    "claude",
                    "claude-code",
                    "pi",
                    "gemini",
                )
        }

    val imagePickerLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5),
        ) { uris ->
            if (uris.isNotEmpty()) {
                onUploadImages(uris)
            }
        }

    val shouldShowPendingReceipt =
        remember(dispatchedReceipt, blocks, summary.turn) {
            val receipt = dispatchedReceipt ?: return@remember false
            if (summary.turn > receipt.sentAtTurn) return@remember false
            val tailRunningGroup =
                (blocks.lastOrNull() as? TerminalSemanticBlock.ToolGroupBlock)
                    ?.summaryLabel
                    ?.endsWith("· 进行中") == true
            val normReceipt =
                receipt.text
                    .replace(attachmentTagRegex, "")
                    .trim()
                    .replace(whitespaceRegex, "")
            if (normReceipt.isEmpty()) {
                val echoedMedia =
                    blocks.takeLast(8).any { b ->
                        b is TerminalSemanticBlock.UserPromptBlock && "[📎" in b.text
                    }
                return@remember !echoedMedia && !tailRunningGroup
            }
            val alreadyEchoedInBlocks =
                blocks.takeLast(8).any { b ->
                    if (b is TerminalSemanticBlock.UserPromptBlock) {
                        val body = splitHcPrompt(b.text).second.trim().replace(whitespaceRegex, "")
                        body == normReceipt ||
                            (normReceipt.length >= 4 && (body.contains(normReceipt) || normReceipt.contains(body)))
                    } else {
                        false
                    }
                }
            !alreadyEchoedInBlocks && !tailRunningGroup
        }

    val effectiveStatus =
        if (shouldShowPendingReceipt) {
            AgentStateWord.WORKING
        } else if (hasInitialSnapshot) {
            snapshot.liveStatus
        } else {
            summary.agentStatus
        }

    LaunchedEffect(session.address, effectiveStatus, summary.turn) {
        onSyncLiveAgentStatus(effectiveStatus, summary.turn)
    }

    var lastRelocateGuardMs by remember(session.address) { mutableLongStateOf(0L) }
    LaunchedEffect(session.address, assembledTranscript, liveSnapshot.turns, effectiveStatus) {
        val assembled = assembledTranscript ?: return@LaunchedEffect
        val assembledTurns = assembled.second
        if (assembledTurns.isEmpty() || effectiveStatus == AgentStateWord.WORKING) return@LaunchedEffect
        val livePrompts =
            liveSnapshot.turns.mapNotNull { t ->
                val raw = t.userPrompt?.text ?: return@mapNotNull null
                val clean =
                    splitHcPrompt(raw)
                        .second
                        .replace(attachmentTagRegex, " ")
                        .trim()
                        .trimEnd('…', '.')
                        .replace(whitespaceRegex, " ")
                        .trim()
                clean.takeIf { it.length >= 8 }
            }
        val checkPrompts = livePrompts.takeLast(2).asReversed()
        val matched =
            if (checkPrompts.isNotEmpty()) {
                val normTxPrompts =
                    assembledTurns.mapNotNull { t ->
                        val raw = t.userPrompt?.text ?: return@mapNotNull null
                        splitHcPrompt(raw)
                            .second
                            .replace(attachmentTagRegex, " ")
                            .replace(whitespaceRegex, " ")
                            .trim()
                            .takeIf { it.length >= 4 }
                    }
                checkPrompts.any { lp ->
                    normTxPrompts.any { tp ->
                        tp.contains(lp, ignoreCase = true) ||
                            (tp.length >= 8 && lp.contains(tp, ignoreCase = true))
                    }
                }
            } else {
                val msgAnchor =
                    currentSummary.agentMessage
                        ?.let { splitHcPrompt(it).second }
                        ?.replace(attachmentTagRegex, " ")
                        ?.replace("**", "")
                        ?.replace("`", "")
                        ?.trim()
                        ?.trimEnd('…', '.')
                        ?.replace(whitespaceRegex, " ")
                        ?.trim()
                        ?.takeIf { it.length >= 12 }
                        ?: return@LaunchedEffect
                val tailTxText =
                    assembledTurns
                        .takeLast(4)
                        .joinToString("\n") { t ->
                            val rawDocs =
                                t.responseBlocks
                                    .filterIsInstance<TerminalSemanticBlock.MarkdownDocumentBlock>()
                                    .joinToString("\n") { it.rawMarkdown }
                            "${t.answerPreview}\n$rawDocs"
                        }.replace(whitespaceRegex, " ")
                tailTxText.contains(msgAnchor.take(36), ignoreCase = true)
            }
        if (!matched) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastRelocateGuardMs > 6_000L) {
                lastRelocateGuardMs = now
                latestOnRequestTranscriptSync(liveSnapshot.dialect, true)
            }
        }
    }

    var workingStartedAtMs by remember(session.address) { mutableLongStateOf(0L) }
    LaunchedEffect(session.address, effectiveStatus == AgentStateWord.WORKING) {
        if (effectiveStatus == AgentStateWord.WORKING) {
            if (workingStartedAtMs == 0L) {
                workingStartedAtMs = android.os.SystemClock.elapsedRealtime()
            }
        } else {
            workingStartedAtMs = 0L
        }
    }

    val switchList =
        remember(allLiveTerminals, acknowledgedDoneTurns, summary.address) {
            allLiveTerminals.sortedWith(
                compareBy<TerminalSummary> { t ->
                    when {
                        t.agentStatus == AgentStateWord.BLOCKED || t.agentStatus == AgentStateWord.ERROR -> 0
                        t.agentStatus == AgentStateWord.DONE && acknowledgedDoneTurns[t.address] != t.turn -> 1
                        t.agentStatus == AgentStateWord.WORKING -> 2
                        else -> 3
                    }
                }.thenBy { it.address },
            )
        }
    val othersWaiting =
        remember(allLiveTerminals, summary.address) {
            allLiveTerminals.count {
                it.address != summary.address &&
                    (it.agentStatus == AgentStateWord.BLOCKED || it.agentStatus == AgentStateWord.ERROR)
            }
        }

    val activePreset = HerdrColors.currentPalette.preset
    var styledScreen by remember(session.address) { mutableStateOf(AnnotatedString("")) }
    LaunchedEffect(session.address, rawScreen, activePreset, readerMode) {
        if (!readerMode) {
            styledScreen =
                withContext(Dispatchers.Default) {
                    AnsiTerminalParser.parseToAnnotatedString(rawScreen, mobileReflow = false)
                }
        }
    }

    val readerListState = rememberLazyListState()
    val rawVScroll = rememberScrollState()
    val rawHScroll = rememberScrollState()
    var followBottom by remember(session.address) { mutableStateOf(true) }
    var isProgrammaticScroll by remember(session.address) { mutableStateOf(false) }
    var lastProgrammaticTarget by remember(session.address) { mutableIntStateOf(0) }
    var manualCollapsedTurnKeys by remember(session.address) { mutableStateOf(emptySet<String>()) }
    var userToggledCollapse by remember(session.address) { mutableStateOf(false) }
    var showTerminalSheet by remember(session.address) { mutableStateOf(false) }
    var showTurnSheet by remember(session.address) { mutableStateOf(false) }

    val sessionHeader =
        blocks.firstOrNull { it is TerminalSemanticBlock.SessionHeaderBlock }
            as? TerminalSemanticBlock.SessionHeaderBlock
    val turns = if (isAwaitingFirstTranscriptPaint) emptyList() else snapshot.turns
    val hasCwdHeader = summary.cwd.isNotBlank()
    val hasLoadEarlierBanner = !isAwaitingFirstTranscriptPaint && transcriptState?.hasEarlier == true
    val isPartialTurnWindow = hasLoadEarlierBanner || !snapshot.isRawMarkdownActive
    val turnNumberOffset =
        if (isPartialTurnWindow && summary.turn > turns.size) {
            summary.turn - turns.size
        } else {
            0
        }
    val totalDisplayTurns =
        if (turns.isNotEmpty()) {
            maxOf(summary.turn, turns.size + turnNumberOffset)
        } else {
            summary.turn
        }
    val hasPendingReceiptItem = shouldShowPendingReceipt && dispatchedReceipt != null
    val liveWorkingActivity =
        if (!isAwaitingFirstTranscriptPaint && effectiveStatus == AgentStateWord.WORKING) {
            snapshot.liveWorkingActivity
        } else {
            null
        }

    val collapsedTurnKeys =
        remember(turns, userToggledCollapse, manualCollapsedTurnKeys) {
            if (userToggledCollapse) {
                manualCollapsedTurnKeys
            } else if (turns.size > 4) {
                turns
                    .dropLast(4)
                    .filter { !it.hasInteractiveCard && !it.isRunning }
                    .map { it.stableId }
                    .toSet()
            } else {
                emptySet()
            }
        }

    val turnSliceCache = remember { TurnSliceCache() }
    val slicedByTurnKey =
        remember(turns) {
            turnSliceCache.sliceTurns(turns)
        }

    val (turnStartItemIndices, readerAnchorIndex) =
        remember(
            hasCwdHeader,
            hasLoadEarlierBanner,
            sessionHeader,
            turns,
            slicedByTurnKey,
            collapsedTurnKeys,
            liveWorkingActivity,
            hasPendingReceiptItem,
            queuedPrompts.size,
        ) {
            computeTurnStartItemIndices(
                hasCwdHeader = hasCwdHeader,
                hasLoadEarlierBanner = hasLoadEarlierBanner,
                hasSessionHeader = sessionHeader != null,
                turns = turns,
                slicedByTurnKey = slicedByTurnKey,
                collapsedTurnKeys = collapsedTurnKeys,
                hasLiveWorkingActivity = liveWorkingActivity != null,
                hasPendingReceiptItem = hasPendingReceiptItem,
                queuedPromptCount = queuedPrompts.size,
            )
        }

    val visibleTurnIndex by remember(turns, turnStartItemIndices) {
        derivedStateOf {
            if (turns.isEmpty()) return@derivedStateOf 1
            if (followBottom || readerListState.distanceFromBottomPx() <= 32) {
                return@derivedStateOf turns.last().turnIndex
            }
            val vis = readerListState.layoutInfo.visibleItemsInfo
            val focalItemIdx =
                if (vis.isNotEmpty()) {
                    (vis.firstOrNull { it.offset + it.size > 96 } ?: vis.first()).index
                } else {
                    readerListState.firstVisibleItemIndex
                }
            var matched = turns.first().turnIndex
            for (turn in turns) {
                val startItemIdx = turnStartItemIndices[turn.stableId] ?: continue
                if (startItemIdx <= focalItemIdx) {
                    matched = turn.turnIndex
                } else {
                    break
                }
            }
            matched
        }
    }

    LaunchedEffect(readerListState) {
        snapshotFlow {
            readerListState.distanceFromBottomPx() to readerListState.isScrollInProgress
        }.collect { (distPx, inProgress) ->
            if (!isProgrammaticScroll && inProgress) {
                followBottom = distPx <= 28
            }
        }
    }

    LaunchedEffect(rawVScroll) {
        snapshotFlow { Triple(rawVScroll.value, rawVScroll.maxValue, rawVScroll.isScrollInProgress) }
            .collect { (value, maxValue, inProgress) ->
                if (maxValue <= 0 || isProgrammaticScroll) return@collect
                val distFromBottom = (maxValue - value).coerceAtLeast(0)
                if (inProgress) {
                    followBottom = distFromBottom <= 24
                    if (followBottom) lastProgrammaticTarget = value
                } else if (followBottom && value < lastProgrammaticTarget - 24 && distFromBottom > 24) {
                    followBottom = false
                }
            }
    }

    val tailTurn = turns.lastOrNull()
    val tailSlices = tailTurn?.let { slicedByTurnKey[it.stableId] }.orEmpty()
    val tailAutoScrollSignature =
        remember(
            readerMode,
            hasInitialSnapshot,
            isAwaitingFirstTranscriptPaint,
            tailTurn?.stableId,
            tailTurn?.userPrompt?.text?.length,
            tailSlices.size,
            tailTurn?.answerPreview,
            tailTurn?.toolOperationCount,
            liveWorkingActivity != null,
            liveWorkingActivity?.title,
            liveWorkingActivity?.tailLines?.size,
            hasPendingReceiptItem,
            dispatchedReceipt?.timestampMs,
            queuedPrompts.size,
        ) {
            listOf(
                readerMode,
                hasInitialSnapshot,
                isAwaitingFirstTranscriptPaint,
                tailTurn?.stableId.orEmpty(),
                tailTurn?.userPrompt?.text?.length ?: -1,
                tailSlices.size,
                tailTurn?.answerPreview.orEmpty(),
                tailTurn?.toolOperationCount ?: 0,
                liveWorkingActivity != null,
                liveWorkingActivity?.title.orEmpty(),
                liveWorkingActivity?.tailLines?.size ?: 0,
                hasPendingReceiptItem,
                dispatchedReceipt?.timestampMs ?: 0L,
                queuedPrompts.size,
            )
        }
    LaunchedEffect(tailAutoScrollSignature) {
        if (!readerMode || !hasInitialSnapshot || isAwaitingFirstTranscriptPaint || readerAnchorIndex <= 0) return@LaunchedEffect
        if (followBottom && !readerListState.isScrollInProgress) {
            isProgrammaticScroll = true
            try {
                readerListState.scrollToItem(readerAnchorIndex)
            } finally {
                isProgrammaticScroll = false
            }
        }
    }
    // If initial firstPaint fit near the very top before backfill prepended older collapsed turns, keep bottom anchored.
    LaunchedEffect(turns.size) {
        if (!readerMode || !hasInitialSnapshot || isAwaitingFirstTranscriptPaint || readerAnchorIndex <= 0) return@LaunchedEffect
        if (followBottom && !readerListState.isScrollInProgress && readerListState.firstVisibleItemIndex <= 2) {
            isProgrammaticScroll = true
            try {
                readerListState.scrollToItem(readerAnchorIndex)
            } finally {
                isProgrammaticScroll = false
            }
        }
    }

    LaunchedEffect(styledScreen, readerMode, rawVScroll.maxValue, dispatchedReceipt?.timestampMs) {
        if (readerMode) return@LaunchedEffect
        val max = rawVScroll.maxValue
        if (max <= 0) return@LaunchedEffect
        if (followBottom && !rawVScroll.isScrollInProgress) {
            isProgrammaticScroll = true
            try {
                rawVScroll.scrollTo(max)
                lastProgrammaticTarget = rawVScroll.value
            } finally {
                isProgrammaticScroll = false
            }
        }
    }

    val isScrolledUp by remember(readerMode) {
        derivedStateOf {
            if (followBottom) {
                false
            } else if (readerMode) {
                readerListState.distanceFromBottomPx() > 32
            } else {
                rawVScroll.maxValue > 32 && (rawVScroll.maxValue - rawVScroll.value) > 32
            }
        }
    }
    val canRawScrollHorizontally by remember {
        derivedStateOf { rawHScroll.maxValue > 4 }
    }
    val showRightHint by remember {
        derivedStateOf { rawHScroll.maxValue > 28 && (rawHScroll.maxValue - rawHScroll.value) > 20 }
    }

    fun dispatch(action: QuickReplyAction) {
        followBottom = true
        if (action.isSpecialKey) {
            if (action.payload == "ctrl+c") onInterrupt() else onSendSpecialKey(action.payload)
        } else {
            onSendLine(action.payload, false)
        }
    }

    val swipeThresholdPx = with(LocalDensity.current) { 64.dp.toPx() }
    val curSwitchIdx = switchList.indexOfFirst { it.address == summary.address }
    val latestSwitchList by rememberUpdatedState(switchList)
    val latestCurSwitchIdx by rememberUpdatedState(curSwitchIdx)
    val latestOnSwitchTerminal by rememberUpdatedState(onSwitchTerminal)

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(HerdrColors.Canvas)) {
        val isCompactViewport = maxHeight < 580.dp
        Column(modifier = Modifier.fillMaxSize()) {
            // ---------------- Header (Static Height, Zero Jitter) ----------------
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(HerdrColors.Chrome)
                        .pointerInput(summary.address) {
                            var totalDx = 0f
                            var switched = false
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    totalDx = 0f
                                    switched = false
                                },
                                onDragCancel = {
                                    totalDx = 0f
                                    switched = false
                                },
                                onDragEnd = {
                                    totalDx = 0f
                                    switched = false
                                },
                                onHorizontalDrag = { _, dragAmount ->
                                    if (switched) return@detectHorizontalDragGestures
                                    totalDx += dragAmount
                                    val list = latestSwitchList
                                    val idx = latestCurSwitchIdx
                                    if (list.size > 1 && idx >= 0 && kotlin.math.abs(totalDx) >= swipeThresholdPx) {
                                        val nextIdx =
                                            if (totalDx > 0f) {
                                                (idx - 1 + list.size) % list.size
                                            } else {
                                                (idx + 1) % list.size
                                            }
                                        switched = true
                                        latestOnSwitchTerminal(list[nextIdx])
                                    }
                                },
                            )
                        },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        HerdrIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回牧群",
                            onClick = onNavigateBack,
                            tint = HerdrColors.Foreground,
                            size = 38.dp,
                        )
                        if (othersWaiting > 0) {
                            Box(
                                modifier =
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 2.dp)
                                        .defaultMinSize(minWidth = 14.dp, minHeight = 14.dp)
                                        .clip(CircleShape)
                                        .background(HerdrColors.Blocked)
                                        .padding(horizontal = 3.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "$othersWaiting",
                                    style =
                                        HerdrType.TabularCaption.copy(
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                    color = HerdrColors.Canvas,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(2.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        OneLine(workbenchTitleOf(summary), HerdrType.Heading.copy(fontSize = 15.5.sp), HerdrColors.Foreground)
                        val isAckedDone =
                            effectiveStatus == AgentStateWord.DONE &&
                                acknowledgedDoneTurns[summary.address] == summary.turn
                        val tone = statusToneOf(effectiveStatus, isAckedDone)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusDot(
                                color = tone.color,
                                size = 6.dp,
                                pulsing = tone.pulsing,
                                shape = tone.shape,
                                contentDescription = "状态：${tone.label}",
                            )
                            Spacer(Modifier.width(5.dp))
                            val meta =
                                buildList {
                                    add(tone.label)
                                    add(agentAppLabel(summary.agentApp))
                                    if (totalDisplayTurns > 0) {
                                        add("$totalDisplayTurns 轮")
                                    }
                                }.joinToString(" · ")
                            OneLine(meta, HerdrType.TabularCaption.copy(fontSize = 11.5.sp), HerdrColors.Muted)
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    val curTone =
                        statusToneOf(
                            summary.agentStatus,
                            acknowledgedDoneTurns[summary.address] == summary.turn,
                        )
                    HerdrAdaptiveChip(
                        background = HerdrColors.Surface,
                        minHeight = HerdrType.MinHeight.CompactChip,
                        shape = RoundedCornerShape(8.dp),
                        borderWidth = 0.75.dp,
                        borderColor = HerdrColors.Border,
                        enabled = switchList.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        onClick = { showTerminalSheet = true },
                    ) {
                        StatusDot(
                            color = curTone.color,
                            size = 6.dp,
                            pulsing = curTone.pulsing,
                            shape = curTone.shape,
                            contentDescription = "终端状态：${curTone.label}",
                        )
                        Text(
                            text = summary.address.substringAfterLast('/'),
                            style = HerdrType.Mono.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            color = HerdrColors.Foreground,
                            maxLines = 1,
                        )
                        if (switchList.size > 1) {
                            Text(
                                text = "·${switchList.size}",
                                style = HerdrType.TabularCaption.copy(fontSize = 11.sp),
                                color = HerdrColors.Dim,
                                maxLines = 1,
                            )
                        }
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = "切换终端",
                            tint = HerdrColors.Dim,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    if (!readerMode) {
                        Box(
                            modifier =
                                Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (showRawToolbar) HerdrColors.AccentSubtle else HerdrColors.Surface)
                                    .border(0.75.dp, HerdrColors.Border, RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button) { showRawToolbar = !showRawToolbar },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (showRawToolbar) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = if (showRawToolbar) "收起终端工具栏" else "展开终端工具栏",
                                tint = if (showRawToolbar) HerdrColors.Accent else HerdrColors.Muted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    HerdrSegmented(
                        options = listOf("阅读", "终端"),
                        selectedIndex = if (readerMode) 0 else 1,
                        onSelect = {
                            val nextReader = it == 0
                            readerMode = nextReader
                            if (!nextReader) {
                                showRawToolbar = true
                            }
                            followBottom = true
                        },
                    )
                }

                HerdrAnimatedVisibility(visible = !readerMode && showRawToolbar) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(start = 16.dp, end = 12.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "$curCols×$curRows",
                            style = HerdrType.TabularCaption,
                            color = HerdrColors.Dim,
                            fontFamily = FontFamily.Monospace,
                        )
                        Spacer(Modifier.width(2.dp))
                        listOf(56, 68, 80).forEach { cols ->
                            RawToolChip("$cols 列", selected = curCols == cols) {
                                fontZoomDeltaSp = 0f
                                scope.launch { rawHScroll.scrollTo(0) }
                                onTakeoverPtyWidth(cols)
                            }
                        }
                        if (isMobilePtyLocked) {
                            val orig = desktopOrigDims?.first ?: appSettings.defaultDesktopFallbackCols
                            RawToolChip("还原 $orig 列", selected = false, tint = HerdrColors.Working) {
                                fontZoomDeltaSp = 0f
                                onReleasePtyWidth()
                            }
                        }
                        RawToolChip("A−", selected = false) { fontZoomDeltaSp = (fontZoomDeltaSp - 0.75f).coerceAtLeast(-3.5f) }
                        RawToolChip("A+", selected = false) { fontZoomDeltaSp = (fontZoomDeltaSp + 0.75f).coerceAtMost(5f) }
                        RawToolChip("折行", selected = softWrapLines) { softWrapLines = !softWrapLines }
                    }
                }
                HerdrDivider()
            }

            // ---------------- Content ----------------
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (readerMode) {
                    val showStreamStrip =
                        (
                            syncAgentKind != null &&
                                (
                                    fusedSnapshot.isRawMarkdownActive ||
                                        transcriptState?.path?.isNotBlank() == true ||
                                        transcriptState?.locateAttempted == true
                                )
                        ) ||
                            turns.isNotEmpty()
                    val activeStreamModel =
                        transcriptState?.activeModel?.takeIf { it.isNotBlank() }
                            ?: turns.lastOrNull()?.modelLabel
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (showStreamStrip) {
                            WorkbenchContextNavStrip(
                                showStreamToggle =
                                    syncAgentKind != null &&
                                        (
                                            fusedSnapshot.isRawMarkdownActive ||
                                                transcriptState?.path?.isNotBlank() == true ||
                                                transcriptState?.locateAttempted == true
                                        ),
                                isRawMarkdownSupported = fusedSnapshot.isRawMarkdownActive,
                                isShowingRawMarkdown = preferRawMarkdown && fusedSnapshot.isRawMarkdownActive,
                                turns = turns,
                                activeVisibleTurnIndex = visibleTurnIndex,
                                turnNumberOffset = turnNumberOffset,
                                totalDisplayTurns = totalDisplayTurns,
                                collapsedTurnKeys = collapsedTurnKeys,
                                sessionId = transcriptState?.sessionId.orEmpty(),
                                activeModel = activeStreamModel,
                                lastError = transcriptState?.lastError,
                                onCopy = { text -> clipboard.setText(AnnotatedString(text)) },
                                onToggleStreamSource = {
                                    if (fusedSnapshot.isRawMarkdownActive) {
                                        preferRawMarkdown = !preferRawMarkdown
                                    } else {
                                        onRequestTranscriptSync(liveSnapshot.dialect, true)
                                    }
                                },
                                onOpenTurnDirectory = { showTurnSheet = true },
                                onToggleCollapseOlder = {
                                    userToggledCollapse = true
                                    val older =
                                        turns
                                            .dropLast(1)
                                            .filter { !it.hasInteractiveCard && !it.isRunning }
                                            .map { it.stableId }
                                            .toSet()
                                    val hasAnyCollapsed = older.any { it in collapsedTurnKeys }
                                    manualCollapsedTurnKeys = if (hasAnyCollapsed) emptySet() else older
                                },
                            )
                            HerdrDivider()
                        }
                        LazyColumn(
                            state = readerListState,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (hasCwdHeader) {
                                item(key = "cwd", contentType = "cwd") {
                                    OneLine(summary.cwd, HerdrType.Caption.copy(fontFamily = FontFamily.Monospace), HerdrColors.Dim)
                                }
                            }
                            if (hasLoadEarlierBanner) {
                                item(key = "load_earlier", contentType = "load_earlier") {
                                    LoadEarlierTranscriptBanner(
                                        isLoading = transcriptState?.isLoadingEarlier == true,
                                        onClick = onLoadEarlierTranscript,
                                    )
                                }
                            }
                            if (sessionHeader != null) {
                                item(key = "session_header", contentType = "session_header") {
                                    ReaderBlock(
                                        block = sessionHeader,
                                        stateKey = "${session.address}#header",
                                        isSequenceBusy = isSequenceBusy,
                                        onSubmitAgyAskAnswer = onSubmitAgyAskAnswer,
                                        onNavigateAgyAsk = onNavigateAgyAsk,
                                        onCopy = { clipboard.setText(AnnotatedString(it)) },
                                    )
                                }
                            }
                            if (turns.isEmpty()) {
                                item(key = "empty", contentType = "empty") {
                                    val emptyHint =
                                        if (isAwaitingFirstTranscriptPaint) {
                                            "正在同步原生会话记录…"
                                        } else {
                                            summary.agentMessage?.takeIf { it.isNotBlank() }
                                                ?: if (hasInitialSnapshot && rawScreen.isNotBlank()) {
                                                    if (isAgentTui) "终端已就绪，在下方输入首条指令" else "终端空闲"
                                                } else {
                                                    "正在同步画面…"
                                                }
                                        }
                                    Text(
                                        emptyHint,
                                        style = HerdrType.Body,
                                        color = HerdrColors.Muted,
                                    )
                                }
                            } else {
                                val showTurnHeaders = turns.size >= 2
                                turns.forEach { turn ->
                                    val displayTurnNo = turn.turnIndex + turnNumberOffset
                                    val isCollapsed =
                                        turn.stableId in collapsedTurnKeys &&
                                            !turn.hasInteractiveCard &&
                                            !turn.isRunning
                                    if (isCollapsed) {
                                        item(
                                            key = "${session.address}#turn_summary#${turn.stableId}",
                                            contentType = "turn_summary",
                                        ) {
                                            TurnSummaryCard(
                                                turn = turn,
                                                displayTurnNumber = displayTurnNo,
                                                onExpand = {
                                                    userToggledCollapse = true
                                                    manualCollapsedTurnKeys = collapsedTurnKeys - turn.stableId
                                                },
                                            )
                                        }
                                    } else {
                                        if (showTurnHeaders) {
                                            item(
                                                key = "${session.address}#turn_hdr#${turn.stableId}",
                                                contentType = "turn_header",
                                            ) {
                                                TurnDividerHeader(
                                                    turn = turn,
                                                    displayTurnNumber = displayTurnNo,
                                                    canCollapse = !turn.hasInteractiveCard && !turn.isRunning,
                                                    onCollapse = {
                                                        userToggledCollapse = true
                                                        manualCollapsedTurnKeys = collapsedTurnKeys + turn.stableId
                                                    },
                                                )
                                            }
                                        }
                                        if (turn.userPrompt != null) {
                                            item(
                                                key = "${session.address}#turn#${turn.stableId}#prompt",
                                                contentType = TerminalSemanticBlock.UserPromptBlock::class,
                                            ) {
                                                ReaderBlock(
                                                    block = turn.userPrompt,
                                                    stateKey = "${session.address}#t#${turn.stableId}#prompt",
                                                    isSequenceBusy = isSequenceBusy,
                                                    onSubmitAgyAskAnswer = onSubmitAgyAskAnswer,
                                                    onNavigateAgyAsk = onNavigateAgyAsk,
                                                    onCopy = { clipboard.setText(AnnotatedString(it)) },
                                                )
                                            }
                                        }
                                        val slices = slicedByTurnKey[turn.stableId].orEmpty()
                                        itemsIndexed(
                                            items = slices,
                                            key = { _, slice -> "${session.address}#t#${turn.stableId}#${slice.subKey}" },
                                            contentType = { _, slice -> slice.block::class },
                                        ) { _, slice ->
                                            val block = slice.block
                                            val showTurnChangedFilesFooter =
                                                slice.isLastInTurn &&
                                                    turn.changedFiles.isNotEmpty() &&
                                                    !turn.isRunning &&
                                                    block !is TerminalSemanticBlock.ToolGroupBlock &&
                                                    block !is TerminalSemanticBlock.AskCardBlock
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                ReaderBlock(
                                                    block = block,
                                                    stateKey = "${session.address}#t#${turn.stableId}#${slice.subKey}",
                                                    isSequenceBusy = isSequenceBusy,
                                                    stepOutputs = transcriptState?.stepOutputs.orEmpty(),
                                                    loadingSteps = transcriptState?.loadingSteps.orEmpty(),
                                                    onLoadStepOutput = onLoadTranscriptStepOutput,
                                                    onSubmitAgyAskAnswer = onSubmitAgyAskAnswer,
                                                    onNavigateAgyAsk = onNavigateAgyAsk,
                                                    onCopy = { clipboard.setText(AnnotatedString(it)) },
                                                )
                                                if (showTurnChangedFilesFooter) {
                                                    TurnChangedFilesFooter(
                                                        files = turn.changedFiles,
                                                        onCopy = { clipboard.setText(AnnotatedString(it)) },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (liveWorkingActivity != null) {
                                item(key = "live_working", contentType = "live_working") {
                                    val expandPayload = if (snapshot.dialect == TerminalDialect.CODEX) "ctrl+t" else "ctrl+o"
                                    LiveWorkingActivityCard(
                                        activity = liveWorkingActivity,
                                        startedAtMs = workingStartedAtMs,
                                        expandLabel = if (snapshot.dialect == TerminalDialect.CODEX) "展开 ^T" else "详情 ^O",
                                        onExpand = { onSendSpecialKey(expandPayload) },
                                    )
                                }
                            }
                            if (hasPendingReceiptItem) {
                                item(key = "pending_receipt", contentType = "receipt") {
                                    dispatchedReceipt?.let { SentBubble(it.text) }
                                }
                            }
                            itemsIndexed(
                                items = queuedPrompts,
                                key = { _, item -> "queued_bubble#${item.id}" },
                                contentType = { _, _ -> "queued_bubble" },
                            ) { idx, item ->
                                QueuedPromptBubble(index = idx + 1, item = item)
                            }
                            item(key = "bottom_anchor", contentType = "anchor") {
                                Spacer(Modifier.height(1.dp))
                            }
                        }
                    }
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val innerWidthDp = (maxWidth - 24.dp).value.coerceAtLeast(240f)
                        val baseFont = if (curCols in 1..92) (innerWidthDp / (curCols * 0.675f)).coerceIn(7.2f, 15f) else 10.5f
                        val fontSp = (baseFont + fontZoomDeltaSp).coerceIn(6.8f, 18f)
                        val scrollMod =
                            if (softWrapLines) {
                                Modifier.fillMaxSize().verticalScroll(rawVScroll).padding(horizontal = 12.dp, vertical = 10.dp)
                            } else {
                                Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rawVScroll)
                                    .horizontalScroll(rawHScroll, enabled = canRawScrollHorizontally)
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            }
                        Box(modifier = scrollMod) {
                            SelectionContainer {
                                Text(
                                    text = styledScreen,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = fontSp.sp,
                                    lineHeight = (fontSp * 1.32f).sp,
                                    softWrap = softWrapLines,
                                )
                            }
                        }
                    }
                    if (!softWrapLines && showRightHint) {
                        Row(
                            modifier =
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 10.dp, end = 12.dp)
                                    .clip(HerdrShapes.Pill)
                                    .background(HerdrColors.Surface)
                                    .border(0.75.dp, HerdrColors.Border, HerdrShapes.Pill)
                                    .clickable(role = Role.Button) {
                                        scope.launch {
                                            val target = (rawHScroll.value + 320).coerceAtMost(rawHScroll.maxValue)
                                            rawHScroll.animateScrollTo(target)
                                        }
                                    }.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("右侧还有内容", style = HerdrType.Caption, color = HerdrColors.Muted)
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = HerdrColors.Muted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                if (isScrolledUp) {
                    Row(
                        modifier =
                            Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp)
                                .shadow(4.dp, HerdrShapes.Pill)
                                .clip(HerdrShapes.Pill)
                                .background(HerdrColors.Surface)
                                .border(0.75.dp, HerdrColors.Border, HerdrShapes.Pill)
                                .clickable(role = Role.Button) {
                                    followBottom = true
                                    scope.launch {
                                        isProgrammaticScroll = true
                                        try {
                                            if (readerMode) {
                                                val firstVisible = readerListState.firstVisibleItemIndex
                                                if (readerAnchorIndex - firstVisible > 18) {
                                                    readerListState.scrollToItem(readerAnchorIndex)
                                                } else {
                                                    readerListState.animateScrollToItem(readerAnchorIndex)
                                                }
                                            } else {
                                                rawVScroll.animateScrollTo(rawVScroll.maxValue)
                                                lastProgrammaticTarget = rawVScroll.value
                                            }
                                        } finally {
                                            isProgrammaticScroll = false
                                        }
                                    }
                                }.padding(start = 10.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.KeyboardArrowDown, null, tint = HerdrColors.Accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("最新", style = HerdrType.Caption, color = HerdrColors.Foreground, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // ---------------- Agy Sequence Strip & Modal Host + Composer ----------------
            val activeAgyState = snapshot.agyState
            val isAgyDialect =
                snapshot.dialect == TerminalDialect.ANTIGRAVITY ||
                    summary?.agentApp.equals("antigravity", ignoreCase = true) ||
                    summary?.agentApp.equals("agy", ignoreCase = true) ||
                    activeAgyState != null
            val activeModal = activeAgyState?.activeSlashModal
            val activeBtw = activeAgyState?.activeBtwCard
            val showBtwCard = activeBtw != null || (isViewingBtwHistory && btwHistory.isNotEmpty())
            if (isSequenceBusy || showBtwCard || activeModal != null || queuedPrompts.isNotEmpty()) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (queuedPrompts.isNotEmpty()) {
                        QueuedPromptsTray(
                            items = queuedPrompts,
                            liveStatus = effectiveStatus,
                            onSendNow = onSendQueuedPromptNow,
                            onEdit = onEditQueuedPrompt,
                            onMoveToTop = onMoveQueuedPromptToTop,
                            onRemove = onRemoveQueuedPrompt,
                        )
                    }
                    if (sequenceStatus != null && sequenceStatus.address == session.address) {
                        SequenceStatusStrip(
                            status = sequenceStatus,
                            onCancel = onCancelSequence,
                        )
                    }
                    if (showBtwCard) {
                        AgyBtwCardComposable(
                            liveCard = activeBtw,
                            historyTurns = btwHistory,
                            isHistoryPreviewOnly = activeBtw == null && isViewingBtwHistory,
                            isBusy = isSequenceBusy,
                            compactViewport = isCompactViewport,
                            onFollowUpFocusChanged = { btwFollowUpFocused = it },
                            onCopyText = { text ->
                                clipboard.setText(AnnotatedString(text))
                            },
                            onToggleExpand = {
                                followBottom = true
                                onToggleAgyBtwExpand()
                            },
                            onFollowUp = { q ->
                                followBottom = true
                                onSendAgyBtwQuestion(q)
                            },
                            onDismiss = onDismissAgyBtw,
                        )
                    }
                    if (activeModal != null) {
                        AgySlashModalHostCard(
                            modal = activeModal,
                            isBusy = isSequenceBusy,
                            onSelectItem = { index, confirmEnter, title ->
                                onSelectAgyModalItem(activeModal.kind, index, confirmEnter, title)
                            },
                            onStepValue = { index, moveRight, label ->
                                onStepAgyModalValue(activeModal.kind, index, moveRight, label)
                            },
                            onSwitchTab = { forward ->
                                onSwitchAgyModalTab(activeModal.kind, forward)
                            },
                            onFilter = { query ->
                                onFilterAgyModal(activeModal.kind, query)
                            },
                            onSendRawKey = { rawKey ->
                                onSendAgyModalKey(activeModal.kind, rawKey, true)
                            },
                            onClose = onCloseAgyModal,
                        )
                    }
                }
            }
            val collapseAuxComposerRows = isCompactViewport && (showBtwCard || activeModal != null)
            val compactComposerPadding = isCompactViewport && (showBtwCard || btwFollowUpFocused)
            Column(
                modifier =
                    Modifier.fillMaxWidth().padding(
                        start = 12.dp,
                        end = 12.dp,
                        top = if (compactComposerPadding) 2.dp else 6.dp,
                        bottom = if (compactComposerPadding) 6.dp else 10.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(if (compactComposerPadding) 4.dp else 8.dp),
            ) {
                if (!collapseAuxComposerRows) {
                    if (quickActions.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            quickActions.forEach { action ->
                                QuickChip(action) { dispatch(action) }
                            }
                        }
                    }

                    HerdrAnimatedVisibility(visible = showKeys) {
                        val row1 = listOf("left" to "←", "up" to "↑", "down" to "↓", "right" to "→", "space" to "␣", "enter" to "⏎")
                        val row2 =
                            listOf(
                                "esc" to "Esc",
                                "tab" to "Tab",
                                "shift+tab" to "⇧Tab",
                                "ctrl+o" to "^O",
                                "ctrl+t" to "^T",
                                "ctrl+c" to "^C",
                            )
                        val keyShape = RoundedCornerShape(9.dp)
                        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                row1.forEach { (wire, label) ->
                                    Box(
                                        modifier =
                                            Modifier
                                                .weight(1f)
                                                .heightIn(min = 38.dp)
                                                .fillMaxHeight()
                                                .clip(keyShape)
                                                .background(HerdrColors.Surface)
                                                .border(0.75.dp, HerdrColors.Border, keyShape)
                                                .clickable(role = Role.Button) {
                                                    followBottom = true
                                                    onSendSpecialKey(wire)
                                                }.padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            label,
                                            style = HerdrType.Body,
                                            fontFamily = FontFamily.Monospace,
                                            color = HerdrColors.Foreground,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                row2.forEach { (wire, label) ->
                                    val danger = wire == "ctrl+c"
                                    Box(
                                        modifier =
                                            Modifier
                                                .weight(1f)
                                                .heightIn(min = 36.dp)
                                                .fillMaxHeight()
                                                .clip(keyShape)
                                                .background(if (danger) HerdrColors.BlockedSubtle else HerdrColors.Surface)
                                                .border(
                                                    0.75.dp,
                                                    if (danger) HerdrColors.Blocked.copy(alpha = 0.35f) else HerdrColors.Border,
                                                    keyShape,
                                                ).clickable(role = Role.Button) {
                                                    followBottom = true
                                                    if (danger) onInterrupt() else onSendSpecialKey(wire)
                                                }.padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            label,
                                            style = HerdrType.Caption,
                                            fontFamily = FontFamily.Monospace,
                                            color = if (danger) HerdrColors.Blocked else HerdrColors.Foreground,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val modeTag = activeAgyState?.agentMode?.label
                WorkbenchComposer(
                    sessionAddress = session.address,
                    targetLabel = summary.address.substringAfterLast('/'),
                    initialDraft = draftText,
                    draftRevision = draftRevision,
                    sendStatus = composerSendStatus,
                    stagedAttachments = stagedAttachments,
                    focusRequester = inputFocusRequester,
                    isAgyDialect = isAgyDialect,
                    modeTag = modeTag,
                    showSlashCenter = showSlashCenter,
                    onOpenSlashCenter = { showSlashCenter = true },
                    showKeys = showKeys,
                    onToggleKeys = { showKeys = !showKeys },
                    isSequenceBusy = isSequenceBusy,
                    isAgentWorking = (effectiveStatus == AgentStateWord.WORKING && isAgentTui),
                    hasQueuedPrompts = queuedPrompts.isNotEmpty(),
                    onRunAgySlashCommand = { cmdText, expectModal ->
                        followBottom = true
                        onRunAgySlashCommand(cmdText, expectModal)
                    },
                    onSendAgyBtwQuestion = { q ->
                        followBottom = true
                        onSendAgyBtwQuestion(q)
                    },
                    onUpdateDraft = onUpdateDraft,
                    onClearSendError = onClearComposerSendError,
                    onPickImages = {
                        imagePickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    onRemoveAttachment = onRemoveAttachment,
                    onSubmitLine = { text ->
                        followBottom = true
                        onSendLine(text, false)
                    },
                    onSubmitWithAttachments = { text, submitWithEnter ->
                        followBottom = true
                        onSendSubmission(text, isAgentTui, submitWithEnter)
                    },
                    onEnqueuePrompt = { text, mode ->
                        followBottom = true
                        onEnqueuePrompt(text, isAgentTui, mode)
                    },
                    onSubmitEmpty = {
                        followBottom = true
                        onSendSpecialKey("enter")
                    },
                )
            }
        }
        AgySlashCommandCenterSheet(
            visible = showSlashCenter,
            agyState = snapshot.agyState,
            isBusy = isSequenceBusy,
            btwHistoryCount = btwHistory.size,
            onOpenBtwHistory = onOpenBtwHistory,
            onDismiss = { showSlashCenter = false },
            onCycleModeTo = { targetMode ->
                showSlashCenter = false
                onCycleAgyModeTo(targetMode)
            },
            onRunCommand = { cmdText, expectModal ->
                showSlashCenter = false
                followBottom = true
                onRunAgySlashCommand(cmdText, expectModal)
            },
        )
        TerminalQuickSwitcherSheet(
            visible = showTerminalSheet,
            terminals = switchList,
            currentAddress = summary.address,
            acknowledgedDoneTurns = acknowledgedDoneTurns,
            onSelectTerminal = { target ->
                showTerminalSheet = false
                if (target.address != summary.address) {
                    onSwitchTerminal(target)
                }
            },
            onDismiss = { showTerminalSheet = false },
        )
        TurnDirectorySheet(
            visible = showTurnSheet,
            turns = turns,
            activeTurnIndex = visibleTurnIndex,
            turnNumberOffset = turnNumberOffset,
            totalDisplayTurns = totalDisplayTurns,
            collapsedTurnKeys = collapsedTurnKeys,
            hasLoadEarlier = hasLoadEarlierBanner,
            isLoadingEarlier = transcriptState?.isLoadingEarlier == true,
            onLoadEarlier = onLoadEarlierTranscript,
            onJumpToTurn = { targetTurn ->
                showTurnSheet = false
                userToggledCollapse = true
                manualCollapsedTurnKeys = collapsedTurnKeys - targetTurn.stableId
                val targetItem = turnStartItemIndices[targetTurn.stableId] ?: 0
                followBottom = targetTurn.stableId == turns.lastOrNull()?.stableId
                scope.launch {
                    isProgrammaticScroll = true
                    try {
                        if (kotlin.math.abs(targetItem - readerListState.firstVisibleItemIndex) > 16) {
                            readerListState.scrollToItem(targetItem)
                        } else {
                            readerListState.animateScrollToItem(targetItem)
                        }
                    } finally {
                        isProgrammaticScroll = false
                    }
                }
            },
            onToggleCollapseOlder = {
                userToggledCollapse = true
                val older =
                    turns
                        .dropLast(1)
                        .filter { !it.hasInteractiveCard && !it.isRunning }
                        .map { it.stableId }
                        .toSet()
                val hasAnyCollapsed = older.any { it in collapsedTurnKeys }
                manualCollapsedTurnKeys = if (hasAnyCollapsed) emptySet() else older
            },
            onDismiss = { showTurnSheet = false },
        )
    }
}

@Composable
private fun WorkbenchComposer(
    sessionAddress: String,
    targetLabel: String,
    initialDraft: String,
    draftRevision: Long,
    sendStatus: ComposerSendStatus,
    stagedAttachments: List<StagedImageAttachment>,
    focusRequester: FocusRequester,
    isAgyDialect: Boolean,
    modeTag: String?,
    showSlashCenter: Boolean,
    onOpenSlashCenter: () -> Unit,
    showKeys: Boolean,
    onToggleKeys: () -> Unit,
    isSequenceBusy: Boolean,
    isAgentWorking: Boolean = false,
    hasQueuedPrompts: Boolean = false,
    onRunAgySlashCommand: (String, AgySlashModalKind?) -> Unit,
    onSendAgyBtwQuestion: (String) -> Unit,
    onUpdateDraft: (String) -> Unit,
    onClearSendError: () -> Unit,
    onPickImages: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onSubmitLine: (String) -> Unit,
    onSubmitWithAttachments: (String, Boolean) -> Unit,
    onEnqueuePrompt: (String, QueuedDispatchMode) -> Unit,
    onSubmitEmpty: () -> Unit,
) {
    var localDraft by remember(sessionAddress) { mutableStateOf(initialDraft) }
    val latestDraft by rememberUpdatedState(localDraft)
    val latestOnUpdateDraft by rememberUpdatedState(onUpdateDraft)
    val isSending = sendStatus is ComposerSendStatus.Sending

    // Apply external programmatic draft updates (queue edit handoff, post-send clear, failure recovery)
    // only when draftRevision changes, preserving IME composition and cursor stability during typing.
    LaunchedEffect(sessionAddress, draftRevision) {
        if (localDraft != initialDraft) {
            localDraft = initialDraft
        }
    }

    DisposableEffect(sessionAddress) {
        onDispose {
            latestOnUpdateDraft(latestDraft)
        }
    }

    val anyUploading = stagedAttachments.any { it.uploading }
    val hasReadyAttachments = stagedAttachments.any { !it.remotePath.isNullOrBlank() }

    fun matchedSlashSpec(rawText: String): AgySlashCatalog.SlashCommandSpec? {
        val trimmed = rawText.trim()
        if (!isAgyDialect || !trimmed.startsWith("/") || '\n' in trimmed) return null
        val cmdToken = trimmed.substringBefore(' ')
        return AgySlashCatalog.allCommands.firstOrNull { it.cmd.equals(cmdToken, ignoreCase = true) }
    }

    val isQueueableInput =
        (localDraft.isNotBlank() || hasReadyAttachments) &&
            !anyUploading &&
            !isSending &&
            matchedSlashSpec(localDraft) == null

    fun submitImmediate() {
        if (isSending) return
        if (anyUploading) {
            onSubmitWithAttachments(localDraft, true)
            return
        }
        val currentText = localDraft
        if (hasReadyAttachments) {
            onUpdateDraft(currentText)
            onSubmitWithAttachments(currentText, true)
        } else if (currentText.isNotBlank()) {
            val trimmed = currentText.trim()
            val matchedSpec = matchedSlashSpec(currentText)
            if (matchedSpec != null && matchedSpec.cmd.equals("/btw", ignoreCase = true)) {
                val btwQuestion = trimmed.drop(4).trim()
                if (btwQuestion.isEmpty()) {
                    localDraft = "/btw "
                    onUpdateDraft("/btw ")
                    onSendAgyBtwQuestion("")
                } else {
                    localDraft = ""
                    onUpdateDraft("")
                    onSendAgyBtwQuestion(btwQuestion)
                }
                return
            }
            if (matchedSpec != null && !isSequenceBusy) {
                localDraft = ""
                onUpdateDraft("")
                val expectModal = if (' ' !in trimmed) matchedSpec.modalKind else null
                onRunAgySlashCommand(trimmed, expectModal)
            } else {
                onUpdateDraft(currentText)
                onSubmitLine(currentText)
            }
        } else {
            onSubmitEmpty()
        }
    }

    fun submitEnqueue(mode: QueuedDispatchMode = QueuedDispatchMode.FOLLOW_UP) {
        if (isSending) return
        val textToQueue = localDraft
        onUpdateDraft(textToQueue)
        onEnqueuePrompt(textToQueue, mode)
    }

    fun submit() {
        if (isSending) return
        if (isAgentWorking && isQueueableInput) {
            submitEnqueue(QueuedDispatchMode.FOLLOW_UP)
        } else {
            submitImmediate()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (isAgyDialect && localDraft.startsWith("/") && '\n' !in localDraft) {
            val firstWord = localDraft.trimStart().substringBefore(' ')
            val exactSpec =
                remember(firstWord) {
                    AgySlashCatalog.allCommands.firstOrNull { it.cmd.equals(firstWord, ignoreCase = true) }
                }
            val matchedCommands =
                remember(firstWord) {
                    AgySlashCatalog.allCommands
                        .filter { it.cmd.startsWith(firstWord, ignoreCase = true) }
                        .take(8)
                }
            if (matchedCommands.isNotEmpty() || exactSpec != null) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (exactSpec != null && exactSpec.cmd.equals("/btw", ignoreCase = true)) {
                        HerdrAdaptiveChip(
                            background = HerdrColors.AccentSubtle,
                            minHeight = HerdrType.MinHeight.CompactChip,
                        ) {
                            Text(
                                text = "/btw <问题> · 补全问题后点击发送",
                                style = HerdrType.Caption,
                                color = HerdrColors.Accent,
                            )
                        }
                    } else if (exactSpec != null && exactSpec.cmd.equals("/model", ignoreCase = true)) {
                        HerdrAdaptiveChip(
                            background = HerdrColors.AccentSubtle,
                            minHeight = HerdrType.MinHeight.CompactChip,
                            enabled = !isSequenceBusy,
                            onClick = {
                                localDraft = ""
                                onUpdateDraft("")
                                onRunAgySlashCommand(exactSpec.cmd, exactSpec.modalKind)
                            },
                        ) {
                            Text(
                                text = "/model 打开模型面板",
                                style = HerdrType.Caption,
                                color = HerdrColors.Accent,
                            )
                        }
                        HerdrAdaptiveChip(
                            background = HerdrColors.Raised,
                            minHeight = HerdrType.MinHeight.CompactChip,
                            enabled = !isSequenceBusy,
                            onClick = {
                                if (!localDraft.startsWith("/model ")) {
                                    localDraft = "/model "
                                }
                            },
                        ) {
                            Text(
                                text = "/model 指定别名…",
                                style = HerdrType.Caption,
                                color = HerdrColors.Foreground,
                            )
                        }
                    } else if (exactSpec != null && exactSpec.quickParams.isNotEmpty()) {
                        if (exactSpec.modalKind != null) {
                            HerdrAdaptiveChip(
                                background = HerdrColors.AccentSubtle,
                                minHeight = HerdrType.MinHeight.CompactChip,
                                enabled = !isSequenceBusy,
                                onClick = {
                                    localDraft = ""
                                    onUpdateDraft("")
                                    onRunAgySlashCommand(exactSpec.cmd, exactSpec.modalKind)
                                },
                            ) {
                                Text(
                                    text = "${exactSpec.cmd} 面板",
                                    style = HerdrType.Caption,
                                    color = HerdrColors.Accent,
                                )
                            }
                        }
                        exactSpec.quickParams.forEach { param ->
                            HerdrAdaptiveChip(
                                background = HerdrColors.Raised,
                                minHeight = HerdrType.MinHeight.CompactChip,
                                enabled = !isSequenceBusy,
                                onClick = {
                                    localDraft = ""
                                    onUpdateDraft("")
                                    onRunAgySlashCommand("${exactSpec.cmd} $param", null)
                                },
                            ) {
                                Text(
                                    text = "${exactSpec.cmd} $param",
                                    style = HerdrType.Caption,
                                    color = HerdrColors.Foreground,
                                )
                            }
                        }
                    } else {
                        matchedCommands.forEach { spec ->
                            val directModal =
                                spec.modalKind != null &&
                                    spec.quickParams.isEmpty() &&
                                    spec.cmd != "/btw" &&
                                    (!spec.acceptsFreeTextArg || spec.cmd == "/model") &&
                                    !spec.requiresConfirm
                            HerdrAdaptiveChip(
                                background = HerdrColors.Raised,
                                minHeight = HerdrType.MinHeight.CompactChip,
                                enabled = !isSequenceBusy,
                                onClick = {
                                    if (directModal) {
                                        localDraft = ""
                                        onUpdateDraft("")
                                        onRunAgySlashCommand(spec.cmd, spec.modalKind)
                                    } else {
                                        localDraft = if (spec.requiresConfirm) spec.cmd else "${spec.cmd} "
                                    }
                                },
                            ) {
                                Text(
                                    text = spec.cmd,
                                    style = HerdrType.Caption,
                                    color = HerdrColors.Accent,
                                )
                                Text(
                                    text = spec.title,
                                    style = HerdrType.Caption,
                                    color = HerdrColors.Muted,
                                )
                            }
                        }
                    }
                }
            }
        }

        val podShape = RoundedCornerShape(18.dp)
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .shadow(if (HerdrColors.IsLight) 2.dp else 0.dp, podShape)
                    .clip(podShape)
                    .background(HerdrColors.Surface)
                    .border(0.85.dp, HerdrColors.InputBorder, podShape)
                    .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HerdrAnimatedVisibility(visible = stagedAttachments.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier =
                            Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        stagedAttachments.forEach { att ->
                            val bg = if (att.error != null) HerdrColors.BlockedSubtle else HerdrColors.Raised
                            val fg = if (att.error != null) HerdrColors.Blocked else HerdrColors.Foreground
                            Row(
                                modifier =
                                    Modifier
                                        .heightIn(min = HerdrType.MinHeight.CompactChip)
                                        .clip(HerdrShapes.Small)
                                        .background(bg)
                                        .padding(start = 8.dp, end = 5.dp, top = 3.dp, bottom = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                if (att.uploading) {
                                    StatusDot(
                                        color = HerdrColors.Working,
                                        size = 6.dp,
                                        pulsing = true,
                                        shape = StatusIndicatorShape.DOUBLE_RING,
                                        contentDescription = "附件上传中",
                                    )
                                } else {
                                    Icon(
                                        HerdrIcons.Paperclip,
                                        contentDescription = null,
                                        tint = fg,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                                val label =
                                    when {
                                        att.uploading -> "上传中 ${att.displayName}"
                                        att.error != null -> "失败 ${att.displayName}"
                                        else -> "${att.displayName} · ${(att.sizeBytes / 1024).coerceAtLeast(1)}K"
                                    }
                                Text(
                                    text = label,
                                    style = HerdrType.Caption,
                                    color = fg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                HerdrCompactActionTarget(
                                    contentDescription = "移除附件 ${att.displayName}",
                                    minSize = 24.dp,
                                    onClick = { onRemoveAttachment(att.id) },
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = null,
                                        tint = HerdrColors.Muted,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (hasReadyAttachments && !anyUploading && !isSending) {
                        HerdrAdaptiveChip(
                            background = HerdrColors.AccentSubtle,
                            minHeight = HerdrType.MinHeight.CompactChip,
                            shape = HerdrShapes.Small,
                            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp),
                            onClick = {
                                val textToFill = localDraft
                                onUpdateDraft(textToFill)
                                onSubmitWithAttachments(textToFill, false)
                            },
                        ) {
                            Text(
                                text = "仅填入",
                                style = HerdrType.Caption,
                                color = HerdrColors.Accent,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            HerdrAnimatedVisibility(visible = isQueueableInput && (isAgentWorking || hasQueuedPrompts)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (isAgentWorking) {
                        Text(
                            "Agent 运行中 · 发送将加入续发队列",
                            style = HerdrType.Caption,
                            color = HerdrColors.Working,
                        )
                        Row(
                            modifier =
                                Modifier
                                    .clip(HerdrShapes.Pill)
                                    .background(HerdrColors.AccentSubtle)
                                    .clickable(role = Role.Button) { submitImmediate() }
                                    .padding(horizontal = 9.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(HerdrIcons.Bolt, null, tint = HerdrColors.Accent, modifier = Modifier.size(12.dp))
                            Text(
                                "立即插话",
                                style = HerdrType.Caption,
                                color = HerdrColors.Accent,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    } else if (hasQueuedPrompts) {
                        Row(
                            modifier =
                                Modifier
                                    .clip(HerdrShapes.Pill)
                                    .background(HerdrColors.WorkingSubtle)
                                    .clickable(role = Role.Button) { submitEnqueue(QueuedDispatchMode.FOLLOW_UP) }
                                    .padding(horizontal = 9.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(HerdrIcons.ClockQueue, null, tint = HerdrColors.Working, modifier = Modifier.size(12.dp))
                            Text(
                                "加入待发队列",
                                style = HerdrType.Caption,
                                color = HerdrColors.Working,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            val composerPlaceholder =
                when {
                    hasReadyAttachments -> "补充图片说明，或直接发送"
                    isAgentWorking -> "预设下一条指令（本轮结束后自动发送）"
                    else -> "给 $targetLabel 下达指令"
                }

            HerdrAnimatedVisibility(visible = sendStatus is ComposerSendStatus.Failed) {
                val failedMsg = (sendStatus as? ComposerSendStatus.Failed)?.message.orEmpty()
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(HerdrShapes.Small)
                            .background(HerdrColors.BlockedSubtle)
                            .semantics { liveRegion = LiveRegionMode.Assertive }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "发送失败：$failedMsg",
                        style = HerdrType.Caption,
                        color = HerdrColors.Blocked,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "重试",
                        style = HerdrType.Caption,
                        color = HerdrColors.Accent,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(role = Role.Button) { submitImmediate() },
                    )
                    HerdrCompactActionTarget(
                        contentDescription = "关闭错误提示",
                        onClick = onClearSendError,
                        minSize = 24.dp,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            tint = HerdrColors.Muted,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 24.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (localDraft.isEmpty()) {
                    OneLine(composerPlaceholder, HerdrType.Body.copy(lineHeight = 21.sp), HerdrColors.Dim)
                }
                BasicTextField(
                    value = localDraft,
                    onValueChange = { next ->
                        localDraft = next
                        onUpdateDraft(next)
                    },
                    singleLine = false,
                    maxLines = 5,
                    textStyle = HerdrType.Body.copy(color = HerdrColors.Foreground, lineHeight = 21.sp),
                    cursorBrush = SolidColor(HerdrColors.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submit() }),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .semantics { contentDescription = composerPlaceholder },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(HerdrColors.Raised.copy(alpha = 0.7f))
                            .clickable(role = Role.Button, onClick = onPickImages),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(HerdrIcons.ImageFrame, "上传图片", tint = HerdrColors.Muted, modifier = Modifier.size(17.dp))
                }
                if (isAgyDialect) {
                    HerdrAdaptiveChip(
                        background = if (showSlashCenter) HerdrColors.AccentSubtle else HerdrColors.Raised,
                        minHeight = HerdrType.MinHeight.CompactChip,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        onClick = onOpenSlashCenter,
                    ) {
                        Icon(
                            HerdrIcons.SlashCommand,
                            contentDescription = "斜杠命令",
                            tint = if (showSlashCenter) HerdrColors.Accent else HerdrColors.Muted,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = modeTag ?: "命令",
                            style = HerdrType.Caption.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                            color = if (showSlashCenter) HerdrColors.Accent else HerdrColors.Foreground,
                            maxLines = 1,
                        )
                    }
                }
                HerdrAdaptiveChip(
                    background = if (showKeys) HerdrColors.AccentSubtle else Color.Transparent,
                    minHeight = HerdrType.MinHeight.CompactChip,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    onClick = onToggleKeys,
                ) {
                    Icon(
                        HerdrIcons.Keyboard,
                        contentDescription = "快捷键",
                        tint = if (showKeys) HerdrColors.Accent else HerdrColors.Muted,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "按键",
                        style = HerdrType.Caption.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                        color = if (showKeys) HerdrColors.Accent else HerdrColors.Muted,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.weight(1f))
                val canSend = localDraft.isNotBlank() || hasReadyAttachments
                val queueSendStyle = canSend && isAgentWorking && isQueueableInput
                val sendDescription =
                    when {
                        isSending -> "正在发送"
                        queueSendStyle -> "加入队列"
                        canSend -> "发送"
                        else -> "发送回车"
                    }
                HerdrCompactActionTarget(
                    contentDescription = sendDescription,
                    onClick = { submit() },
                    enabled = !isSending,
                    minSize = 34.dp,
                    shape = CircleShape,
                    background =
                        when {
                            isSending -> HerdrColors.Raised
                            queueSendStyle -> HerdrColors.Working
                            canSend -> HerdrColors.Accent
                            else -> HerdrColors.Raised
                        },
                    clearChildSemantics = true,
                ) {
                    if (isSending) {
                        StatusDot(HerdrColors.Working, 8.dp, pulsing = true)
                    } else if (queueSendStyle) {
                        Icon(HerdrIcons.ClockQueue, contentDescription = null, tint = HerdrColors.OnAccent, modifier = Modifier.size(16.dp))
                    } else if (canSend) {
                        Icon(HerdrIcons.ArrowUp, contentDescription = null, tint = HerdrColors.OnAccent, modifier = Modifier.size(17.dp))
                    } else {
                        Text("⏎", color = HerdrColors.Muted, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun RawToolChip(
    label: String,
    selected: Boolean,
    tint: Color? = null,
    onClick: () -> Unit,
) {
    HerdrAdaptiveChip(
        background = if (selected) HerdrColors.AccentSubtle else HerdrColors.Raised,
        minHeight = HerdrType.MinHeight.ToolChip,
        shape = HerdrShapes.Pill,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp),
        onClick = onClick,
    ) {
        Text(
            label,
            style = HerdrType.Caption,
            color = tint ?: if (selected) HerdrColors.Accent else HerdrColors.Foreground,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

@Composable
private fun QuickChip(
    action: QuickReplyAction,
    onClick: () -> Unit,
) {
    val trimmed = action.label.trim()
    val (prefixIcon, displayLabel) =
        when {
            trimmed.startsWith("■ ") -> HerdrIcons.StopSquare to trimmed.removePrefix("■ ").trim()
            trimmed.startsWith("✕ ") -> Icons.Default.Close to trimmed.removePrefix("✕ ").trim()
            trimmed.startsWith("✓ ") -> Icons.Default.Check to trimmed.removePrefix("✓ ").trim()
            else -> null to trimmed.removePrefix("⏎ ").removePrefix("⇄ ").trim()
        }
    val (bg, fg, borderCol) =
        when {
            action.isPrimary -> Triple(HerdrColors.AccentSubtle, HerdrColors.Accent, HerdrColors.Accent.copy(alpha = 0.3f))
            action.isDanger -> Triple(HerdrColors.BlockedSubtle, HerdrColors.Blocked, HerdrColors.Blocked.copy(alpha = 0.35f))
            else -> Triple(HerdrColors.Surface, HerdrColors.Foreground, HerdrColors.Border)
        }
    HerdrAdaptiveChip(
        background = bg,
        minHeight = HerdrType.MinHeight.ToolChip,
        shape = HerdrShapes.Pill,
        borderWidth = 0.75.dp,
        borderColor = borderCol,
        contentPadding =
            PaddingValues(
                start = if (prefixIcon != null) 10.dp else 12.dp,
                end = 12.dp,
                top = 5.dp,
                bottom = 5.dp,
            ),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        onClick = onClick,
    ) {
        if (prefixIcon != null) {
            Icon(prefixIcon, contentDescription = null, tint = fg, modifier = Modifier.size(12.dp))
        }
        Text(
            displayLabel,
            style = HerdrType.Label.copy(fontSize = 12.sp),
            color = fg,
            fontWeight = if (action.isPrimary || action.isDanger) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun SentBubble(text: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Spacer(Modifier.width(48.dp))
        Column(
            modifier =
                Modifier
                    .clip(RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp))
                    .background(HerdrColors.Raised)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Check, null, tint = HerdrColors.Done, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text("已发送 · 等待 Agent 响应", style = HerdrType.Caption, color = HerdrColors.Done)
            }
            Spacer(Modifier.height(4.dp))
            Text(text, style = HerdrType.Body, color = HerdrColors.Foreground)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReaderBlock(
    block: TerminalSemanticBlock,
    stateKey: String,
    isSequenceBusy: Boolean,
    stepOutputs: Map<Int, String> = emptyMap(),
    loadingSteps: Set<Int> = emptySet(),
    onLoadStepOutput: (Int) -> Unit = {},
    onSubmitAgyAskAnswer: (questionIndex: Int, selectedNumbers: Set<Int>, writeInText: String?) -> Unit,
    onNavigateAgyAsk: (AskNavDirection, Int) -> Unit,
    onCopy: (String) -> Unit,
) {
    when (block) {
        is TerminalSemanticBlock.SessionHeaderBlock -> {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(HerdrShapes.Block)
                        .background(HerdrColors.Surface)
                        .border(1.dp, HerdrColors.Border, HerdrShapes.Block)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusDot(HerdrColors.Done, 7.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = block.agentTitle,
                        style = HerdrType.Label,
                        color = HerdrColors.Foreground,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier =
                            Modifier
                                .clip(HerdrShapes.Pill)
                                .background(HerdrColors.DoneSubtle)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "已就绪",
                            style = HerdrType.Caption,
                            color = HerdrColors.Done,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
                if (!block.modelOrRole.isNullOrBlank()) {
                    Box(
                        modifier =
                            Modifier
                                .clip(HerdrShapes.Small)
                                .background(HerdrColors.Raised)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = block.modelOrRole,
                            style = HerdrType.Caption,
                            color = HerdrColors.Foreground,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (!block.accountOrPlan.isNullOrBlank()) {
                    OneLine(block.accountOrPlan, HerdrType.Caption, HerdrColors.Muted)
                }
                block.details.forEach { detail ->
                    OneLine(detail, HerdrType.Caption, HerdrColors.Muted)
                }
                val hint =
                    if (block.agentTitle.contains("Antigravity", ignoreCase = true)) {
                        "在下方输入首条指令，或点「/」调用斜杠命令"
                    } else {
                        "在下方输入首条指令即可开始对话"
                    }
                Text(hint, style = HerdrType.Caption, color = HerdrColors.Dim)
            }
        }
        is TerminalSemanticBlock.AskCardBlock -> {
            AgyAskCardComposable(
                card = block.card,
                isBusy = isSequenceBusy,
                onSubmitAnswer = onSubmitAgyAskAnswer,
                onNavigate = onNavigateAgyAsk,
            )
        }
        is TerminalSemanticBlock.UserPromptBlock -> {
            val (from, body) = remember(block.text) { splitHcPrompt(block.text) }
            val lineCount = remember(body) { body.count { it == '\n' } + 1 }
            val isLongPrompt = remember(body, lineCount) { body.length > 600 || lineCount > 10 }
            var promptExpanded by remember(stateKey, body) { mutableStateOf(false) }
            val userBubbleShape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp)
            val userBubbleBg = if (HerdrColors.IsLight) HerdrColors.AccentSubtle else HerdrColors.Raised
            val userBubbleBorder =
                if (HerdrColors.IsLight) {
                    HerdrColors.Accent.copy(alpha = 0.22f)
                } else {
                    HerdrColors.Border
                }
            Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
                Spacer(Modifier.width(48.dp))
                Column(
                    modifier =
                        Modifier
                            .clip(userBubbleShape)
                            .background(userBubbleBg)
                            .border(0.75.dp, userBubbleBorder, userBubbleShape)
                            .combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onLongClickLabel = "复制",
                                onClick = { if (isLongPrompt) promptExpanded = !promptExpanded },
                                onLongClick = { onCopy(body) },
                            ).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (from != null) {
                        Text("来自 $from", style = HerdrType.Caption, color = HerdrColors.Accent, fontWeight = FontWeight.Medium)
                    }
                    Text(
                        text = body,
                        style = HerdrType.Body,
                        color = HerdrColors.Foreground,
                        maxLines = if (!isLongPrompt || promptExpanded) Int.MAX_VALUE else 8,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isLongPrompt) {
                        Text(
                            text = if (promptExpanded) "收起长文本 ▴" else "展开全文 ($lineCount 行) ▾",
                            style = HerdrType.Caption,
                            color = if (promptExpanded) HerdrColors.Dim else HerdrColors.Accent,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }

        is TerminalSemanticBlock.AgentProseBlock -> {
            val copyMod =
                Modifier.combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onLongClickLabel = "复制",
                    onClick = {},
                    onLongClick = { onCopy(block.text) },
                )
            when {
                block.text.startsWith("▎ ") -> {
                    val rawQuote = block.text.removePrefix("▎ ")
                    val alertMatch = blockquoteAlertTagRegex.matchEntire(rawQuote)
                    val alertKind = alertMatch?.groupValues?.get(1)?.uppercase()
                    val quoteBody =
                        alertMatch
                            ?.groupValues
                            ?.get(2)
                            ?.trim()
                            ?.ifEmpty { rawQuote } ?: rawQuote
                    HerdrAlertCalloutCard(alertKind = alertKind, modifier = copyMod) {
                        Text(formatBtwInline(quoteBody), style = HerdrType.Body, color = HerdrColors.Foreground)
                    }
                }
                block.isHeading ->
                    Text(
                        formatBtwInline(block.text),
                        style = HerdrType.Heading,
                        color = HerdrColors.Foreground,
                        modifier = copyMod.padding(top = 6.dp),
                    )
                block.isBullet -> {
                    val (marker, body) =
                        remember(block.text) {
                            val ordered = orderedBulletPrefixRegex.find(block.text)
                            val mk = ordered?.value?.trim() ?: "•"
                            val bd = if (ordered != null) block.text.substring(ordered.value.length) else block.text
                            mk to bd
                        }
                    Row(modifier = copyMod.fillMaxWidth().padding(start = (block.indentLevel * 16).dp)) {
                        Box(modifier = Modifier.widthIn(min = 18.dp).padding(end = 6.dp)) {
                            Text(marker, style = HerdrType.Body, color = HerdrColors.Dim)
                        }
                        Text(formatBtwInline(body), style = HerdrType.Body, color = HerdrColors.Foreground, modifier = Modifier.weight(1f))
                    }
                }
                else -> Text(formatBtwInline(block.text), style = HerdrType.Body, color = HerdrColors.Foreground, modifier = copyMod)
            }
        }

        is TerminalSemanticBlock.MarkdownDocumentBlock -> {
            MarkdownDocumentRenderer(
                nodes = block.nodes,
                rawMarkdown = block.rawMarkdown,
                stateKey = stateKey,
                onCopy = onCopy,
            )
        }

        is TerminalSemanticBlock.ToolGroupBlock -> {
            if (block.isPureThought) {
                ThoughtPillCard(block = block, stateKey = stateKey, onCopy = onCopy)
            } else {
                ToolGroupCard(
                    block = block,
                    stateKey = stateKey,
                    stepOutputs = stepOutputs,
                    loadingSteps = loadingSteps,
                    onLoadStepOutput = onLoadStepOutput,
                    onCopy = onCopy,
                )
            }
        }

        is TerminalSemanticBlock.CodeOrTableBlock -> {
            val parsedTable =
                remember(block.content, block.kindLabel) {
                    if (block.kindLabel == "表格") BtwRichContentParser.parseTableOrNull(block.content) else null
                }
            var showRawTable by remember(stateKey, block.content) { mutableStateOf(false) }
            if (parsedTable != null && !showRawTable) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    BtwGridTableBlock(table = parsedTable, onCopyText = onCopy)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Text(
                            "切换原文",
                            style = HerdrType.Caption,
                            color = HerdrColors.Dim,
                            modifier =
                                Modifier
                                    .clip(HerdrShapes.Small)
                                    .clickable(role = Role.Button) { showRawTable = true }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            } else {
                val lines = remember(block.content) { block.content.lines() }
                var copiedCode by remember(stateKey, block.content) { mutableStateOf(false) }
                val isDiffBlock =
                    block.kindLabel == "Diff" ||
                        lines.any { l -> l.startsWith("@@ ") || l.startsWith("diff --git ") }
                val isLightDiff = HerdrColors.IsLight
                val addBg = if (isLightDiff) Color(0xFFECFDF3) else Color(0xFF14532D).copy(alpha = 0.34f)
                val delBg = if (isLightDiff) Color(0xFFFEF2F2) else Color(0xFF7F1D1D).copy(alpha = 0.34f)
                val addFg = if (isLightDiff) Color(0xFF166534) else Color(0xFF86EFAC)
                val delFg = if (isLightDiff) Color(0xFF991B1B) else Color(0xFFFCA5A5)
                val metaFg = HerdrColors.Accent
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(HerdrShapes.Block)
                            .background(HerdrColors.Surface)
                            .border(1.dp, HerdrColors.Border.copy(alpha = 0.5f), HerdrShapes.Block),
                ) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .background(HerdrColors.Raised.copy(alpha = 0.6f))
                                .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val headerLabel =
                            if (!block.kindLabel.isNullOrBlank()) {
                                "${block.kindLabel} · ${lines.size} 行"
                            } else {
                                "${lines.size} 行"
                            }
                        Text(headerLabel, style = HerdrType.Caption, color = HerdrColors.Muted, modifier = Modifier.weight(1f))
                        if (parsedTable != null) {
                            Text(
                                "表格视图",
                                style = HerdrType.Caption,
                                color = HerdrColors.Accent,
                                fontWeight = FontWeight.Medium,
                                modifier =
                                    Modifier
                                        .clip(HerdrShapes.Small)
                                        .clickable(role = Role.Button) { showRawTable = false }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        Text(
                            if (copiedCode) "✓ 已复制" else "复制代码",
                            style = HerdrType.Caption,
                            color = if (copiedCode) HerdrColors.Done else HerdrColors.Accent,
                            fontWeight = FontWeight.Medium,
                            modifier =
                                Modifier
                                    .clip(HerdrShapes.Small)
                                    .clickable(role = Role.Button) {
                                        onCopy(block.content)
                                        copiedCode = true
                                    }.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    HerdrDivider()
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 10.dp),
                    ) {
                        if (isDiffBlock) {
                            val diffAnnotated =
                                remember(block.content, addBg, delBg, addFg, delFg, metaFg) {
                                    buildAnnotatedString {
                                        lines.forEachIndexed { idx, l ->
                                            if (idx > 0) append('\n')
                                            val start = length
                                            append(l)
                                            val trimL = l.trimStart()
                                            val isAdd =
                                                trimL.startsWith("+") &&
                                                    !trimL.startsWith("+++") ||
                                                    trimL.contains(" + ") &&
                                                    trimL.firstOrNull()?.isDigit() == true
                                            val isDel =
                                                trimL.startsWith("-") &&
                                                    !trimL.startsWith("---") ||
                                                    trimL.contains(" - ") &&
                                                    trimL.firstOrNull()?.isDigit() == true
                                            val isHunk = trimL.startsWith("@@") || trimL.startsWith("diff --git")
                                            when {
                                                isAdd -> addStyle(SpanStyle(background = addBg, color = addFg), start, length)
                                                isDel -> addStyle(SpanStyle(background = delBg, color = delFg), start, length)
                                                isHunk ->
                                                    addStyle(
                                                        SpanStyle(color = metaFg, fontWeight = FontWeight.SemiBold),
                                                        start,
                                                        length,
                                                    )
                                            }
                                        }
                                    }
                                }
                            Text(diffAnnotated, style = HerdrType.Mono, color = HerdrColors.Foreground, softWrap = false)
                        } else {
                            Text(block.content, style = HerdrType.Mono, color = HerdrColors.Foreground, softWrap = false)
                        }
                    }
                }
            }
        }

        is TerminalSemanticBlock.UrgentAlertBlock -> {
            val color = if (block.isError) HerdrColors.Blocked else HerdrColors.Working
            val tint = if (block.isError) HerdrColors.BlockedSubtle else HerdrColors.WorkingSubtle
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(HerdrShapes.Block)
                        .background(tint)
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onLongClickLabel = "复制",
                            onClick = {},
                            onLongClick = {
                                val clip = if (block.detail.isNotBlank()) "${block.title}\n${block.detail}" else block.title
                                onCopy(clip)
                            },
                        ).padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Text(block.title, style = HerdrType.Label, color = color, fontWeight = FontWeight.SemiBold)
                if (block.detail.isNotBlank() && block.detail != block.title) {
                    Spacer(Modifier.height(4.dp))
                    Text(block.detail, style = HerdrType.Body, color = HerdrColors.Foreground)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ThoughtPillCard(
    block: TerminalSemanticBlock.ToolGroupBlock,
    stateKey: String,
    onCopy: (String) -> Unit,
) {
    var expanded by remember(stateKey, block.defaultExpanded) { mutableStateOf(block.defaultExpanded) }
    val label = block.thoughtSummaryLabel ?: block.summaryLabel
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(HerdrShapes.Small)
                    .combinedClickable(
                        role = Role.Button,
                        onLongClickLabel = "复制",
                        onClick = { expanded = !expanded },
                        onLongClick = { onCopy(block.steps.joinToString("\n")) },
                    ).padding(horizontal = 4.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = HerdrIcons.Sparkle,
                contentDescription = null,
                tint = HerdrColors.Muted,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = label,
                style = HerdrType.Caption,
                color = HerdrColors.Muted,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            val preview = block.thoughtPreview?.takeIf { it.isNotBlank() && !expanded }
            if (preview != null) {
                OneLine(preview, HerdrType.Caption, HerdrColors.Dim, modifier = Modifier.weight(1f))
            } else {
                Spacer(Modifier.weight(1f))
            }
            Icon(
                if (expanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                null,
                tint = HerdrColors.Dim,
                modifier = Modifier.size(15.dp),
            )
        }
        HerdrAnimatedVisibility(visible = expanded) {
            val railColor = HerdrColors.Accent.copy(alpha = 0.45f)
            val thoughtText =
                remember(block.entries, block.steps) {
                    if (block.entries.isNotEmpty()) {
                        block.entries.joinToString("\n") { e ->
                            val details = if (e.detailLines.isNotEmpty()) "\n  " + e.detailLines.joinToString("\n  ") else ""
                            "${e.title}$details"
                        }
                    } else {
                        block.steps.joinToString("\n")
                    }
                }
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp)
                        .herdrAccentRail(color = railColor, width = 2.dp)
                        .padding(start = 12.dp),
            ) {
                Text(
                    text = thoughtText,
                    style = HerdrType.Caption.copy(lineHeight = 18.sp),
                    color = HerdrColors.Muted,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ToolGroupCard(
    block: TerminalSemanticBlock.ToolGroupBlock,
    stateKey: String,
    stepOutputs: Map<Int, String> = emptyMap(),
    loadingSteps: Set<Int> = emptySet(),
    onLoadStepOutput: (Int) -> Unit = {},
    onCopy: (String) -> Unit,
) {
    var expanded by remember(stateKey, block.defaultExpanded) { mutableStateOf(block.defaultExpanded) }
    var expandedStepIndices by remember(stateKey) { mutableStateOf(emptySet<Int>()) }
    var expandedDiffStepIndices by remember(stateKey) { mutableStateOf(emptySet<Int>()) }
    val diffIndices =
        remember(block.entries) {
            block.entries.mapIndexedNotNull { idx, entry ->
                if (!entry.diffPreview.isNullOrBlank()) idx else null
            }
        }
    val primaryLabel = block.actionBreakdownLabel ?: block.summaryLabel
    val isAlertTone = block.hasError || block.isRunning
    val diffGreen = if (HerdrColors.IsLight) Color(0xFF166534) else Color(0xFF4ADE80)
    val diffGreenSubtle = if (HerdrColors.IsLight) Color(0xFFDCFCE7) else Color(0xFF14532D).copy(alpha = 0.38f)
    val pillBg =
        when {
            block.hasError -> HerdrColors.BlockedSubtle
            block.isRunning -> HerdrColors.WorkingSubtle
            else -> HerdrColors.Raised.copy(alpha = 0.45f)
        }
    val pillBorder =
        when {
            block.hasError -> HerdrColors.Blocked.copy(alpha = 0.35f)
            block.isRunning -> HerdrColors.Working.copy(alpha = 0.35f)
            else -> HerdrColors.Border.copy(alpha = 0.65f)
        }
    val pillFg =
        when {
            block.hasError -> HerdrColors.Blocked
            block.isRunning -> HerdrColors.Working
            else -> HerdrColors.Muted
        }
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(HerdrShapes.Small)
                    .background(pillBg)
                    .border(0.6.dp, pillBorder, HerdrShapes.Small)
                    .combinedClickable(
                        role = Role.Button,
                        onLongClickLabel = "复制",
                        onClick = {
                            if (!expanded && expandedDiffStepIndices.isEmpty() && diffIndices.isNotEmpty()) {
                                expandedDiffStepIndices = diffIndices.take(1).toSet()
                            }
                            expanded = !expanded
                        },
                        onLongClick = { onCopy(block.steps.joinToString("\n")) },
                    ).padding(horizontal = if (isAlertTone) 10.dp else 9.dp, vertical = if (isAlertTone) 6.dp else 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (block.isRunning) {
                StatusDot(HerdrColors.Working, 6.dp, pulsing = true)
            } else {
                Icon(
                    imageVector = HerdrIcons.Terminal,
                    contentDescription = null,
                    tint = pillFg,
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = primaryLabel,
                style = HerdrType.Caption,
                color = pillFg,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (diffIndices.isNotEmpty()) {
                val allDiffsShown = diffIndices.all { it in expandedDiffStepIndices }
                Row(
                    modifier =
                        Modifier
                            .clip(HerdrShapes.Small)
                            .background(if (expanded && allDiffsShown) HerdrColors.AccentSubtle else diffGreenSubtle)
                            .clickable(role = Role.Button) {
                                expanded = true
                                expandedDiffStepIndices = if (allDiffsShown) emptySet() else diffIndices.toSet()
                            }.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = HerdrIcons.GitDiff,
                        contentDescription = null,
                        tint = if (expanded && allDiffsShown) HerdrColors.Accent else diffGreen,
                        modifier = Modifier.size(10.dp),
                    )
                    Text(
                        "${diffIndices.size} Diff",
                        style = HerdrType.Caption.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                        color = if (expanded && allDiffsShown) HerdrColors.Accent else diffGreen,
                        maxLines = 1,
                    )
                }
            }
            if (!block.thoughtSummaryLabel.isNullOrBlank()) {
                Row(
                    modifier =
                        Modifier
                            .clip(HerdrShapes.Small)
                            .background(HerdrColors.Surface)
                            .border(0.6.dp, HerdrColors.Border.copy(alpha = 0.6f), HerdrShapes.Small)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = HerdrIcons.Sparkle,
                        contentDescription = null,
                        tint = HerdrColors.Dim,
                        modifier = Modifier.size(11.dp),
                    )
                    Text(
                        block.thoughtSummaryLabel,
                        style = HerdrType.Caption.copy(fontSize = 10.5.sp),
                        color = HerdrColors.Dim,
                        maxLines = 1,
                    )
                }
            }
            Icon(
                if (expanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                null,
                tint = HerdrColors.Dim,
                modifier = Modifier.size(15.dp),
            )
        }
        if (block.changedFiles.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                block.changedFiles.take(8).forEach { file ->
                    val fileDiffIndices =
                        remember(block.entries, file) {
                            block.entries.mapIndexedNotNull { idx, entry ->
                                if (!entry.diffPreview.isNullOrBlank() && file in entry.changedFiles) idx else null
                            }
                        }
                    val hasDiffForFile = fileDiffIndices.isNotEmpty()
                    Row(
                        modifier =
                            Modifier
                                .clip(HerdrShapes.Small)
                                .background(HerdrColors.Surface)
                                .border(0.6.dp, HerdrColors.Border, HerdrShapes.Small)
                                .combinedClickable(
                                    role = Role.Button,
                                    onLongClickLabel = "复制路径",
                                    onClick = {
                                        if (hasDiffForFile) {
                                            expanded = true
                                            expandedDiffStepIndices = expandedDiffStepIndices + fileDiffIndices
                                        } else {
                                            onCopy(file)
                                        }
                                    },
                                    onLongClick = { onCopy(file) },
                                ).padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = HerdrIcons.FileCode,
                            contentDescription = null,
                            tint = HerdrColors.Muted,
                            modifier = Modifier.size(11.dp),
                        )
                        Text(
                            file,
                            style = HerdrType.Caption.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                            color = HerdrColors.Foreground,
                            maxLines = 1,
                        )
                        if (hasDiffForFile) {
                            Text(
                                "Diff",
                                style = HerdrType.Caption.copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold),
                                color = diffGreen,
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (block.changedFiles.size > 8) {
                    Text(
                        "+${block.changedFiles.size - 8}",
                        style = HerdrType.Caption,
                        color = HerdrColors.Dim,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                }
            }
        }
        HerdrAnimatedVisibility(visible = expanded) {
            val railColor = HerdrColors.Border
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp)
                        .herdrAccentRail(color = railColor, width = 1.5.dp)
                        .padding(start = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (block.entries.isNotEmpty()) {
                    block.entries.forEachIndexed { entryIdx, entry ->
                        if (entry.category == ToolActionCategory.THOUGHT) {
                            var thoughtExpanded by remember(stateKey, entryIdx) { mutableStateOf(false) }
                            val fullThoughtText =
                                remember(entry.title, entry.detailLines) {
                                    if (entry.detailLines.isEmpty()) {
                                        entry.title
                                    } else {
                                        "${entry.title}\n${entry.detailLines.joinToString("\n")}"
                                    }
                                }
                            Column(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(HerdrShapes.Small)
                                        .clickable(role = Role.Button) {
                                            if (entry.detailLines.isNotEmpty()) thoughtExpanded = !thoughtExpanded
                                        }.padding(vertical = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier =
                                            Modifier
                                                .padding(top = 1.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(HerdrColors.Raised)
                                                .padding(horizontal = 5.dp, vertical = 1.dp),
                                    ) {
                                        Text(
                                            entry.category.badgeText,
                                            style = HerdrType.Caption.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                            color = HerdrColors.Muted,
                                            maxLines = 1,
                                        )
                                    }
                                    Text(
                                        text = if (thoughtExpanded) fullThoughtText else entry.title,
                                        style = HerdrType.Caption.copy(fontSize = 11.5.sp, lineHeight = 17.sp),
                                        color = HerdrColors.Muted,
                                        maxLines = if (thoughtExpanded) Int.MAX_VALUE else 3,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (entry.detailLines.isNotEmpty()) {
                                        Text(
                                            text = if (thoughtExpanded) "▴" else "▾",
                                            style = HerdrType.Caption,
                                            color = HerdrColors.Dim,
                                        )
                                    }
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                val displayTitle = remember(entry.title) { smartMiddleEllipsize(entry.title, 44) }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    val (tagBg, tagFg) =
                                        when (entry.category) {
                                            ToolActionCategory.EDIT -> diffGreenSubtle to diffGreen
                                            ToolActionCategory.COMMAND -> HerdrColors.AccentSubtle to HerdrColors.Accent
                                            else -> HerdrColors.Raised to HerdrColors.Dim
                                        }
                                    Box(
                                        modifier =
                                            Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(if (entry.hasError) HerdrColors.BlockedSubtle else tagBg)
                                                .padding(horizontal = 5.dp, vertical = 1.dp),
                                    ) {
                                        Text(
                                            entry.category.badgeText,
                                            style = HerdrType.Caption.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                            color = if (entry.hasError) HerdrColors.Blocked else tagFg,
                                            maxLines = 1,
                                        )
                                    }
                                    Text(
                                        text = displayTitle,
                                        style = HerdrType.Mono.copy(fontSize = 11.5.sp, lineHeight = 16.sp),
                                        color = if (entry.hasError) HerdrColors.Blocked else HerdrColors.Foreground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (!entry.diffPreview.isNullOrBlank()) {
                                        val isDiffOpen = entryIdx in expandedDiffStepIndices
                                        Text(
                                            text = if (isDiffOpen) "收起 ▴" else "Diff ▾",
                                            style = HerdrType.Caption.copy(fontSize = 10.5.sp),
                                            color = diffGreen,
                                            fontWeight = FontWeight.Medium,
                                            softWrap = false,
                                            maxLines = 1,
                                            modifier =
                                                Modifier
                                                    .clip(HerdrShapes.Small)
                                                    .clickable(role = Role.Button) {
                                                        expandedDiffStepIndices =
                                                            if (isDiffOpen) {
                                                                expandedDiffStepIndices - entryIdx
                                                            } else {
                                                                expandedDiffStepIndices + entryIdx
                                                            }
                                                    }.padding(horizontal = 5.dp, vertical = 2.dp),
                                        )
                                    }
                                    val rStep = entry.resultStepIndex
                                    if (rStep != null) {
                                        val isStepOpen = rStep in expandedStepIndices
                                        val isLoading = rStep in loadingSteps
                                        Text(
                                            text =
                                                when {
                                                    isLoading -> "加载…"
                                                    isStepOpen -> "收起 ▴"
                                                    else -> "输出 ▾"
                                                },
                                            style = HerdrType.Caption.copy(fontSize = 10.5.sp),
                                            color = HerdrColors.Accent,
                                            fontWeight = FontWeight.Medium,
                                            softWrap = false,
                                            maxLines = 1,
                                            modifier =
                                                Modifier
                                                    .clip(HerdrShapes.Small)
                                                    .clickable(role = Role.Button) {
                                                        if (isStepOpen) {
                                                            expandedStepIndices = expandedStepIndices - rStep
                                                        } else {
                                                            expandedStepIndices = expandedStepIndices + rStep
                                                            if (rStep !in stepOutputs && rStep !in loadingSteps) {
                                                                onLoadStepOutput(rStep)
                                                            }
                                                        }
                                                    }.padding(horizontal = 5.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                val hideRedundantDiffCount =
                                    !entry.diffPreview.isNullOrBlank() &&
                                        entryIdx in expandedDiffStepIndices &&
                                        entry.detailLines.size == 1 &&
                                        entry.detailLines[0].trim().endsWith("行")
                                if (entry.detailLines.isNotEmpty() && !hideRedundantDiffCount) {
                                    Box(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(start = 8.dp),
                                    ) {
                                        Text(
                                            entry.detailLines.joinToString("\n"),
                                            style = HerdrType.Mono.copy(fontSize = 11.sp, lineHeight = 16.sp),
                                            color = HerdrColors.Dim,
                                            softWrap = false,
                                        )
                                    }
                                }
                                val entryDiff = entry.diffPreview
                                if (!entryDiff.isNullOrBlank() && entryIdx in expandedDiffStepIndices) {
                                    InlineUnifiedDiffCard(
                                        diffText = entryDiff,
                                        fileLabel = entry.changedFiles.firstOrNull(),
                                        stateKey = "$stateKey#diff#$entryIdx",
                                        onCopy = onCopy,
                                    )
                                }
                                val rStep = entry.resultStepIndex
                                if (rStep != null && rStep in expandedStepIndices) {
                                    val stepText = stepOutputs[rStep]
                                    val isLoading = rStep in loadingSteps
                                    Box(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .clip(HerdrShapes.Small)
                                                .background(HerdrColors.Canvas)
                                                .border(0.75.dp, HerdrColors.Border, HerdrShapes.Small)
                                                .combinedClickable(
                                                    role = Role.Button,
                                                    onLongClickLabel = "复制输出",
                                                    onClick = {},
                                                    onLongClick = { if (!stepText.isNullOrBlank()) onCopy(stepText) },
                                                ).horizontalScroll(rememberScrollState())
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text =
                                                when {
                                                    isLoading && stepText == null -> "正在按需拉取第 #$rStep 步输出…"
                                                    stepText != null -> stepText
                                                    else -> "(暂无输出)"
                                                },
                                            style = HerdrType.Mono.copy(fontSize = 11.sp, lineHeight = 16.sp),
                                            color = HerdrColors.Muted,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        block.steps.joinToString("\n"),
                        style = HerdrType.Mono.copy(fontSize = 12.sp, lineHeight = 18.sp),
                        color = HerdrColors.Muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun LoadEarlierTranscriptBanner(
    isLoading: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(HerdrShapes.Pill)
                .background(HerdrColors.Surface)
                .border(0.75.dp, HerdrColors.Border, HerdrShapes.Pill)
                .clickable(enabled = !isLoading, role = Role.Button, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (isLoading) "正在加载更早历史轮次…" else "↑ 加载更早历史轮次 (2MB 分页)",
            style = HerdrType.Caption,
            color = if (isLoading) HerdrColors.Muted else HerdrColors.Accent,
            fontWeight = FontWeight.Medium,
        )
    }
}

private data class QuadStyle(
    val bg: Color,
    val fg: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val label: String,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WorkbenchContextNavStrip(
    showStreamToggle: Boolean,
    isRawMarkdownSupported: Boolean,
    isShowingRawMarkdown: Boolean,
    turns: List<ConversationTurn>,
    activeVisibleTurnIndex: Int,
    turnNumberOffset: Int,
    totalDisplayTurns: Int,
    collapsedTurnKeys: Set<String>,
    sessionId: String,
    activeModel: String?,
    lastError: String?,
    onCopy: (String) -> Unit,
    onToggleStreamSource: () -> Unit,
    onOpenTurnDirectory: () -> Unit,
    onToggleCollapseOlder: () -> Unit,
) {
    val olderCollapsible =
        remember(turns) {
            turns.dropLast(1).filter { !it.hasInteractiveCard && !it.isRunning }
        }
    val collapsedInOlderCount =
        remember(olderCollapsible, collapsedTurnKeys) {
            olderCollapsible.count { it.stableId in collapsedTurnKeys }
        }
    val activeTurn =
        remember(turns, activeVisibleTurnIndex) {
            turns.firstOrNull { it.turnIndex == activeVisibleTurnIndex } ?: turns.lastOrNull()
        }
    val shortPrompt =
        remember(activeTurn?.userPrompt?.text) {
            val raw =
                activeTurn
                    ?.userPrompt
                    ?.text
                    ?.let { splitHcPrompt(it).second }
                    ?.trim()
                    .orEmpty()
            raw.replace('\n', ' ')
        }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = HerdrType.MinHeight.HeaderBar)
                .background(HerdrColors.Chrome)
                .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showStreamToggle) {
            val streamStyle =
                when {
                    !isRawMarkdownSupported && !lastError.isNullOrBlank() ->
                        QuadStyle(HerdrColors.BlockedSubtle, HerdrColors.Blocked, HerdrIcons.AlertTriangle, "重试")
                    !isRawMarkdownSupported ->
                        QuadStyle(HerdrColors.WorkingSubtle, HerdrColors.Working, HerdrIcons.ClockQueue, "同步中")
                    isShowingRawMarkdown ->
                        QuadStyle(HerdrColors.DoneSubtle, HerdrColors.Done, HerdrIcons.Bolt, "MD 原生")
                    else ->
                        QuadStyle(HerdrColors.AccentSubtle, HerdrColors.Accent, HerdrIcons.Terminal, "屏流 · 切MD")
                }
            HerdrCompactChip(
                onClick = onToggleStreamSource,
                onLongClick = {
                    val clipText = lastError?.takeIf { it.isNotBlank() } ?: sessionId
                    if (clipText.isNotBlank()) onCopy(clipText)
                },
                onLongClickLabel = "复制状态",
                minHeight = 24.dp,
                shape = RoundedCornerShape(6.dp),
                background = streamStyle.bg,
                contentPadding = PaddingValues(horizontal = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(streamStyle.icon, contentDescription = null, tint = streamStyle.fg, modifier = Modifier.size(12.dp))
                Text(
                    text = streamStyle.label,
                    style = HerdrType.Caption.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                    color = streamStyle.fg,
                    maxLines = 1,
                )
            }
        }

        if (turns.isNotEmpty()) {
            Row(
                modifier =
                    Modifier
                        .weight(1f)
                        .clip(HerdrShapes.Small)
                        .clickable(role = Role.Button, onClick = onOpenTurnDirectory)
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    HerdrIcons.ListTurns,
                    contentDescription = null,
                    tint = HerdrColors.Dim,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = "第 ${activeVisibleTurnIndex.coerceIn(1, turns.size.coerceAtLeast(1)) + turnNumberOffset}/$totalDisplayTurns 轮",
                    style = HerdrType.Caption.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                    color = HerdrColors.Foreground,
                    maxLines = 1,
                    softWrap = false,
                )
                if (shortPrompt.isNotEmpty()) {
                    Text(
                        text = "· $shortPrompt",
                        style = HerdrType.Caption.copy(fontSize = 11.5.sp),
                        color = HerdrColors.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                Icon(
                    Icons.Default.KeyboardArrowDown,
                    contentDescription = "打开轮次目录",
                    tint = HerdrColors.Dim,
                    modifier = Modifier.size(13.dp),
                )
            }
        } else {
            Spacer(Modifier.weight(1f))
            if (!activeModel.isNullOrBlank()) {
                OneLine(
                    text = activeModel,
                    style = HerdrType.Caption.copy(fontSize = 10.5.sp),
                    color = HerdrColors.Muted,
                    modifier = Modifier.widthIn(max = 150.dp),
                )
            }
        }

        if (olderCollapsible.isNotEmpty()) {
            Row(
                modifier =
                    Modifier
                        .clip(HerdrShapes.Small)
                        .clickable(role = Role.Button, onClick = onToggleCollapseOlder)
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(
                    if (collapsedInOlderCount > 0) HerdrIcons.UnfoldMore else HerdrIcons.FoldLess,
                    contentDescription = null,
                    tint = HerdrColors.Muted,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = if (collapsedInOlderCount > 0) "展开旧轮" else "收起旧轮",
                    style = HerdrType.Caption.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                    color = HerdrColors.Muted,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun TurnDividerHeader(
    turn: ConversationTurn,
    displayTurnNumber: Int,
    canCollapse: Boolean,
    onCollapse: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .clip(HerdrShapes.Pill)
                    .background(HerdrColors.Raised)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
        ) {
            Text(
                "第 $displayTurnNumber 轮",
                style = HerdrType.Caption.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold),
                color = HerdrColors.Muted,
            )
        }
        val meta =
            buildList {
                if (turn.toolOperationCount > 0) add("${turn.toolOperationCount} 步操作")
                if (turn.changedFiles.isNotEmpty()) add("改 ${turn.changedFiles.size} 文件")
                turn.durationLabel?.let { add(it) }
                turn.modelLabel?.let { add(it) }
                turn.tokenSummaryLabel?.let { add(it) }
            }.joinToString(" · ")
        if (meta.isNotEmpty()) {
            OneLine(meta, HerdrType.Caption, HerdrColors.Dim, modifier = Modifier.weight(1f))
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (canCollapse) {
            Text(
                "收起 ▴",
                style = HerdrType.Caption,
                color = HerdrColors.Dim,
                modifier =
                    Modifier
                        .clip(HerdrShapes.Small)
                        .clickable(role = Role.Button, onClick = onCollapse)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun TurnSummaryCard(
    turn: ConversationTurn,
    displayTurnNumber: Int,
    onExpand: () -> Unit,
) {
    val promptText =
        turn.userPrompt
            ?.text
            ?.let { splitHcPrompt(it).second }
            ?.trim()
            .orEmpty()
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(HerdrShapes.Block)
                .background(HerdrColors.Surface)
                .border(1.dp, HerdrColors.Border.copy(alpha = 0.6f), HerdrShapes.Block)
                .clickable(role = Role.Button, onClick = onExpand)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .clip(HerdrShapes.Pill)
                        .background(HerdrColors.AccentSubtle)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
                Text(
                    "#$displayTurnNumber",
                    style = HerdrType.Caption.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                    color = HerdrColors.Accent,
                )
            }
            val meta =
                buildList {
                    if (turn.toolOperationCount > 0) add("${turn.toolOperationCount} 工具")
                    if (turn.changedFiles.isNotEmpty()) add("${turn.changedFiles.size} 改动")
                    turn.durationLabel?.let { add(it) }
                    turn.modelLabel?.let { add(it) }
                    turn.tokenSummaryLabel?.let { add(it) }
                }.joinToString(" · ")
            if (meta.isNotEmpty()) {
                OneLine(meta, HerdrType.Caption, HerdrColors.Dim, modifier = Modifier.weight(1f))
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (turn.hasError) {
                Text("含异常", style = HerdrType.Caption, color = HerdrColors.Blocked, fontWeight = FontWeight.Medium)
            }
            Text("展开 ▾", style = HerdrType.Caption, color = HerdrColors.Accent, fontWeight = FontWeight.Medium)
        }
        if (promptText.isNotEmpty()) {
            Text(
                text = "Input: $promptText",
                style = HerdrType.Caption,
                color = HerdrColors.Foreground,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (turn.answerPreview.isNotBlank()) {
            Text(
                text = "Output: ${turn.answerPreview}",
                style = HerdrType.Caption,
                color = HerdrColors.Muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LiveWorkingActivityCard(
    activity: LiveWorkingActivity,
    startedAtMs: Long,
    expandLabel: String,
    onExpand: () -> Unit,
) {
    var elapsedSec by remember(startedAtMs) {
        mutableIntStateOf(
            if (startedAtMs > 0L) ((android.os.SystemClock.elapsedRealtime() - startedAtMs) / 1000L).toInt().coerceAtLeast(0) else 0,
        )
    }
    LaunchedEffect(startedAtMs) {
        if (startedAtMs <= 0L) {
            elapsedSec = 0
            return@LaunchedEffect
        }
        while (true) {
            elapsedSec = ((android.os.SystemClock.elapsedRealtime() - startedAtMs) / 1000L).toInt().coerceAtLeast(0)
            delay(1000)
        }
    }
    val timerText =
        activity.elapsedHint?.takeIf { it.isNotBlank() } ?: run {
            if (elapsedSec < 60) "${elapsedSec}s" else "${elapsedSec / 60}m ${elapsedSec % 60}s"
        }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(HerdrShapes.Block)
                .background(HerdrColors.WorkingSubtle)
                .border(1.dp, HerdrColors.Working.copy(alpha = 0.4f), HerdrShapes.Block)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StatusDot(HerdrColors.Working, 7.dp, pulsing = true)
            Text(
                "正在执行",
                style = HerdrType.Caption,
                color = HerdrColors.Working,
                fontWeight = FontWeight.SemiBold,
            )
            Box(
                modifier =
                    Modifier
                        .clip(HerdrShapes.Pill)
                        .background(HerdrColors.Surface)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
                Text(
                    timerText,
                    style = HerdrType.Caption.copy(fontFamily = FontFamily.Monospace),
                    color = HerdrColors.Foreground,
                )
            }
            if (activity.totalStepsInTurn > 0) {
                Text(
                    "· 已跑 ${activity.totalStepsInTurn} 步",
                    style = HerdrType.Caption,
                    color = HerdrColors.Muted,
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                expandLabel,
                style = HerdrType.Caption,
                color = HerdrColors.Accent,
                fontWeight = FontWeight.Medium,
                modifier =
                    Modifier
                        .clip(HerdrShapes.Small)
                        .clickable(role = Role.Button, onClick = onExpand)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Text(
            text = activity.title,
            style = HerdrType.Label,
            color = HerdrColors.Foreground,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (activity.tailLines.isNotEmpty()) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(HerdrShapes.Small)
                        .background(HerdrColors.Canvas.copy(alpha = 0.65f))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Text(
                    text = activity.tailLines.joinToString("\n"),
                    style = HerdrType.Mono.copy(fontSize = 11.sp, lineHeight = 16.sp),
                    color = HerdrColors.Muted,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun QueuedPromptBubble(
    index: Int,
    item: QueuedPromptItem,
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Spacer(Modifier.width(48.dp))
        Column(
            modifier =
                Modifier
                    .clip(RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp))
                    .background(HerdrColors.WorkingSubtle)
                    .border(1.dp, HerdrColors.Working.copy(alpha = 0.4f), RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusDot(HerdrColors.Working, 6.dp, pulsing = true)
                Text(
                    "队列 #$index · ${item.mode.badgeText}",
                    style = HerdrType.Caption,
                    color = HerdrColors.Working,
                    fontWeight = FontWeight.Medium,
                )
            }
            if (item.text.isNotBlank()) {
                Text(item.text, style = HerdrType.Body, color = HerdrColors.Foreground.copy(alpha = 0.88f))
            }
            if (item.attachmentNames.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = HerdrIcons.Paperclip,
                        contentDescription = null,
                        tint = HerdrColors.Muted,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        item.attachmentNames.joinToString(", "),
                        style = HerdrType.Caption,
                        color = HerdrColors.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun QueuedPromptsTray(
    items: List<QueuedPromptItem>,
    liveStatus: AgentStateWord,
    onSendNow: (String) -> Unit,
    onEdit: (String) -> Unit,
    onMoveToTop: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    val pausedForDecision = liveStatus == AgentStateWord.BLOCKED || liveStatus == AgentStateWord.ERROR
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(HerdrShapes.Block)
                .background(HerdrColors.Surface)
                .border(
                    0.75.dp,
                    (if (pausedForDecision) HerdrColors.Blocked else HerdrColors.Working).copy(alpha = 0.42f),
                    HerdrShapes.Block,
                ).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StatusDot(if (pausedForDecision) HerdrColors.Blocked else HerdrColors.Working, 6.dp, pulsing = !pausedForDecision)
            Text(
                text =
                    if (pausedForDecision) {
                        "待发队列 (${items.size}) · 等待当前确认后恢复自动发送"
                    } else {
                        "待发队列 (${items.size}) · 本轮结束后按顺序自动发送"
                    },
                style = HerdrType.Caption,
                color = if (pausedForDecision) HerdrColors.Blocked else HerdrColors.Working,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        items.forEachIndexed { idx, item ->
            val isItemSending = item.deliveryState == QueuedItemDeliveryState.SENDING
            val isItemFailed = item.deliveryState == QueuedItemDeliveryState.FAILED
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(HerdrShapes.Small)
                        .background(if (isItemFailed) HerdrColors.BlockedSubtle else HerdrColors.Raised)
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    "#${idx + 1}",
                    style = HerdrType.Caption.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                    color = if (isItemFailed) HerdrColors.Blocked else HerdrColors.Accent,
                )
                Column(modifier = Modifier.weight(1f)) {
                    val preview =
                        buildList {
                            if (item.text.isNotBlank()) add(item.text)
                            if (item.attachmentNames.isNotEmpty()) add("${item.attachmentNames.size} 个附件")
                        }.joinToString(" · ")
                    OneLine(preview, HerdrType.Caption, HerdrColors.Foreground)
                    if (isItemSending) {
                        OneLine("发送中…", HerdrType.Caption.copy(fontSize = 10.5.sp), HerdrColors.Working)
                    } else if (isItemFailed) {
                        OneLine(
                            "发送失败：${item.lastError ?: "请重试或编辑"}",
                            HerdrType.Caption.copy(fontSize = 10.5.sp),
                            HerdrColors.Blocked,
                        )
                    }
                }
                Row(
                    modifier =
                        Modifier
                            .clip(HerdrShapes.Pill)
                            .background(HerdrColors.AccentSubtle)
                            .clickable(enabled = !isItemSending, role = Role.Button) { onSendNow(item.id) }
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(HerdrIcons.Bolt, contentDescription = null, tint = HerdrColors.Accent, modifier = Modifier.size(11.dp))
                    Text(
                        if (isItemFailed) "重试" else "插话",
                        style = HerdrType.Caption.copy(fontSize = 11.sp),
                        color = HerdrColors.Accent,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Box(
                    modifier =
                        Modifier
                            .clip(HerdrShapes.Pill)
                            .background(HerdrColors.Surface)
                            .clickable(enabled = !isItemSending, role = Role.Button) { onEdit(item.id) }
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                    Text("编辑", style = HerdrType.Caption.copy(fontSize = 11.sp), color = HerdrColors.Foreground)
                }
                if (idx > 0 && !isItemSending) {
                    HerdrCompactActionTarget(
                        contentDescription = "置顶排队消息",
                        onClick = { onMoveToTop(item.id) },
                        minSize = 24.dp,
                        shape = HerdrShapes.Pill,
                        background = HerdrColors.Surface,
                        clearChildSemantics = true,
                    ) {
                        Text("↑", style = HerdrType.Caption.copy(fontSize = 11.sp), color = HerdrColors.Muted)
                    }
                }
                if (!isItemSending) {
                    HerdrCompactActionTarget(
                        contentDescription = "移除排队消息",
                        onClick = { onRemove(item.id) },
                        minSize = 24.dp,
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, tint = HerdrColors.Dim, modifier = Modifier.size(13.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun TurnChangedFilesFooter(
    files: List<String>,
    onCopy: (String) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "本轮变更 (${files.size})",
            style = HerdrType.Caption,
            color = HerdrColors.Dim,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        files.take(10).forEach { file ->
            Row(
                modifier =
                    Modifier
                        .clip(HerdrShapes.Small)
                        .background(HerdrColors.Surface)
                        .border(0.6.dp, HerdrColors.Border, HerdrShapes.Small)
                        .clickable(role = Role.Button) { onCopy(file) }
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = HerdrIcons.FileCode,
                    contentDescription = null,
                    tint = HerdrColors.Muted,
                    modifier = Modifier.size(11.dp),
                )
                Text(
                    text = file,
                    style = HerdrType.Caption.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                    color = HerdrColors.Foreground,
                    maxLines = 1,
                )
            }
        }
        if (files.size > 10) {
            Text(
                text = "+${files.size - 10}",
                style = HerdrType.Caption,
                color = HerdrColors.Dim,
            )
        }
    }
}

@Composable
private fun TerminalQuickSwitcherSheet(
    visible: Boolean,
    terminals: List<TerminalSummary>,
    currentAddress: String,
    acknowledgedDoneTurns: Map<String, Int>,
    onSelectTerminal: (TerminalSummary) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    HerdrBottomSheetOverlay(
        onDismiss = onDismiss,
        headerContent = {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "切换终端 (${terminals.size})",
                    style = HerdrType.Heading,
                    color = HerdrColors.Foreground,
                )
                Text(
                    text = "左右轻滑工作台顶栏也可切换相邻终端",
                    style = HerdrType.Caption,
                    color = HerdrColors.Muted,
                )
            }
        },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(
                items = terminals,
                key = { _, t -> t.address },
            ) { _, t ->
                val isCurrent = t.address == currentAddress
                val isAcked =
                    t.agentStatus == AgentStateWord.DONE &&
                        acknowledgedDoneTurns[t.address] == t.turn
                val tone = statusToneOf(t.agentStatus, isAcked)
                val rowShape = RoundedCornerShape(10.dp)
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(rowShape)
                            .background(if (isCurrent) HerdrColors.AccentSubtle else HerdrColors.Canvas)
                            .border(
                                0.75.dp,
                                if (isCurrent) HerdrColors.Accent.copy(alpha = 0.35f) else HerdrColors.Border.copy(alpha = 0.75f),
                                rowShape,
                            ).clickable(role = Role.Button) { onSelectTerminal(t) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatusDot(
                        color = tone.color,
                        size = 7.dp,
                        pulsing = tone.pulsing,
                        shape = tone.shape,
                        contentDescription = "终端状态：${tone.label}",
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        OneLine(
                            text = workbenchTitleOf(t),
                            style = HerdrType.Label.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isCurrent) HerdrColors.Accent else HerdrColors.Foreground,
                        )
                        val sub =
                            buildList {
                                add(t.address.substringAfterLast('/'))
                                add(agentAppLabel(t.agentApp))
                                if (t.turn > 0) add("${t.turn} 轮")
                            }.joinToString(" · ")
                        OneLine(sub, HerdrType.Caption, HerdrColors.Muted)
                    }
                    if (isCurrent) {
                        Box(
                            modifier =
                                Modifier
                                    .clip(HerdrShapes.Pill)
                                    .background(HerdrColors.Surface)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "当前",
                                style = HerdrType.Caption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                color = HerdrColors.Accent,
                            )
                        }
                    } else {
                        Text(
                            text = tone.label,
                            style = HerdrType.Caption.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                            color = tone.color,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TurnDirectorySheet(
    visible: Boolean,
    turns: List<ConversationTurn>,
    activeTurnIndex: Int,
    turnNumberOffset: Int,
    totalDisplayTurns: Int,
    collapsedTurnKeys: Set<String>,
    hasLoadEarlier: Boolean,
    isLoadingEarlier: Boolean,
    onLoadEarlier: () -> Unit,
    onJumpToTurn: (ConversationTurn) -> Unit,
    onToggleCollapseOlder: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    val olderCollapsible =
        remember(turns) {
            turns.dropLast(1).filter { !it.hasInteractiveCard && !it.isRunning }
        }
    val collapsedInOlderCount =
        remember(olderCollapsible, collapsedTurnKeys) {
            olderCollapsible.count { it.stableId in collapsedTurnKeys }
        }
    val initialIdx =
        remember(turns, activeTurnIndex) {
            (turns.indexOfFirst { it.turnIndex == activeTurnIndex }.coerceAtLeast(0) - 2).coerceAtLeast(0)
        }
    val dirListState = rememberLazyListState(initialFirstVisibleItemIndex = initialIdx)
    LaunchedEffect(visible, activeTurnIndex, turns.size) {
        if (visible && turns.isNotEmpty()) {
            val idx = (turns.indexOfFirst { it.turnIndex == activeTurnIndex }.coerceAtLeast(0) - 2).coerceAtLeast(0)
            runCatching { dirListState.scrollToItem(idx) }
        }
    }

    HerdrBottomSheetOverlay(
        onDismiss = onDismiss,
        headerSpacing = 8.dp,
        headerContent = {
            Text(
                text =
                    if (turnNumberOffset > 0) {
                        "会话轮次目录 (近 ${turns.size} / 共 $totalDisplayTurns 轮)"
                    } else {
                        "会话轮次目录 (${turns.size})"
                    },
                style = HerdrType.Heading,
                color = HerdrColors.Foreground,
                modifier = Modifier.weight(1f),
            )
        },
        headerTrailing =
            if (olderCollapsible.isNotEmpty()) {
                {
                    Row(
                        modifier =
                            Modifier
                                .clip(HerdrShapes.Small)
                                .background(HerdrColors.Raised)
                                .clickable(role = Role.Button, onClick = onToggleCollapseOlder)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            if (collapsedInOlderCount > 0) HerdrIcons.UnfoldMore else HerdrIcons.FoldLess,
                            contentDescription = null,
                            tint = HerdrColors.Accent,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = if (collapsedInOlderCount > 0) "展开全部" else "折叠旧轮",
                            style = HerdrType.Caption.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                            color = HerdrColors.Accent,
                        )
                    }
                }
            } else {
                null
            },
        aboveDividerContent =
            if (hasLoadEarlier) {
                { LoadEarlierTranscriptBanner(isLoading = isLoadingEarlier, onClick = onLoadEarlier) }
            } else {
                null
            },
    ) {
        LazyColumn(
            state = dirListState,
            modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(
                items = turns,
                key = { _, t -> t.stableId },
            ) { _, turn ->
                val displayTurnNo = turn.turnIndex + turnNumberOffset
                val isActive = turn.turnIndex == activeTurnIndex
                val isCollapsed = turn.stableId in collapsedTurnKeys && !turn.hasInteractiveCard && !turn.isRunning
                val promptPreview =
                    remember(turn.userPrompt?.text) {
                        turn.userPrompt
                            ?.text
                            ?.let { splitHcPrompt(it).second }
                            ?.trim()
                            ?.replace('\n', ' ')
                            .orEmpty()
                    }
                val rowShape = RoundedCornerShape(10.dp)
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(rowShape)
                            .background(if (isActive) HerdrColors.AccentSubtle else HerdrColors.Canvas)
                            .border(
                                0.75.dp,
                                if (isActive) HerdrColors.Accent.copy(alpha = 0.35f) else HerdrColors.Border.copy(alpha = 0.75f),
                                rowShape,
                            ).clickable(role = Role.Button) { onJumpToTurn(turn) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isActive) HerdrColors.Surface else HerdrColors.Raised)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "#$displayTurnNo",
                            style = HerdrType.Mono.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                            color = if (isActive) HerdrColors.Accent else HerdrColors.Muted,
                        )
                    }
                    if (turn.isRunning) {
                        StatusDot(HerdrColors.Working, 6.dp, pulsing = true)
                    } else if (turn.hasError) {
                        StatusDot(HerdrColors.Blocked, 6.dp)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        OneLine(
                            text = promptPreview.ifBlank { turn.answerPreview.ifBlank { "第 $displayTurnNo 轮" } },
                            style =
                                HerdrType.Label.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                            color = if (isActive) HerdrColors.Accent else HerdrColors.Foreground,
                        )
                        val meta =
                            buildList {
                                if (turn.toolOperationCount > 0) add("${turn.toolOperationCount} 步")
                                if (turn.changedFiles.isNotEmpty()) add("改 ${turn.changedFiles.size} 文件")
                                turn.durationLabel?.let { add(it) }
                            }.joinToString(" · ")
                        if (meta.isNotEmpty()) {
                            OneLine(meta, HerdrType.Caption.copy(fontSize = 11.sp), HerdrColors.Muted)
                        }
                    }
                    if (isActive) {
                        Text(
                            "当前",
                            style = HerdrType.Caption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                            color = HerdrColors.Accent,
                        )
                    } else if (isCollapsed) {
                        Text("已折叠", style = HerdrType.Caption.copy(fontSize = 11.sp), color = HerdrColors.Dim)
                    }
                }
            }
        }
    }
}

internal data class RenderedResponseSlice(
    val subKey: String,
    val block: TerminalSemanticBlock,
    val isLastInTurn: Boolean = false,
)

internal class TurnSliceCache(
    private val slicer: (List<TerminalSemanticBlock>) -> List<RenderedResponseSlice> = ::sliceTurnResponseBlocks,
) {
    private data class CacheEntry(
        val responseBlocks: List<TerminalSemanticBlock>,
        val slices: List<RenderedResponseSlice>,
    )

    private val cache = HashMap<String, CacheEntry>()

    fun sliceTurns(turns: List<ConversationTurn>): Map<String, List<RenderedResponseSlice>> {
        if (turns.isEmpty()) {
            cache.clear()
            return emptyMap()
        }
        val activeKeys = HashSet<String>(turns.size * 2)
        val result = LinkedHashMap<String, List<RenderedResponseSlice>>(turns.size)
        for (turn in turns) {
            val key = turn.stableId
            activeKeys.add(key)
            val existing = cache[key]
            val slices =
                if (existing != null &&
                    (existing.responseBlocks === turn.responseBlocks || existing.responseBlocks == turn.responseBlocks)
                ) {
                    existing.slices
                } else {
                    val computed = slicer(turn.responseBlocks)
                    cache[key] = CacheEntry(turn.responseBlocks, computed)
                    computed
                }
            result[key] = slices
        }
        if (cache.size > activeKeys.size) {
            cache.keys.retainAll(activeKeys)
        }
        return result
    }
}

internal fun computeTurnStartItemIndices(
    hasCwdHeader: Boolean,
    hasLoadEarlierBanner: Boolean,
    hasSessionHeader: Boolean,
    turns: List<ConversationTurn>,
    slicedByTurnKey: Map<String, List<RenderedResponseSlice>>,
    collapsedTurnKeys: Set<String>,
    hasLiveWorkingActivity: Boolean,
    hasPendingReceiptItem: Boolean,
    queuedPromptCount: Int,
): Pair<Map<String, Int>, Int> {
    val startMap = LinkedHashMap<String, Int>(turns.size)
    var count = 0
    if (hasCwdHeader) count++
    if (hasLoadEarlierBanner) count++
    if (hasSessionHeader) count++
    if (turns.isEmpty()) {
        count++ // empty hint
    } else {
        val showTurnHeaders = turns.size >= 2
        for (turn in turns) {
            startMap[turn.stableId] = count
            val isCollapsed =
                turn.stableId in collapsedTurnKeys &&
                    !turn.hasInteractiveCard &&
                    !turn.isRunning
            if (isCollapsed) {
                count += 1
            } else {
                if (showTurnHeaders) count += 1
                if (turn.userPrompt != null) count += 1
                count += slicedByTurnKey[turn.stableId]?.size ?: turn.responseBlocks.size
            }
        }
    }
    if (hasLiveWorkingActivity) count++
    if (hasPendingReceiptItem) count++
    count += queuedPromptCount
    return startMap to count
}

internal fun sliceTurnResponseBlocks(responseBlocks: List<TerminalSemanticBlock>): List<RenderedResponseSlice> {
    if (responseBlocks.isEmpty()) return emptyList()
    val rawSlices = ArrayList<RenderedResponseSlice>(responseBlocks.size)
    responseBlocks.forEachIndexed { bIdx, block ->
        if (block is TerminalSemanticBlock.MarkdownDocumentBlock &&
            (block.nodes.size > 4 || block.nodes.any { it is MarkdownBlockNode.CodeBlock || it is MarkdownBlockNode.TableBlock })
        ) {
            var sliceIdx = 0
            val buf = ArrayList<MarkdownBlockNode>(4)

            fun flushBuf() {
                if (buf.isEmpty()) return
                rawSlices.add(
                    RenderedResponseSlice(
                        subKey = "$bIdx#s${sliceIdx++}",
                        block =
                            TerminalSemanticBlock.MarkdownDocumentBlock(
                                rawMarkdown = block.rawMarkdown,
                                nodes = buf.toList(),
                            ),
                    ),
                )
                buf.clear()
            }
            for (node in block.nodes) {
                if (node is MarkdownBlockNode.CodeBlock || node is MarkdownBlockNode.TableBlock) {
                    flushBuf()
                    rawSlices.add(
                        RenderedResponseSlice(
                            subKey = "$bIdx#s${sliceIdx++}",
                            block =
                                TerminalSemanticBlock.MarkdownDocumentBlock(
                                    rawMarkdown =
                                        when (node) {
                                            is MarkdownBlockNode.CodeBlock -> node.code
                                            is MarkdownBlockNode.TableBlock -> block.rawMarkdown
                                            else -> block.rawMarkdown
                                        },
                                    nodes = listOf(node),
                                ),
                        ),
                    )
                } else {
                    buf.add(node)
                    if (buf.size >= 4) flushBuf()
                }
            }
            flushBuf()
        } else {
            rawSlices.add(RenderedResponseSlice(subKey = "$bIdx", block = block))
        }
    }
    if (rawSlices.isNotEmpty()) {
        val last = rawSlices.removeAt(rawSlices.lastIndex)
        rawSlices.add(last.copy(isLastInTurn = true))
    }
    return rawSlices
}

private fun smartMiddleEllipsize(
    text: String,
    maxChars: Int = 44,
): String {
    val clean = text.trim()
    if (clean.length <= maxChars || maxChars < 16) return clean
    val keepTail = minOf(22, maxChars / 2)
    val keepHead = maxChars - keepTail - 1
    return clean.take(keepHead).trimEnd() + "…" + clean.takeLast(keepTail).trimStart()
}
