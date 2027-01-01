package dev.herdr.android.security

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class HerdrSecretStoreTest {

    @Test
    fun encryptsAndDecryptsSecretsWithoutStoringPlaintext() {
        val encryptedPrefs = InMemorySharedPreferences()
        val store = HerdrSecretStore(encryptedPrefs, JvmAesGcmCipher())

        val sshPem = "-----BEGIN OPENSSH PRIVATE KEY-----\ntest-secret-body\n-----END OPENSSH PRIVATE KEY-----"
        val ztSecret = "0123456789:0:deadbeef:cafebabe"

        store.setSshPrivateKey(sshPem)
        store.setZeroTierIdentitySecret(ztSecret)

        val storedSshRaw = encryptedPrefs.getString(HerdrSecretStore.KEY_SSH_PRIVATE_KEY, null).orEmpty()
        val storedZtRaw = encryptedPrefs.getString(HerdrSecretStore.KEY_ZT_IDENTITY_SECRET, null).orEmpty()
        assertTrue(storedSshRaw.startsWith("v1:"))
        assertTrue(storedZtRaw.startsWith("v1:"))
        assertNotEquals(sshPem, storedSshRaw)
        assertFalse(storedSshRaw.contains("PRIVATE KEY"))
        assertNotEquals(ztSecret, storedZtRaw)
        assertFalse(storedZtRaw.contains("deadbeef"))

        assertEquals(sshPem, store.getSshPrivateKey())
        assertEquals(ztSecret, store.getZeroTierIdentitySecret())
        assertFalse(store.consumeCorruptionNotice())
    }

    @Test
    fun migratesLegacyPlaintextSecretsAndDeletesThemFromConnectionPrefs() {
        val legacyPrefs = InMemorySharedPreferences()
        legacyPrefs.edit()
            .putString("host", "10.0.0.5")
            .putString(HerdrSecretStore.LEGACY_KEY_SSH_PRIVATE_KEY, "-----BEGIN OPENSSH PRIVATE KEY-----\nlegacy\n-----END OPENSSH PRIVATE KEY-----")
            .putString(HerdrSecretStore.LEGACY_KEY_ZT_IDENTITY_SECRET, "abcdef0123:0:pub:priv")
            .apply()

        val encryptedPrefs = InMemorySharedPreferences()
        val store = HerdrSecretStore(encryptedPrefs, JvmAesGcmCipher())

        assertTrue(store.migrateFromLegacyPrefs(legacyPrefs))

        assertFalse(legacyPrefs.contains(HerdrSecretStore.LEGACY_KEY_SSH_PRIVATE_KEY))
        assertFalse(legacyPrefs.contains(HerdrSecretStore.LEGACY_KEY_ZT_IDENTITY_SECRET))
        assertEquals("10.0.0.5", legacyPrefs.getString("host", null))

        assertEquals(
            "-----BEGIN OPENSSH PRIVATE KEY-----\nlegacy\n-----END OPENSSH PRIVATE KEY-----",
            store.getSshPrivateKey()
        )
        assertEquals("abcdef0123:0:pub:priv", store.getZeroTierIdentitySecret())
    }

    @Test
    fun clearsCorruptedCiphertextGracefullyInsteadOfCrashing() {
        val encryptedPrefs = InMemorySharedPreferences()
        val store = HerdrSecretStore(encryptedPrefs, JvmAesGcmCipher())
        store.setSshPrivateKey("-----BEGIN OPENSSH PRIVATE KEY-----\nsecret\n-----END OPENSSH PRIVATE KEY-----")

        // Simulate keystore key rotation / invalidation by using a different key
        val storeWithNewKey = HerdrSecretStore(encryptedPrefs, JvmAesGcmCipher())
        assertEquals("", storeWithNewKey.getSshPrivateKey())
        assertTrue(storeWithNewKey.consumeCorruptionNotice())
        assertFalse(encryptedPrefs.contains(HerdrSecretStore.KEY_SSH_PRIVATE_KEY))
        assertFalse(storeWithNewKey.consumeCorruptionNotice())
    }

    @Test
    fun handlesMalformedCiphertextWithoutCrashing() {
        val encryptedPrefs = InMemorySharedPreferences()
        encryptedPrefs.edit()
            .putString(HerdrSecretStore.KEY_ZT_IDENTITY_SECRET, "corrupted-not-v1-payload")
            .apply()

        val store = HerdrSecretStore(encryptedPrefs, object : SecretCipher {
            override fun encrypt(plaintext: String): String = plaintext
            override fun decrypt(ciphertext: String): String {
                throw AEADBadTagException("Tag mismatch")
            }
        })

        assertEquals("", store.getZeroTierIdentitySecret())
        assertTrue(store.consumeCorruptionNotice())
        assertFalse(encryptedPrefs.contains(HerdrSecretStore.KEY_ZT_IDENTITY_SECRET))
    }

    internal class JvmAesGcmCipher : SecretCipher {
        private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        private val random = SecureRandom()

        override fun encrypt(plaintext: String): String {
            val iv = ByteArray(12).also { random.nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
            val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            return "v1:${Base64.getEncoder().encodeToString(iv)}:${Base64.getEncoder().encodeToString(encrypted)}"
        }

        override fun decrypt(ciphertext: String): String {
            val parts = ciphertext.split(':')
            require(parts.size == 3 && parts[0] == "v1")
            val iv = Base64.getDecoder().decode(parts[1])
            val encrypted = Base64.getDecoder().decode(parts[2])
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            return String(cipher.doFinal(encrypted), Charsets.UTF_8)
        }
    }

    internal class InMemorySharedPreferences : SharedPreferences {
        private val data = linkedMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = data.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? =
            if (data.containsKey(key)) data[key] as? String else defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            if (data.containsKey(key)) (data[key] as? Set<String>)?.toMutableSet() else defValues
        override fun getInt(key: String?, defValue: Int): Int = (data[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (data[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (data[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = (data[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val updates = linkedMapOf<String, Any?>()
            private val removals = linkedSetOf<String>()
            private var clearAll = false

            override fun putString(key: String?, value: String?) = apply { if (key != null) updates[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply { if (key != null) updates[key] = values?.toSet() }
            override fun putInt(key: String?, value: Int) = apply { if (key != null) updates[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) updates[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) updates[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) updates[key] = value }
            override fun remove(key: String?) = apply { if (key != null) removals.add(key) }
            override fun clear() = apply { clearAll = true }
            override fun commit(): Boolean {
                apply()
                return true
            }
            override fun apply() {
                if (clearAll) data.clear()
                removals.forEach { data.remove(it) }
                updates.forEach { (k, v) ->
                    if (v == null) data.remove(k) else data[k] = v
                }
            }
        }
    }
}
