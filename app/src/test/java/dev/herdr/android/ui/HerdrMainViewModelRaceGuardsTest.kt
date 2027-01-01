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
import dev.herdr.android.protocol.TranscriptRawEvent
import dev.herdr.android.service.HerdrKeepAliveCoordinator
import dev.herdr.android.ui.terminal.TerminalTranscriptUiState
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

@OptIn(ExperimentalCoroutinesApi::class)
class HerdrMainViewModelRaceGuardsTest {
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
    fun attachTerminalCancelsWatcherBeforeDetachAndDoesNotSnapBackOnSlowOpen() =
        runBlocking {
            val t1 = TerminalSummary(address = "t1", name = "old", state = "live", agentStatus = AgentStateWord.IDLE)
            val t2 = TerminalSummary(address = "t2", name = "new", state = "live", agentStatus = AgentStateWord.IDLE)
            val openedAddresses = CopyOnWriteArrayList<String>()
            val s1 = StubTerminalSession("t1")
            val s2 = StubTerminalSession("t2")

            val controller =
                StubConnectionController(
                    initialTerminals = listOf(t1, t2),
                    onOpenSession = { addr, _ ->
                        openedAddresses.add(addr)
                        if (addr == "t2") {
                            delay(800) // Longer than watchSessionAttachment's 600ms delay
                            Result.success(s2)
                        } else {
                            Result.success(s1)
                        }
                    },
                )
            controller.markConnected()
            HerdrKeepAliveCoordinator.userWantsConnectionAlive = true

            val vm = HerdrMainViewModel(controller)
            vm.attachTerminal(t1, AttachMode.OBSERVE)
            delay(100)
            assertEquals("t1", vm.activeSession.value?.address)

            // Switch to t2 where openTerminalSession takes 800ms (> 600ms).
            // Old watcher must be cancelled so t1 is never reattached.
            vm.attachTerminal(t2, AttachMode.TAKEOVER)
            delay(1000)

            assertEquals("t2", vm.activeSession.value?.address)
            assertEquals("t2", vm.activeTerminalSummary.value?.address)
            assertEquals(listOf("t1", "t2"), openedAddresses.toList())
            assertFalse(s1.isAttached.value)
        }

    @Test
    fun attachTerminalFailureClearsActiveTerminalSummaryWhenNoSessionActive() =
        runBlocking {
            val t1 = TerminalSummary(address = "t1", name = "broken", state = "live", agentStatus = AgentStateWord.IDLE)
            val controller =
                StubConnectionController(
                    initialTerminals = listOf(t1),
                    onOpenSession = { _, _ -> Result.failure(IOException("open failed")) },
                )
            controller.markConnected()
            val vm = HerdrMainViewModel(controller)

            vm.attachTerminal(t1, AttachMode.OBSERVE)
            delay(100)

            assertNull(vm.activeSession.value)
            assertNull(vm.activeTerminalSummary.value)
            assertEquals(HerdrToastLevel.ERROR, vm.toastBanner.value?.level)
            assertTrue(
                vm.toastBanner.value
                    ?.text
                    .orEmpty()
                    .contains("打开终端流失败"),
            )
        }

    @Test
    fun toggleAttachModeCatchesIllegalStateAndIoExceptionWithoutMutatingLastDesiredMode() =
        runBlocking {
            val session = StubTerminalSession("t1", initialMode = AttachMode.OBSERVE)
            val controller = StubConnectionController(initialTerminals = emptyList())
            val vm = HerdrMainViewModel(controller)
            HerdrKeepAliveCoordinator.activeSession.value = session
            vm.lastDesiredAttachMode = AttachMode.OBSERVE

            session.setModeError = IllegalStateException("Terminal is detached")
            vm.toggleAttachMode()
            delay(50)

            assertEquals(AttachMode.OBSERVE, vm.lastDesiredAttachMode)
            assertEquals(HerdrToastLevel.ERROR, vm.toastBanner.value?.level)
            assertTrue(
                vm.toastBanner.value
                    ?.text
                    .orEmpty()
                    .contains("切换模式失败"),
            )

            session.setModeError = IOException("RPC timeout")
            vm.toggleAttachMode()
            delay(50)

            assertEquals(AttachMode.OBSERVE, vm.lastDesiredAttachMode)
            assertEquals(HerdrToastLevel.ERROR, vm.toastBanner.value?.level)
            assertTrue(
                vm.toastBanner.value
                    ?.text
                    .orEmpty()
                    .contains("RPC timeout"),
            )

            // Succeeds once error clears.
            session.setModeError = null
            vm.toggleAttachMode()
            delay(50)

            assertEquals(AttachMode.TAKEOVER, vm.lastDesiredAttachMode)
            assertEquals(AttachMode.TAKEOVER, session.mode.value)
        }

