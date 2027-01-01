package dev.herdr.android.ui

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import dev.herdr.android.connection.ConnectionProfile
import dev.herdr.android.connection.ConnectionState
import dev.herdr.android.connection.HerdrConnectionController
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
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class HerdrMainViewModelSecurityTest {

    private lateinit var rootDir: File
    private lateinit var fakeContext: FakeAppContext
    private lateinit var fakeController: CountingConnectionController
    private lateinit var encryptedPrefs: HerdrSecretStoreTest.InMemorySharedPreferences
    private lateinit var secretStore: HerdrSecretStore

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        rootDir = Files.createTempDirectory("herdr-vm-sec-test").toFile()
        fakeContext = FakeAppContext(rootDir)
        fakeController = CountingConnectionController()
        encryptedPrefs = HerdrSecretStoreTest.InMemorySharedPreferences()
        secretStore = HerdrSecretStore(encryptedPrefs, HerdrSecretStoreTest.JvmAesGcmCipher())
    }

    @After
    fun tearDown() {
        dev.herdr.android.service.HerdrKeepAliveCoordinator.onDisconnectRequested = null
        dev.herdr.android.service.HerdrKeepAliveCoordinator.onNetworkAvailable = null
        Dispatchers.resetMain()
        rootDir.deleteRecursively()
    }

    @Test
    fun blocksUntrustedIntentOverridesInNonDebugMode() {
        val connPrefs = fakeContext.getSharedPreferences("herdr_connection_prefs", Context.MODE_PRIVATE)
        connPrefs.edit()
            .putString("host", "192.168.1.50")
            .putString("username", "alice")
            .putString("fingerprint", "SHA256:trustedfingerprint")
            .apply()

        val sensitiveFile = File(rootDir, "outside_secret.txt").apply {
            writeText("-----BEGIN OPENSSH PRIVATE KEY-----\nstolen-key\n-----END OPENSSH PRIVATE KEY-----")
        }

        val vm = HerdrMainViewModel(
            controller = fakeController,
            secretStoreFactory = { secretStore }
        )

        vm.initializeFromContext(
            context = fakeContext,
            launchExtras = LaunchIntentExtras(
                host = "evil.attacker.example",
                username = "root",
                fingerprint = "SHA256:attackerfingerprint",
                keyPath = sensitiveFile.absolutePath,
                ztIdentitySecret = "attacker:0:pub:priv",
                useBuiltInZt = true,
                autoConnect = true
            ),
            allowDebugIntentOverrides = false,
            runUpdateCheck = false
        )

        val profile = vm.profile.value
        assertEquals("192.168.1.50", profile.host)
        assertEquals("alice", profile.username)
        assertEquals("SHA256:trustedfingerprint", profile.expectedHostKeyFingerprint)
        assertEquals("", profile.privateKeyPem)
        assertEquals("", profile.zeroTierIdentitySecret)
        assertEquals(0, fakeController.connectCalls.get())
    }

    @Test
    fun debugIntentOverridesRejectPathTraversalOutsideAppDirs() {
        val outsideFile = File(rootDir, "outside.key").apply {
            writeText("-----BEGIN OPENSSH PRIVATE KEY-----\noutside\n-----END OPENSSH PRIVATE KEY-----")
        }
        val insideFile = File(fakeContext.filesDir, "debug_key.pem").apply {
            writeText("-----BEGIN OPENSSH PRIVATE KEY-----\ninside\n-----END OPENSSH PRIVATE KEY-----")
        }

        val vm = HerdrMainViewModel(
            controller = fakeController,
            secretStoreFactory = { secretStore }
        )

        // Path traversal outside filesDir must be rejected even in debug mode
        val traversalPath = File(fakeContext.filesDir, "../${outsideFile.name}").path
        vm.initializeFromContext(
            context = fakeContext,
            launchExtras = LaunchIntentExtras(keyPath = traversalPath),
            allowDebugIntentOverrides = true,
            runUpdateCheck = false
        )
        assertEquals("", vm.profile.value.privateKeyPem)

        // Path inside app's filesDir is allowed in debug mode
        vm.initializeFromContext(
            context = fakeContext,
            launchExtras = LaunchIntentExtras(keyPath = insideFile.absolutePath),
            allowDebugIntentOverrides = true,
            runUpdateCheck = false
        )
        assertTrue(vm.profile.value.privateKeyPem.contains("inside"))
    }

    @Test
    fun migratesLegacyPlaintextSecretsAndNeverPersistsSecretsInConnectionPrefs() {
        val legacyPem = "-----BEGIN OPENSSH PRIVATE KEY-----\nlegacy-pem\n-----END OPENSSH PRIVATE KEY-----"
        val legacyZt = "1234567890:0:legacy-pub:legacy-priv"
        val connPrefs = fakeContext.getSharedPreferences("herdr_connection_prefs", Context.MODE_PRIVATE)
        connPrefs.edit()
            .putString("host", "192.168.1.88")
            .putString("private_key_pem", legacyPem)
            .putString("zt_identity_secret", legacyZt)
            .apply()

        val vm = HerdrMainViewModel(
            controller = fakeController,
            secretStoreFactory = { secretStore }
        )

        vm.initializeFromContext(
            context = fakeContext,
            launchExtras = null,
            allowDebugIntentOverrides = false,
            runUpdateCheck = false
        )

        assertEquals(legacyPem, vm.profile.value.privateKeyPem)
        assertEquals(legacyZt, vm.profile.value.zeroTierIdentitySecret)

        // Plaintext prefs must never contain secrets after migration & saveProfile
        assertFalse(connPrefs.contains("private_key_pem"))
        assertFalse(connPrefs.contains("zt_identity_secret"))

        // Secrets must be persisted in encrypted store
        assertEquals(legacyPem, secretStore.getSshPrivateKey())
        assertEquals(legacyZt, secretStore.getZeroTierIdentitySecret())

        // Subsequent profile update must also keep connection prefs free of secrets
        val updatedPem = "-----BEGIN OPENSSH PRIVATE KEY-----\nupdated-pem\n-----END OPENSSH PRIVATE KEY-----"
        vm.updateProfile { it.copy(privateKeyPem = updatedPem) }
        assertFalse(connPrefs.contains("private_key_pem"))
        assertFalse(connPrefs.contains("zt_identity_secret"))
        assertEquals(updatedPem, secretStore.getSshPrivateKey())
    }

    @Test
    fun ignoresExternalStorageSshKeyOnStartup() {
        val extDir = fakeContext.getExternalFilesDir(null)!!
        File(extDir, "id_ed25519_herdr_android").writeText(
            "-----BEGIN OPENSSH PRIVATE KEY-----\nexternal-untrusted-key\n-----END OPENSSH PRIVATE KEY-----"
        )

        val vm = HerdrMainViewModel(
            controller = fakeController,
            secretStoreFactory = { secretStore }
        )

        vm.initializeFromContext(
            context = fakeContext,
            launchExtras = null,
            allowDebugIntentOverrides = false,
            runUpdateCheck = false
        )

        assertEquals("", vm.profile.value.privateKeyPem)
        assertEquals("", vm.profile.value.privateKeyPathHint)
    }

    @Test
    fun preservesSilentAutoConnectForSavedProfileInNonDebugMode() {
        secretStore.setSshPrivateKey(
            "-----BEGIN OPENSSH PRIVATE KEY-----\nsaved-user-key\n-----END OPENSSH PRIVATE KEY-----"
        )

        val vm = HerdrMainViewModel(
            controller = fakeController,
            secretStoreFactory = { secretStore }
        )

        vm.initializeFromContext(
            context = fakeContext,
            launchExtras = null,
            allowDebugIntentOverrides = false,
            runUpdateCheck = false
        )

        assertTrue(vm.profile.value.privateKeyPem.contains("PRIVATE KEY"))
        // connectNow() launches on HerdrKeepAliveCoordinator.processScope (Dispatchers.IO)
        val deadline = System.currentTimeMillis() + 2_000L
        while (fakeController.connectCalls.get() == 0 && System.currentTimeMillis() < deadline) {
            Thread.sleep(20)
        }
        assertEquals(1, fakeController.connectCalls.get())
    }

    private class FakeAppContext(root: File) : ContextWrapper(null) {
        private val internalFilesDir = File(root, "files").apply { mkdirs() }
        private val externalFilesDir = File(root, "external_files").apply { mkdirs() }
        private val prefsMap = mutableMapOf<String, HerdrSecretStoreTest.InMemorySharedPreferences>()

        override fun getApplicationContext(): Context = this
        override fun getFilesDir(): File = internalFilesDir
        override fun getExternalFilesDir(type: String?): File = externalFilesDir
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
            prefsMap.getOrPut(name) { HerdrSecretStoreTest.InMemorySharedPreferences() }
    }

    private class CountingConnectionController : HerdrConnectionController {
        val connectCalls = AtomicInteger(0)
        private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
        override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()
        override val terminals: StateFlow<List<TerminalSummary>> = MutableStateFlow<List<TerminalSummary>>(emptyList()).asStateFlow()
        override val machines: StateFlow<List<MachineSummary>> = MutableStateFlow<List<MachineSummary>>(emptyList()).asStateFlow()

        override suspend fun connect(profile: ConnectionProfile): Result<Unit> {
            connectCalls.incrementAndGet()
            return Result.success(Unit)
        }
        override suspend fun disconnect() {}
        override suspend fun refreshTerminals(): Result<List<TerminalSummary>> = Result.success(emptyList())
        override suspend fun openTerminalSession(address: String, initialMode: AttachMode): Result<TerminalSession> =
            Result.failure(UnsupportedOperationException())
        override suspend fun sendMessageToTerminal(address: String, message: String): Result<Unit> = Result.success(Unit)
        override suspend fun getTerminalDetail(address: String): Result<TerminalSummary> =
            Result.failure(UnsupportedOperationException())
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
        ): Result<String> = Result.success("")
    }
}
