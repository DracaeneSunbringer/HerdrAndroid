package dev.herdr.android.ui

import dev.herdr.android.connection.ConnectionProfile
import dev.herdr.android.connection.ConnectionStage
import dev.herdr.android.connection.ConnectionState
import dev.herdr.android.connection.HerdrConnectionController
import dev.herdr.android.connection.HostPlatform
import dev.herdr.android.protocol.AgentStateWord
import dev.herdr.android.protocol.AttachMode
import dev.herdr.android.protocol.HcHelloInfo
import dev.herdr.android.protocol.HcPutResult
import dev.herdr.android.protocol.HcServerStatus
import dev.herdr.android.protocol.MachineSummary
import dev.herdr.android.protocol.TerminalSession
import dev.herdr.android.protocol.TerminalSummary
import dev.herdr.android.protocol.TranscriptAgentKind
import dev.herdr.android.protocol.TranscriptChunkResult
import dev.herdr.android.protocol.TranscriptLocateHints
import dev.herdr.android.protocol.TranscriptLocation
import dev.herdr.android.service.HerdrKeepAliveCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class TerminalComposerStateMachineTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        HerdrKeepAliveCoordinator.activeSession.value = null
        HerdrKeepAliveCoordinator.activeTerminalSummary.value = null
        HerdrKeepAliveCoordinator.userWantsConnectionAlive = false
        HerdrKeepAliveCoordinator.isReconnectingInBackground = false
    }

    @After
    fun tearDown() {
        HerdrKeepAliveCoordinator.activeSession.value = null
        HerdrKeepAliveCoordinator.activeTerminalSummary.value = null
        HerdrKeepAliveCoordinator.userWantsConnectionAlive = false
        HerdrKeepAliveCoordinator.isReconnectingInBackground = false
        Dispatchers.resetMain()
    }

    @Test
    fun editQueuedItemPreservesExistingNonEmptyComposerDraftAsManualQueuedItem() {
        val addr = "t1"
        var states = emptyMap<String, TerminalComposerState>()
        states = TerminalComposerReducer.updateAttachments(states, addr) {
            listOf(
                StagedImageAttachment(
                    id = "att-1",
                    displayName = "shot.png",
                    remotePath = "/tmp/shot.png",
                    uploading = false
                )
            )
        }
        val (afterEnqueue, queuedItem) = TerminalComposerReducer.enqueueFromComposer(
            states = states,
            address = addr,
            text = "queued prompt",
            isAgentTui = true,
            mode = QueuedDispatchMode.FOLLOW_UP,
            currentTurn = 2
        )
        assertNotNull(queuedItem)
        val revAfterEnqueue = afterEnqueue[addr]!!.draftRevision

        // User types a new draft without bumping revision.
        val withDraft = TerminalComposerReducer.updateUserDraft(afterEnqueue, addr, "unsent composer text")
        assertEquals(revAfterEnqueue, withDraft[addr]!!.draftRevision)

        // Editing the queued item moves prior draft into the queue as MANUAL and loads the edited item.
        val (afterEdit, edited) = TerminalComposerReducer.editQueuedItem(
            states = withDraft,
            address = addr,
            itemId = queuedItem!!.id,
            currentTurn = 2
        )
        assertTrue(edited)
        val finalState = afterEdit[addr]!!
        assertEquals("queued prompt", finalState.draftText)
        assertEquals(revAfterEnqueue + 1L, finalState.draftRevision)
        assertEquals(1, finalState.stagedAttachments.size)
        assertEquals("/tmp/shot.png", finalState.stagedAttachments.first().remotePath)
        assertEquals(1, finalState.queuedPrompts.size)
        assertEquals("unsent composer text", finalState.queuedPrompts.first().text)
        assertEquals(QueuedDispatchMode.MANUAL, finalState.queuedPrompts.first().mode)
    }

    @Test
    fun failedSendKeepsDraftAttachmentsIntactAndEmitsNoReceipt() = runBlocking {
        val addr = "t1"
        val summary = TerminalSummary(address = addr, name = "worker", state = "live", agentStatus = AgentStateWord.DONE, turn = 3)
        val session = FakeSession(addr, failSendLine = true, failSendSubmission = true)
        val controller = FakeController(
            initialTerminals = listOf(summary),
            sessionProvider = { _, _ -> Result.success(session) }
        )
        controller.setConnected()
        val vm = HerdrMainViewModel(controller)
        HerdrKeepAliveCoordinator.activeSession.value = session
        HerdrKeepAliveCoordinator.activeTerminalSummary.value = summary

        vm.updateDraftForTerminal(addr, "important prompt")
        vm.sendTerminalLine("important prompt")
        delay(50)

        assertEquals("important prompt", vm.composerStatesByAddress.value[addr]?.draftText)
        assertTrue(vm.composerStatesByAddress.value[addr]?.sendStatus is ComposerSendStatus.Failed)
        assertNull(vm.dispatchedReceipts.value[addr])

        // Now allow transport to succeed -> draft clears and receipt is emitted.
        session.failSendLine = false
        vm.sendTerminalLine("important prompt")
        delay(50)

        assertEquals("", vm.composerStatesByAddress.value[addr]?.draftText)
        assertEquals(ComposerSendStatus.Sent, vm.composerStatesByAddress.value[addr]?.sendStatus)
        assertEquals("important prompt", vm.dispatchedReceipts.value[addr]?.text)
    }

    @Test
    fun failedQueuedDispatchRetainsItemAsFailedManualWithNoReceiptAndSucceedsOnRetry() = runBlocking {
        val addr = "t2"
        val summary = TerminalSummary(address = addr, name = "worker", state = "live", agentStatus = AgentStateWord.WORKING, turn = 5)
        val session = FakeSession(addr, failSendLine = true)
        val controller = FakeController(
            initialTerminals = listOf(summary),
            sessionProvider = { _, _ -> Result.success(session) }
        )
        controller.setConnected()
        val vm = HerdrMainViewModel(controller)
        HerdrKeepAliveCoordinator.activeSession.value = session
        HerdrKeepAliveCoordinator.activeTerminalSummary.value = summary

        vm.enqueuePromptForActiveTerminal("follow up step", isAgentTui = true, mode = QueuedDispatchMode.FOLLOW_UP)
        val queued = vm.queuedPromptsByAddress.value[addr].orEmpty()
        assertEquals(1, queued.size)

        vm.sendQueuedPromptNow(addr, queued.first().id)
        delay(100)

        val afterFail = vm.queuedPromptsByAddress.value[addr].orEmpty()
        assertEquals(1, afterFail.size)
        assertEquals(QueuedItemDeliveryState.FAILED, afterFail.first().deliveryState)
        assertEquals(QueuedDispatchMode.MANUAL, afterFail.first().mode)
        assertNull(vm.dispatchedReceipts.value[addr])

        // Retry succeeds -> item removed and receipt published.
        session.failSendLine = false
        vm.sendQueuedPromptNow(addr, afterFail.first().id)
        delay(100)

        assertTrue(vm.queuedPromptsByAddress.value[addr].orEmpty().isEmpty())
        assertEquals("follow up step", vm.dispatchedReceipts.value[addr]?.text)
    }

    @Test
    fun transientDisconnectRetainsQueueAndDraftAndReconnectPrunesOnlyGoneTerminals() = runBlocking {
        val t1 = TerminalSummary(address = "t1", name = "keep", state = "live", agentStatus = AgentStateWord.WORKING, turn = 1)
        val t2 = TerminalSummary(address = "t2", name = "gone", state = "live", agentStatus = AgentStateWord.WORKING, turn = 1)
        val s1 = FakeSession("t1")
        val s2 = FakeSession("t2")
        val controller = FakeController(
            initialTerminals = listOf(t1, t2),
            sessionProvider = { addr, _ -> Result.success(if (addr == "t1") s1 else s2) }
        )
        controller.setConnected()
        val vm = HerdrMainViewModel(controller)

        // Populate queue + draft on both t1 and t2.
        HerdrKeepAliveCoordinator.activeSession.value = s1
        HerdrKeepAliveCoordinator.activeTerminalSummary.value = t1
        vm.enqueuePromptForActiveTerminal("keep me", isAgentTui = true)
        vm.updateDraftForTerminal("t1", "draft t1")

        HerdrKeepAliveCoordinator.activeSession.value = s2
        HerdrKeepAliveCoordinator.activeTerminalSummary.value = t2
        vm.enqueuePromptForActiveTerminal("drop after reconnect", isAgentTui = true)

        delay(50)
        assertEquals(1, vm.queuedPromptsByAddress.value["t1"]?.size)
        assertEquals(1, vm.queuedPromptsByAddress.value["t2"]?.size)

        // Simulate SshHcConnectionController disconnect/failure emitting empty terminal list.
        controller.setDisconnectedAndClearTerminals()
        delay(50)

        // Both terminals' queued prompts and drafts must be retained across disconnect!
        assertEquals(1, vm.queuedPromptsByAddress.value["t1"]?.size)
        assertEquals("draft t1", vm.draftsByAddress.value["t1"])
        assertEquals(1, vm.queuedPromptsByAddress.value["t2"]?.size)

        // Reconnect with only t1 alive on host -> t1 keeps its queue & draft, t2 is pruned.
        controller.setConnectedWithTerminals(listOf(t1))
        delay(50)

        assertEquals(1, vm.queuedPromptsByAddress.value["t1"]?.size)
        assertEquals("draft t1", vm.draftsByAddress.value["t1"])
        assertNull(vm.queuedPromptsByAddress.value["t2"])
    }

    private class FakeSession(
        override val address: String,
        var failSendLine: Boolean = false,
        var failSendSubmission: Boolean = false
    ) : TerminalSession {
        private val _mode = MutableStateFlow(AttachMode.TAKEOVER)
        override val mode: StateFlow<AttachMode> = _mode.asStateFlow()
        override val outputFrames: Flow<ByteArray> = MutableSharedFlow()
        override val screenSnapshot: StateFlow<String> = MutableStateFlow("")
        override val dimensions: StateFlow<Pair<Int, Int>> = MutableStateFlow(120 to 40)
        private val _isAttached = MutableStateFlow(true)
        override val isAttached: StateFlow<Boolean> = _isAttached.asStateFlow()

        override suspend fun setMode(newMode: AttachMode) {
            _mode.value = newMode
        }

        override suspend fun sendRawInput(bytes: ByteArray): Result<Unit> =
            if (failSendLine) Result.failure(IOException("raw send failed")) else Result.success(Unit)

        override suspend fun sendLine(text: String): Result<Unit> =
            if (failSendLine) Result.failure(IOException("line send failed")) else Result.success(Unit)

        override suspend fun putFile(fileName: String, bytes: ByteArray): Result<HcPutResult> =
            Result.success(HcPutResult("/tmp/$fileName", bytes.size.toLong()))

        override suspend fun sendSubmission(
            text: String,
            attachmentPaths: List<String>,
            isAgentTui: Boolean,
            submitWithEnter: Boolean
        ): Result<Unit> =
            if (failSendSubmission) Result.failure(IOException("submission failed")) else Result.success(Unit)

        override suspend fun sendSpecialKey(keyName: String): Result<Unit> = Result.success(Unit)
        override suspend fun interrupt(): Result<Unit> = Result.success(Unit)
        override suspend fun requestResize(cols: Int, rows: Int): Result<Unit> = Result.success(Unit)
        override suspend fun detach() {
            _isAttached.value = false
        }
    }

    private class FakeController(
        initialTerminals: List<TerminalSummary>,
        private val sessionProvider: suspend (String, AttachMode) -> Result<TerminalSession>
    ) : HerdrConnectionController {
        private val profile = ConnectionProfile(
            id = "test",
            displayName = "Test",
            host = "192.168.1.100",
            port = 22,
            username = "herdr",
            privateKeyPem = "",
            platform = HostPlatform.UNIX
        )
        private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
        override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()
        private val _terminals = MutableStateFlow(initialTerminals)
        override val terminals: StateFlow<List<TerminalSummary>> = _terminals.asStateFlow()
        private val _machines = MutableStateFlow<List<MachineSummary>>(emptyList())
        override val machines: StateFlow<List<MachineSummary>> = _machines.asStateFlow()

        fun setConnected() {
            _connectionState.value = ConnectionState.Connected(
                profile = profile,
                hello = HcHelloInfo(version = "1.0", coreId = "core-1", coreName = "hc"),
                serverStatus = HcServerStatus(version = "1.0", liveTerminals = _terminals.value.size, finishedTerminals = 0),
                stages = emptyList()
            )
        }

        fun setDisconnectedAndClearTerminals() {
            _terminals.value = emptyList()
            _connectionState.value = ConnectionState.Failed(
                profile = profile,
                failedStage = ConnectionStage.PROTOCOL_HELLO_AND_SYNC,
                errorKind = "NETWORK_UNREACHABLE",
                message = "drop",
                actionableHint = "",
                stages = emptyList()
            )
        }

        fun setConnectedWithTerminals(list: List<TerminalSummary>) {
            _terminals.value = list
            setConnected()
        }

        override suspend fun connect(profile: ConnectionProfile): Result<Unit> = Result.success(Unit)
        override suspend fun disconnect() {
            _terminals.value = emptyList()
            _connectionState.value = ConnectionState.Disconnected
        }
        override suspend fun refreshTerminals(): Result<List<TerminalSummary>> = Result.success(_terminals.value)
        override suspend fun openTerminalSession(address: String, initialMode: AttachMode): Result<TerminalSession> =
            sessionProvider(address, initialMode)
        override suspend fun sendMessageToTerminal(address: String, message: String): Result<Unit> = Result.success(Unit)
        override suspend fun getTerminalDetail(address: String): Result<TerminalSummary> =
            Result.success(_terminals.value.first { it.address == address })
        override suspend fun locateTranscript(
            agentKind: TranscriptAgentKind,
            pid: Long?,
            cwd: String,
            hints: TranscriptLocateHints
        ): Result<TranscriptLocation?> = Result.success(null)
        override suspend fun readTranscriptTail(
            agentKind: TranscriptAgentKind,
            path: String,
            offset: Long,
            windowBytes: Long,
            minInitialTurns: Int
        ): Result<TranscriptChunkResult> = Result.failure(UnsupportedOperationException())
        override suspend fun readTranscriptHead(
            agentKind: TranscriptAgentKind,
            path: String,
            beforeOffset: Long,
            windowBytes: Long
        ): Result<TranscriptChunkResult> = Result.failure(UnsupportedOperationException())
        override suspend fun readTranscriptStepOutput(
            agentKind: TranscriptAgentKind,
            path: String,
            stepIndex: Int
        ): Result<String> = Result.failure(UnsupportedOperationException())
    }
}