    @Test
    fun connectNowFailoverPreservesLanProfileOnFailureAndAvoidsConcurrentAutoReconnect() =
        runBlocking {
            val connectAttempts = CopyOnWriteArrayList<ConnectionProfile>()
            val controller =
                StubConnectionController(
                    initialTerminals = emptyList(),
                    onConnect = { profile, stateFlow ->
                        connectAttempts.add(profile)
                        delay(120)
                        stateFlow.value =
                            ConnectionState.Failed(
                                profile = profile,
                                failedStage = ConnectionStage.NETWORK_REACHABILITY,
                                errorKind = "NETWORK_UNREACHABLE",
                                message = "unreachable",
                                actionableHint = "",
                                stages = emptyList(),
                            )
                        Result.failure(IOException("unreachable"))
                    },
                )
            // Simulate previously connected state so ensureKeepAliveMonitor would try auto-reconnect if unguarded.
            controller.markConnected()
            val vm = HerdrMainViewModel(controller)
            val lanProfile =
                vm.profile.value.copy(
                    host = "192.168.1.50",
                    useBuiltInZeroTier = false,
                    zeroTierNetworkId = "0123456789abcdef",
                )
            vm.updateProfile { lanProfile }

            vm.connectNow()
            delay(450)

            // Exactly 2 attempts: initial LAN + ZeroTier failover (no concurrent background auto-reconnect).
            assertEquals(2, connectAttempts.size)
            assertFalse(connectAttempts[0].useBuiltInZeroTier)
            assertTrue(connectAttempts[1].useBuiltInZeroTier)

            // Saved LAN profile must remain intact because ZeroTier failover failed.
            assertEquals("192.168.1.50", vm.profile.value.host)
            assertFalse(vm.profile.value.useBuiltInZeroTier)
        }

    @Test
    fun loadEarlierTranscriptTurnsUsesMutexAndDiscardsStaleChunkOnSessionOrPathChange() =
        runBlocking {
            val addr = "t1"
            val headRequestStarted = CompletableDeferred<Unit>()
            val allowHeadResponse = CompletableDeferred<Unit>()

            val controller =
                StubConnectionController(
                    initialTerminals = emptyList(),
                    onReadTranscriptHead = { _, _, _ ->
                        headRequestStarted.complete(Unit)
                        allowHeadResponse.await()
                        Result.success(
                            TranscriptChunkResult(
                                path = "/tmp/sess-1.jsonl",
                                startOffset = 0L,
                                nextOffset = 100L,
                                fileSize = 200L,
                                hasEarlier = false,
                                events = listOf(TranscriptRawEvent.UserMessage(lineByteOffset = 10L, text = "stale old turn")),
                            ),
                        )
                    },
                )
            val vm = HerdrMainViewModel(controller)

            val initial =
                TerminalTranscriptUiState(
                    address = addr,
                    agentKind = TranscriptAgentKind.CLAUDE,
                    sessionId = "sess-1",
                    path = "/tmp/sess-1.jsonl",
                    headOffset = 100L,
                    tailOffset = 200L,
                    hasEarlier = true,
                    events = listOf(TranscriptRawEvent.UserMessage(lineByteOffset = 120L, text = "current turn")),
                )
            vm.setTranscriptStateForTest(addr, initial)

            vm.loadEarlierTranscriptTurns(addr)
            headRequestStarted.await()

            // Verify per-address mutex was registered and isLoadingEarlier is true.
            assertNotNull(vm.transcriptSyncMutexes[addr])
            assertTrue(vm.transcriptStatesByAddress.value[addr]!!.isLoadingEarlier)

            // Mid-fetch: session rotates to a new sessionId & path.
            val rotated =
                TerminalTranscriptUiState(
                    address = addr,
                    agentKind = TranscriptAgentKind.CLAUDE,
                    sessionId = "sess-2",
                    path = "/tmp/sess-2.jsonl",
                    headOffset = 50L,
                    tailOffset = 80L,
                    hasEarlier = true,
                    isLoadingEarlier = false,
                    events = listOf(TranscriptRawEvent.UserMessage(lineByteOffset = 60L, text = "fresh session turn")),
                )
            vm.setTranscriptStateForTest(addr, rotated)

            // Release stale head chunk response.
            allowHeadResponse.complete(Unit)
            delay(100)

            val finalState = vm.transcriptStatesByAddress.value[addr]!!
            assertEquals("sess-2", finalState.sessionId)
            assertEquals("/tmp/sess-2.jsonl", finalState.path)
            assertEquals(1, finalState.events.size)
            assertEquals("fresh session turn", (finalState.events.first() as TranscriptRawEvent.UserMessage).text)
        }

