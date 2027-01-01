package dev.herdr.android.ui

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import dev.herdr.android.connection.ConnectionProfile
import dev.herdr.android.connection.ConnectionState
import dev.herdr.android.connection.HerdrConnectionController
import dev.herdr.android.connection.HostPlatform
import dev.herdr.android.connection.ZeroTierOverlayRegistry
import dev.herdr.android.connection.ZeroTierOverlayState
import dev.herdr.android.connection.ZeroTierOverlayTransport
import dev.herdr.android.protocol.AttachMode
import dev.herdr.android.protocol.MachineSummary
import dev.herdr.android.protocol.TerminalSession
import dev.herdr.android.protocol.TerminalSummary
import dev.herdr.android.protocol.TranscriptAgentKind
import dev.herdr.android.protocol.TranscriptChunkResult
import dev.herdr.android.protocol.TranscriptLocateHints
import dev.herdr.android.protocol.TranscriptLocation
import dev.herdr.android.security.HerdrSecretStore
import dev.herdr.android.security.HerdrSecretStoreTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import javax.net.SocketFactory

@OptIn(ExperimentalCoroutinesApi::class)
class HerdrMainViewModelProfileConfigTest {
    private lateinit var rootDir: File
    private lateinit var fakeContext: FakeAppContext
    private lateinit var fakeController: StubConnectionController
    private lateinit var secretStore: HerdrSecretStore
    private var previousTransport: ZeroTierOverlayTransport? = null

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        rootDir = Files.createTempDirectory("herdr-vm-profile-config-test").toFile()
        fakeContext = FakeAppContext(rootDir)
        fakeController = StubConnectionController()
        secretStore =
            HerdrSecretStore(
                HerdrSecretStoreTest.InMemorySharedPreferences(),
                HerdrSecretStoreTest.JvmAesGcmCipher(),
            )
        previousTransport = ZeroTierOverlayRegistry.transport
        ZeroTierOverlayRegistry.transport = null
    }

    @After
    fun tearDown() {
        ZeroTierOverlayRegistry.transport = previousTransport
        dev.herdr.android.service.HerdrKeepAliveCoordinator.onDisconnectRequested = null
        dev.herdr.android.service.HerdrKeepAliveCoordinator.onNetworkAvailable = null
        Dispatchers.resetMain()
        rootDir.deleteRecursively()
    }

    @Test
    fun persistsAndRestoresUnixAndAutoPlatformAcrossColdStart() {
        val connPrefs = fakeContext.getSharedPreferences("herdr_connection_prefs", Context.MODE_PRIVATE)
        val firstVm = createViewModel()
        firstVm.initializeFromContext(
            context = fakeContext,
            launchExtras = null,
            allowDebugIntentOverrides = false,
            runUpdateCheck = false,
        )

        firstVm.updateProfile { it.copy(platform = HostPlatform.UNIX) }
        assertEquals(HostPlatform.UNIX.name, connPrefs.getString("platform", null))

        val restartedUnixVm = createViewModel()
        restartedUnixVm.initializeFromContext(
            context = fakeContext,
            launchExtras = null,
            allowDebugIntentOverrides = false,
            runUpdateCheck = false,
        )
        assertEquals(HostPlatform.UNIX, restartedUnixVm.profile.value.platform)

        restartedUnixVm.updateProfile { it.copy(platform = HostPlatform.AUTO) }
        assertEquals(HostPlatform.AUTO.name, connPrefs.getString("platform", null))

        val restartedAutoVm = createViewModel()
        restartedAutoVm.initializeFromContext(
            context = fakeContext,
            launchExtras = null,
            allowDebugIntentOverrides = false,
            runUpdateCheck = false,
        )
        assertEquals(HostPlatform.AUTO, restartedAutoVm.profile.value.platform)
    }

    @Test
    fun missingOrUnknownPlatformInPrefsFallsBackToWindows() {
        val connPrefs = fakeContext.getSharedPreferences("herdr_connection_prefs", Context.MODE_PRIVATE)

        // Legacy preferences without "platform" key
        val legacyVm = createViewModel()
        legacyVm.initializeFromContext(
            context = fakeContext,
            launchExtras = null,
            allowDebugIntentOverrides = false,
            runUpdateCheck = false,
        )
        assertEquals(HostPlatform.WINDOWS, legacyVm.profile.value.platform)

        // Unknown enum name in preferences
        connPrefs.edit().putString("platform", "UNKNOWN_PLATFORM").apply()
        val unknownVm = createViewModel()
        unknownVm.initializeFromContext(
            context = fakeContext,
            launchExtras = null,
            allowDebugIntentOverrides = false,
            runUpdateCheck = false,
        )
        assertEquals(HostPlatform.WINDOWS, unknownVm.profile.value.platform)
    }

    @Test
    fun lanAndZeroTierPresetsPreserveCurrentPlatform() {
        val vm = createViewModel()
        vm.initializeFromContext(
            context = fakeContext,
            launchExtras = null,
            allowDebugIntentOverrides = false,
            runUpdateCheck = false,
        )

        vm.updateProfile { it.copy(platform = HostPlatform.UNIX) }
        vm.applyLanPreset()
        assertEquals(HostPlatform.UNIX, vm.profile.value.platform)
        assertFalse(vm.profile.value.useBuiltInZeroTier)

        vm.applyPreset(isDemoPreview = false)
        assertEquals(HostPlatform.UNIX, vm.profile.value.platform)
        assertTrue(vm.profile.value.useBuiltInZeroTier)

        vm.updateProfile { it.copy(platform = HostPlatform.AUTO) }
        vm.applyLanPreset()
        assertEquals(HostPlatform.AUTO, vm.profile.value.platform)

        vm.applyPreset(isDemoPreview = false)
        assertEquals(HostPlatform.AUTO, vm.profile.value.platform)
        assertTrue(vm.profile.value.useBuiltInZeroTier)
    }

    @Test
    fun importCustomPlanetAndResetBuiltInPlanetSynchronizeProfileAndPrefs() {
        val connPrefs = fakeContext.getSharedPreferences("herdr_connection_prefs", Context.MODE_PRIVATE)
        val expectedPath = File(File(fakeContext.filesDir, "zerotier_node"), "planet.custom").absolutePath
        val fakeTransport = FakeZeroTierTransport(importResult = Result.success(expectedPath))
        ZeroTierOverlayRegistry.transport = fakeTransport

        val vm = createViewModel()
        vm.initializeFromContext(
            context = fakeContext,
            launchExtras = null,
            allowDebugIntentOverrides = false,
            runUpdateCheck = false,
        )

        vm.importCustomPlanet(byteArrayOf(0x01, 0x02, 0x03, 0x04), "custom.planet")
        assertEquals(expectedPath, vm.profile.value.zeroTierCustomPlanetPath)
        assertEquals(expectedPath, connPrefs.getString("zt_custom_planet_path", null))

        vm.resetBuiltInPlanet()
        assertEquals("", vm.profile.value.zeroTierCustomPlanetPath)
        assertEquals("", connPrefs.getString("zt_custom_planet_path", null))
    }

    @Test
    fun importCustomPlanetFailureDoesNotOverwriteExistingPlanetPath() {
        val connPrefs = fakeContext.getSharedPreferences("herdr_connection_prefs", Context.MODE_PRIVATE)
        val initialPath = "/data/user/0/dev.herdr.android/files/zerotier_node/planet.custom"
        val fakeTransport = FakeZeroTierTransport(importResult = Result.failure(IllegalArgumentException("bad planet")))
        ZeroTierOverlayRegistry.transport = fakeTransport

        val vm = createViewModel()
        vm.initializeFromContext(
            context = fakeContext,
            launchExtras = null,
            allowDebugIntentOverrides = false,
            runUpdateCheck = false,
        )
        vm.updateProfile { it.copy(zeroTierCustomPlanetPath = initialPath) }

        vm.importCustomPlanet(byteArrayOf(0x00), "broken.planet")
        assertEquals(initialPath, vm.profile.value.zeroTierCustomPlanetPath)
        assertEquals(initialPath, connPrefs.getString("zt_custom_planet_path", null))
    }

    private fun createViewModel(): HerdrMainViewModel =
        HerdrMainViewModel(
            controller = fakeController,
            secretStoreFactory = { secretStore },
        )

    private class FakeZeroTierTransport(
        private val importResult: Result<String>,
        private val resetResult: Result<Unit> = Result.success(Unit),
    ) : ZeroTierOverlayTransport {
        override val state: StateFlow<ZeroTierOverlayState> = MutableStateFlow(ZeroTierOverlayState()).asStateFlow()

        override suspend fun ensureReadyAndCreateSocketFactory(
            profile: ConnectionProfile,
            onProgress: (String) -> Unit,
        ): SocketFactory = throw UnsupportedOperationException()

        override suspend fun importIdentitySecret(identitySecretText: String): Result<String> {
            check(identitySecretText.isNotEmpty())
            return Result.success("0123456789")
        }

        override suspend fun exportIdentitySecret(): Result<String> = Result.success("secret")

        override suspend fun importCustomPlanet(
            planetBytes: ByteArray,
            label: String,
        ): Result<String> = importResult

        override suspend fun resetToBuiltInPlanet(): Result<Unit> = resetResult

        override fun cancelPending() = Unit
    }

    private class FakeAppContext(
        root: File,
    ) : ContextWrapper(null) {
        private val internalFilesDir = File(root, "files").apply { mkdirs() }
        private val externalFilesDir = File(root, "external_files").apply { mkdirs() }
        private val prefsMap = mutableMapOf<String, HerdrSecretStoreTest.InMemorySharedPreferences>()

        override fun getApplicationContext(): Context = this

        override fun getFilesDir(): File = internalFilesDir

        override fun getExternalFilesDir(type: String?): File = externalFilesDir

        override fun getSharedPreferences(
            name: String,
            mode: Int,
        ): SharedPreferences = prefsMap.getOrPut(name) { HerdrSecretStoreTest.InMemorySharedPreferences() }
    }

    private class StubConnectionController : HerdrConnectionController {
        override val connectionState: StateFlow<ConnectionState> =
            MutableStateFlow<ConnectionState>(ConnectionState.Disconnected).asStateFlow()
        override val terminals: StateFlow<List<TerminalSummary>> =
            MutableStateFlow<List<TerminalSummary>>(emptyList()).asStateFlow()
        override val machines: StateFlow<List<MachineSummary>> =
            MutableStateFlow<List<MachineSummary>>(emptyList()).asStateFlow()

        override suspend fun connect(profile: ConnectionProfile): Result<Unit> = Result.success(Unit)

        override suspend fun disconnect() = Unit

        override suspend fun refreshTerminals(): Result<List<TerminalSummary>> = Result.success(emptyList())

        override suspend fun openTerminalSession(
            address: String,
            initialMode: AttachMode,
        ): Result<TerminalSession> = Result.failure(UnsupportedOperationException())

        override suspend fun sendMessageToTerminal(
            address: String,
            message: String,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun getTerminalDetail(address: String): Result<TerminalSummary> = unsupportedResult()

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
        ): Result<TranscriptChunkResult> = Result.failure(UnsupportedOperationException())

        override suspend fun readTranscriptStepOutput(
            agentKind: TranscriptAgentKind,
            path: String,
            stepIndex: Int,
        ): Result<String> = Result.success("")

        private fun <T> unsupportedResult(): Result<T> = Result.failure(UnsupportedOperationException())
    }
}
