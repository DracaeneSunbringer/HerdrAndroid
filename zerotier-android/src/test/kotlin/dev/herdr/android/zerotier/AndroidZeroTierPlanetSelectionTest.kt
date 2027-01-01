package dev.herdr.android.zerotier

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

class AndroidZeroTierPlanetSelectionTest {

    private lateinit var rootDir: File
    private lateinit var fakeContext: FakeZeroTierContext

    @Before
    fun setUp() {
        rootDir = Files.createTempDirectory("herdr-zt-planet-test").toFile()
        fakeContext = FakeZeroTierContext(rootDir)
    }

    @After
    fun tearDown() {
        rootDir.deleteRecursively()
    }

    @Test
    fun ignoresPlanetFilePlacedInExternalStorage() {
        val extPlanet = File(fakeContext.getExternalFilesDir(null)!!, "planet")
        extPlanet.writeBytes(byteArrayOf(1, 2, 3, 4, 5, 6))

        val transport = AndroidZeroTierOverlayTransport(fakeContext)
        try {
            transport.selectedPlanet("")
            fail("Expected IOException when only external storage planet exists")
        } catch (_: IOException) {
            // expected
        }

        val privatePlanet = File(File(fakeContext.filesDir, "zerotier_node"), "planet.custom")
        assertFalse(privatePlanet.exists())
    }

    @Test
    fun loadsExplicitlyImportedPrivatePlanetFile() {
        val expectedBytes = byteArrayOf(0x01, 0x02, 0x03, 0x04)
        val ztDir = File(fakeContext.filesDir, "zerotier_node").apply { mkdirs() }
        File(ztDir, "planet.custom").writeBytes(expectedBytes)

        val transport = AndroidZeroTierOverlayTransport(fakeContext)
        val selected = transport.selectedPlanet("")
        assertArrayEquals(expectedBytes, selected.bytes)
    }

    private class FakeZeroTierContext(root: File) : ContextWrapper(null) {
        private val internalFilesDir = File(root, "files").apply { mkdirs() }
        private val externalFilesDir = File(root, "external_files").apply { mkdirs() }
        private val prefs = SimplePrefs()

        override fun getApplicationContext(): Context = this
        override fun getFilesDir(): File = internalFilesDir
        override fun getExternalFilesDir(type: String?): File = externalFilesDir
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = prefs
    }

    private class SimplePrefs : SharedPreferences {
        private val map = mutableMapOf<String, Any?>()
        override fun getAll(): MutableMap<String, *> = map
        override fun getString(key: String?, defValue: String?): String? = map[key] as? String ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
        override fun getInt(key: String?, defValue: Int): Int = map[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = map[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = map[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = map.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            override fun putString(key: String?, value: String?) = apply { if (key != null) map[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply {}
            override fun putInt(key: String?, value: Int) = apply { if (key != null) map[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) map[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) map[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) map[key] = value }
            override fun remove(key: String?) = apply { if (key != null) map.remove(key) }
            override fun clear() = apply { map.clear() }
            override fun commit(): Boolean = true
            override fun apply() {}
        }
    }
}
