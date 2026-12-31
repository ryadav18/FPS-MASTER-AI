package com.fpsmaster.ai.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore AES-256-GCM vault for storing the user's AI API key.
 * Keys are never written to logs, SharedPreferences plaintext, DataStore, or cloud backups.
 */
class ApiKeyStore(context: Context) {

    private val appContext = context.applicationContext
    private val encryptedFile = File(appContext.filesDir, FILE_NAME)

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    suspend fun saveApiKey(rawKey: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = rawKey.trim()
            if (cleaned.isEmpty()) {
                clearApiKeyInternal()
                return@runCatching
            }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(cleaned.toByteArray(Charsets.UTF_8))
            val payload = Base64.encodeToString(iv, Base64.NO_WRAP) +
                ":" +
                Base64.encodeToString(ciphertext, Base64.NO_WRAP)
            encryptedFile.writeText(payload, Charsets.UTF_8)
        }
    }

    suspend fun getApiKey(): String? = withContext(Dispatchers.IO) {
        if (!encryptedFile.exists()) return@withContext null
        runCatching {
            val payload = encryptedFile.readText(Charsets.UTF_8)
            val parts = payload.split(":")
            if (parts.size != 2) return@runCatching null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(128, iv)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), spec)
            String(cipher.doFinal(ciphertext), Charsets.UTF_8).takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    suspend fun hasApiKey(): Boolean = getApiKey() != null

    suspend fun getMaskedPreview(): String? {
        val key = getApiKey() ?: return null
        return if (key.length <= 8) {
            "••••" + key.takeLast(2)
        } else {
            key.take(4) + "••••••••" + key.takeLast(4)
        }
    }

    suspend fun clearApiKey() = withContext(Dispatchers.IO) {
        clearApiKeyInternal()
    }

    private fun clearApiKeyInternal() {
        if (encryptedFile.exists()) {
            encryptedFile.writeText("", Charsets.UTF_8)
            encryptedFile.delete()
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "fpsmaster_ai_api_key_aes256"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val FILE_NAME = "secure_ai_config.enc"

        /** Scrubs known secret patterns before any string is written to logs or UI history. */
        fun redactKey(text: String, secret: String?): String {
            var out = text
            if (!secret.isNullOrBlank() && secret.length >= 6) {
                out = out.replace(secret, "[REDACTED]")
            }
            return out
                .replace(Regex("AIza[0-9A-Za-z_\\-]{20,}"), "[REDACTED_KEY]")
                .replace(Regex("sk-[0-9A-Za-z_\\-]{16,}"), "[REDACTED_KEY]")
        }
    }
}
