package dev.herdr.android.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import java.util.Base64
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface SecretCipher {
    fun encrypt(plaintext: String): String
    fun decrypt(ciphertext: String): String
}

interface SecretStore {
    fun getSshPrivateKey(): String
    fun setSshPrivateKey(value: String)
    fun getZeroTierIdentitySecret(): String
    fun setZeroTierIdentitySecret(value: String)
    fun migrateFromLegacyPrefs(legacyPrefs: SharedPreferences): Boolean
    fun consumeCorruptionNotice(): Boolean
}

class AndroidKeystoreAesGcmCipher(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : SecretCipher {

    override fun encrypt(plaintext: String): String {
        return try {
            encryptWithKey(getOrCreateSecretKey(), plaintext)
        } catch (error: Throwable) {
            if (isKeyInvalidationError(error)) {
                deleteKeySilently()
                encryptWithKey(createSecretKey(), plaintext)
            } else {
                throw error
            }
        }
    }

    override fun decrypt(ciphertext: String): String {
        val parts = ciphertext.split(':')
        if (parts.size != 3 || parts[0] != FORMAT_VERSION) {
            throw IllegalArgumentException("无效的加密凭据格式")
        }
        val iv = Base64.getDecoder().decode(parts[1])
        val encrypted = Base64.getDecoder().decode(parts[2])
        if (iv.size != GCM_IV_LENGTH_BYTES || encrypted.isEmpty()) {
            throw IllegalArgumentException("无效的加密凭据载荷")
        }
        val key = getExistingSecretKey() ?: throw UnrecoverableKeyException("Keystore 密钥不存在")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        val plaintextBytes = cipher.doFinal(encrypted)
        return String(plaintextBytes, Charsets.UTF_8)
    }

    private fun encryptWithKey(key: SecretKey, plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.getEncoder().encodeToString(iv)
        val ctB64 = Base64.getEncoder().encodeToString(encrypted)
        return "$FORMAT_VERSION:$ivB64:$ctB64"
    }

    private fun getOrCreateSecretKey(): SecretKey {
        return getExistingSecretKey() ?: createSecretKey()
    }

    private fun getExistingSecretKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val entry = keyStore.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry ?: return null
        return entry.secretKey
    }

    private fun createSecretKey(): SecretKey {
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(AES_KEY_SIZE_BITS)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun deleteKeySilently() {
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(keyAlias)) {
                keyStore.deleteEntry(keyAlias)
            }
        }
    }

    private fun isKeyInvalidationError(error: Throwable): Boolean {
        return error is KeyPermanentlyInvalidatedException ||
            error is UnrecoverableKeyException ||
            error is InvalidKeyException
    }

    companion object {
        const val DEFAULT_KEY_ALIAS = "dev.herdr.android.secrets.v1"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val FORMAT_VERSION = "v1"
        private const val AES_KEY_SIZE_BITS = 256
        private const val GCM_IV_LENGTH_BYTES = 12
        private const val GCM_TAG_LENGTH_BITS = 128
    }
}

class HerdrSecretStore(
    private val encryptedPrefs: SharedPreferences,
    private val cipher: SecretCipher
) : SecretStore {

    private val corruptionDetected = AtomicBoolean(false)

    override fun getSshPrivateKey(): String = readSecret(KEY_SSH_PRIVATE_KEY)

    override fun setSshPrivateKey(value: String) {
        writeSecret(KEY_SSH_PRIVATE_KEY, value)
    }

    override fun getZeroTierIdentitySecret(): String = readSecret(KEY_ZT_IDENTITY_SECRET)

    override fun setZeroTierIdentitySecret(value: String) {
        writeSecret(KEY_ZT_IDENTITY_SECRET, value)
    }

    override fun migrateFromLegacyPrefs(legacyPrefs: SharedPreferences): Boolean {
        val hasLegacySsh = legacyPrefs.contains(LEGACY_KEY_SSH_PRIVATE_KEY)
        val hasLegacyZt = legacyPrefs.contains(LEGACY_KEY_ZT_IDENTITY_SECRET)
        if (!hasLegacySsh && !hasLegacyZt) return false

        val editor = legacyPrefs.edit()
        var changed = false

        if (hasLegacySsh) {
            val legacySsh = legacyPrefs.getString(LEGACY_KEY_SSH_PRIVATE_KEY, "").orEmpty()
            val alreadyStored = getSshPrivateKey()
            val migratedOk = if (legacySsh.isNotBlank() && alreadyStored.isBlank()) {
                writeSecret(KEY_SSH_PRIVATE_KEY, legacySsh)
            } else {
                true
            }
            if (migratedOk) {
                editor.remove(LEGACY_KEY_SSH_PRIVATE_KEY)
                changed = true
            }
        }

        if (hasLegacyZt) {
            val legacyZt = legacyPrefs.getString(LEGACY_KEY_ZT_IDENTITY_SECRET, "").orEmpty()
            val alreadyStored = getZeroTierIdentitySecret()
            val migratedOk = if (legacyZt.isNotBlank() && alreadyStored.isBlank()) {
                writeSecret(KEY_ZT_IDENTITY_SECRET, legacyZt)
            } else {
                true
            }
            if (migratedOk) {
                editor.remove(LEGACY_KEY_ZT_IDENTITY_SECRET)
                changed = true
            }
        }

        if (changed) {
            editor.apply()
        }
        return changed
    }

    override fun consumeCorruptionNotice(): Boolean = corruptionDetected.getAndSet(false)

    private fun readSecret(key: String): String {
        val raw = encryptedPrefs.getString(key, null) ?: return ""
        if (raw.isBlank()) return ""
        return try {
            cipher.decrypt(raw)
        } catch (_: GeneralSecurityException) {
            clearCorruptedEntry(key)
            ""
        } catch (_: IllegalArgumentException) {
            clearCorruptedEntry(key)
            ""
        } catch (_: RuntimeException) {
            clearCorruptedEntry(key)
            ""
        }
    }

    private fun writeSecret(key: String, value: String): Boolean {
        if (value.isBlank()) {
            encryptedPrefs.edit().remove(key).apply()
            return true
        }
        return try {
            val encrypted = cipher.encrypt(value)
            encryptedPrefs.edit().putString(key, encrypted).apply()
            true
        } catch (_: GeneralSecurityException) {
            corruptionDetected.set(true)
            false
        } catch (_: RuntimeException) {
            corruptionDetected.set(true)
            false
        }
    }

    private fun clearCorruptedEntry(key: String) {
        encryptedPrefs.edit().remove(key).apply()
        corruptionDetected.set(true)
    }

    companion object {
        const val ENCRYPTED_PREFS_NAME = "herdr_encrypted_secrets"
        const val KEY_SSH_PRIVATE_KEY = "enc_private_key_pem"
        const val KEY_ZT_IDENTITY_SECRET = "enc_zt_identity_secret"
        const val LEGACY_KEY_SSH_PRIVATE_KEY = "private_key_pem"
        const val LEGACY_KEY_ZT_IDENTITY_SECRET = "zt_identity_secret"

        fun create(context: Context): HerdrSecretStore {
            val appCtx = context.applicationContext ?: context
            val prefs = appCtx.getSharedPreferences(ENCRYPTED_PREFS_NAME, Context.MODE_PRIVATE)
            return HerdrSecretStore(prefs, AndroidKeystoreAesGcmCipher())
        }
    }
}
