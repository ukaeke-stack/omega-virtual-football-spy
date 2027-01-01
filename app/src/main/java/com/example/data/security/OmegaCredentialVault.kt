package com.example.data.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.data.model.AuthScheme
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.SecureRandom
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

interface CredentialVault {
    fun storeSecret(alias: String, secret: String)
    fun hasSecret(alias: String): Boolean
    fun buildAuthHeader(alias: String, scheme: AuthScheme, headerName: String): Pair<String, String>?
    fun clearSecret(alias: String)
    fun clearAllSecrets() {}
    fun isHardwareKeystoreBacked(): Boolean
}

/**
 * Local credential vault encrypted with AndroidKeyStore AES-256-GCM.
 * Credentials are stored strictly locally on device and are NEVER written to Room SQLite,
 * Cloud Firestore, or application logs.
 */
class OmegaCredentialVault private constructor(
    context: Context,
    private val allowInMemoryKeyForTests: Boolean
) : CredentialVault {

    constructor(context: Context) : this(context, false)

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun isHardwareKeystoreBacked(): Boolean {
        val key = loadOrCreateKeystoreKey() ?: return false
        return try {
            KeyFactory.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
                .getKeySpec(key, KeyInfo::class.java)
                .isInsideSecureHardware
        } catch (_: Exception) {
            false
        }
    }

    override fun storeSecret(alias: String, secret: String) {
        val cleanAlias = sanitizeAlias(alias)
        val trimmed = secret.trim()
        if (trimmed.isEmpty()) {
            clearSecret(cleanAlias)
            return
        }
        val key = loadOrCreateKey()
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(trimmed.toByteArray(StandardCharsets.UTF_8))
        val encoded = Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        check(prefs.edit().putString(cleanAlias, encoded).commit()) {
            "Credential Vault persistence failed; the secret was not saved."
        }
    }

    override fun hasSecret(alias: String): Boolean {
        val cleanAlias = sanitizeAlias(alias)
        return readSecret(cleanAlias) != null
    }

    override fun buildAuthHeader(
        alias: String,
        scheme: AuthScheme,
        headerName: String
    ): Pair<String, String>? {
        if (scheme == AuthScheme.NONE) return null
        val secret = readSecret(alias) ?: return null
        val resolvedHeader = headerName.trim().ifBlank { scheme.defaultHeader.ifBlank { "Authorization" } }
        val value = when (scheme) {
            AuthScheme.NONE -> return null
            AuthScheme.BEARER_TOKEN -> if (secret.startsWith("Bearer ", ignoreCase = true)) secret else "Bearer $secret"
            AuthScheme.API_KEY_HEADER -> secret
            AuthScheme.BASIC_CREDENTIALS -> if (secret.startsWith("Basic ", ignoreCase = true)) secret else "Basic $secret"
        }
        return resolvedHeader to value
    }

    override fun clearSecret(alias: String) {
        val cleanAlias = sanitizeAlias(alias)
        check(prefs.edit().remove(cleanAlias).commit()) {
            "Credential Vault could not persist the secret removal."
        }
    }

    override fun clearAllSecrets() {
        check(prefs.edit().clear().commit()) {
            "Credential Vault could not persist clearing stored secrets."
        }
    }

    internal fun readSecret(alias: String): String? {
        val cleanAlias = sanitizeAlias(alias)
        val stored = prefs.getString(cleanAlias, null) ?: return null
        val parts = stored.split(":", limit = 2)
        if (parts.size != 2) return null
        return try {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
            val key = loadOrCreateKey()
            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun loadOrCreateKey(): SecretKey {
        return loadOrCreateKeystoreKey()
            ?: if (allowInMemoryKeyForTests) {
                getOrCreateTestFallbackKey()
            } else {
                throw IllegalStateException(
                    "Android Keystore is unavailable. Credentials were not stored; no ephemeral fallback key is permitted."
                )
            }
    }

    private fun loadOrCreateKeystoreKey(): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return existing

            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGen.init(spec)
            keyGen.generateKey()
        } catch (_: Exception) {
            null
        }
    }


    private fun sanitizeAlias(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "default_alias" }

    companion object {
        @Volatile
        private var testFallbackKey: SecretKey? = null

        /**
         * Test-only constructor for Robolectric environments that do not provide Android Keystore.
         * Production code can only call the public one-argument constructor and always fails closed.
         */
        internal fun forTests(context: Context): OmegaCredentialVault =
            OmegaCredentialVault(context, true)

        private fun getOrCreateTestFallbackKey(): SecretKey {
            testFallbackKey?.let { return it }
            synchronized(OmegaCredentialVault::class.java) {
                testFallbackKey?.let { return it }
                val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
                return SecretKeySpec(bytes, "AES").also { testFallbackKey = it }
            }
        }

        private const val PREFS_NAME = "omega_credential_vault_prefs"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "omega_vfs_aes_gcm_key_v1"
        private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"

        fun redactForLogs(message: String?): String {
            if (message.isNullOrBlank()) return ""
            return message
                .replace(Regex("(?i)(Bearer|Basic)\\s+[A-Za-z0-9\\-._~+/]+=*"), "$1 [REDACTED]")
                .replace(Regex("\\b(AIza[0-9A-Za-z_-]{20,}|sk-[A-Za-z0-9]{16,}|ghp_[A-Za-z0-9]{20,})\\b"), "[REDACTED_KEY]")
                .replace(Regex("\\beyJ[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}\\b"), "[REDACTED_JWT]")
                .replace(
                    Regex("(?i)(\"?(?:x-api-key|authorization|cookie|set-cookie|api[_-]?key|access[_-]?token|refresh[_-]?token|id[_-]?token|token|secret|password|passwd|private[_-]?key)\"?\\s*[:=]\\s*\"?)([^\"&\\s,;}\\]<>]+)"),
                    "$1[REDACTED]"
                )
        }
    }
}