    private class StubTerminalSession(
        override val address: String,
        initialMode: AttachMode = AttachMode.OBSERVE,
    ) : TerminalSession {
        var setModeError: Throwable? = null
        private val _mode = MutableStateFlow(initialMode)
        override val mode: StateFlow<AttachMode> = _mode.asStateFlow()
        override val outputFrames: Flow<ByteArray> = MutableSharedFlow()
        override val screenSnapshot: StateFlow<String> = MutableStateFlow("")
        override val dimensions: StateFlow<Pair<Int, Int>> = MutableStateFlow(120 to 40)
        private val _isAttached = MutableStateFlow(true)
        override val isAttached: StateFlow<Boolean> = _isAttached.asStateFlow()

        override suspend fun setMode(newMode: AttachMode) {
            setModeError?.let { throw it }
            _mode.value = newMode
        }

        override suspend fun sendRawInput(bytes: ByteArray): Result<Unit> = Result.success(Unit)

        override suspend fun sendLine(text: String): Result<Unit> = Result.success(Unit)

        override suspend fun putFile(
            fileName: String,
            bytes: ByteArray,
        ): Result<HcPutResult> = Result.success(HcPutResult("/tmp/$fileName", bytes.size.toLong()))

        override suspend fun sendSubmission(
            text: String,
            attachmentPaths: List<String>,
            isAgentTui: Boolean,
            submitWithEnter: Boolean,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun sendSpecialKey(keyName: String): Result<Unit> = Result.success(Unit)

        override suspend fun interrupt(): Result<Unit> = Result.success(Unit)

        override suspend fun requestResize(
            cols: Int,
            rows: Int,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun detach() {
            _isAttached.value = false
        }
    }

    private class StubConnectionController(
        initialTerminals: List<TerminalSummary>,
        private val onConnect: suspend (
            ConnectionProfile,
            MutableStateFlow<ConnectionState>,
        ) -> Result<Unit> = { _, _ -> Result.success(Unit) },
        private val onOpenSession: suspend (String, AttachMode) -> Result<TerminalSession> = { addr, mode ->
            Result.success(StubTerminalSession(addr, mode))
        },
        private val onReadTranscriptHead: suspend (TranscriptAgentKind, String, Long) -> Result<TranscriptChunkResult> = { _, _, _ ->
            Result.failure(UnsupportedOperationException())
        },
    ) : HerdrConnectionController {
        private val defaultProfile =
            ConnectionProfile(
                id = "stub",
                displayName = "Stub",
                host = "192.168.1.100",
                port = 22,
                username = "herdr",
                privateKeyPem = "",
                platform = HostPlatform.UNIX,
            )
        private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
        override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()
        private val _terminals = MutableStateFlow(initialTerminals)
        override val terminals: StateFlow<List<TerminalSummary>> = _terminals.asStateFlow()
        private val _machines = MutableStateFlow<List<MachineSummary>>(emptyList())
        override val machines: StateFlow<List<MachineSummary>> = _machines.asStateFlow()

        fun markConnected() {
            _connectionState.value =
                ConnectionState.Connected(
                    profile = defaultProfile,
                    hello = HcHelloInfo(version = "1.0", coreId = "core-1", coreName = "hc"),
                    serverStatus = HcServerStatus(version = "1.0", liveTerminals = _terminals.value.size, finishedTerminals = 0),
                    stages = emptyList(),
                )
        }

        override suspend fun connect(profile: ConnectionProfile): Result<Unit> = onConnect(profile, _connectionState)

        override suspend fun disconnect() {
            _terminals.value = emptyList()
            _connectionState.value = ConnectionState.Disconnected
        }

        override suspend fun refreshTerminals(): Result<List<TerminalSummary>> = Result.success(_terminals.value)

        override suspend fun openTerminalSession(
            address: String,
            initialMode: AttachMode,
        ): Result<TerminalSession> = onOpenSession(address, initialMode)

        override suspend fun sendMessageToTerminal(
            address: String,
            message: String,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun getTerminalDetail(address: String): Result<TerminalSummary> =
            Result.success(_terminals.value.first { it.address == address })

        override suspend fun locateTranscript(
            agentKind: TranscriptAgentKind,
            pid: Long?,
            cwd: String,
            hints: TranscriptLocateHints,
        ): Result<TranscriptLocation?> = Result.success(null)

        override suspend fun readTranscriptTail(
            agentKind: TranscriptAgentKind,
            path: String,
            offset: Long,
            windowBytes: Long,
            minInitialTurns: Int,
        ): Result<TranscriptChunkResult> = Result.failure(UnsupportedOperationException())

        override suspend fun readTranscriptHead(
            agentKind: TranscriptAgentKind,
            path: String,
            beforeOffset: Long,
            windowBytes: Long,
        ): Result<TranscriptChunkResult> = onReadTranscriptHead(agentKind, path, beforeOffset)

        override suspend fun readTranscriptStepOutput(
            agentKind: TranscriptAgentKind,
            path: String,
            stepIndex: Int,
        ): Result<String> = Result.failure(UnsupportedOperationException())
    }
}
