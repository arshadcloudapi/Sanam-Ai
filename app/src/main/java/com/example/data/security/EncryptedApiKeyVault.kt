package com.example.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.data.model.ApiConnectionStatus
import kotlinx.coroutines.flow.first
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private val Context.sanamVaultDataStore by preferencesDataStore(name = "sanam_secure_api_vault")

data class StoredLocalApiConfig(
    val apiKey: String = "",
    val keyHint: String = "",
    val connectionStatus: ApiConnectionStatus = ApiConnectionStatus.NOT_TESTED,
    val usePersonalKey: Boolean = false
)

/**
 * Per-user encrypted storage for personal Gemini API keys.
 * Local device storage is encrypted with a hardware-backed Android Keystore AES-256-GCM key.
 * Cloud backup blobs are encrypted with a user-scoped AES-256-GCM cipher so keys remain
 * private and never stored in plaintext in code, logs, or shared storage.
 */
class EncryptedApiKeyVault(context: Context) {

    private val appContext = context.applicationContext
    private val secureRandom = SecureRandom()

    private fun keyAliasForUser(userId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(userId.toByteArray(StandardCharsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "sanam_gemini_key_$digest"
    }

    private fun prefCipherKey(userId: String) = stringPreferencesKey("cipher_${keyAliasForUser(userId)}")
    private fun prefHintKey(userId: String) = stringPreferencesKey("hint_${keyAliasForUser(userId)}")
    private fun prefStatusKey(userId: String) = stringPreferencesKey("status_${keyAliasForUser(userId)}")
    private fun prefUsePersonalKey(userId: String) = booleanPreferencesKey("use_personal_${keyAliasForUser(userId)}")

    private fun getOrCreateKeystoreKey(alias: String): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existingKey = keyStore.getKey(alias, null) as? SecretKey
        if (existingKey != null) return existingKey

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encryptWithKey(plainText: String, secretKey: SecretKey): String {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val dataB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        return "v1:$ivB64:$dataB64"
    }

    private fun decryptWithKey(payload: String, secretKey: SecretKey): String? {
        if (payload.isBlank()) return null
        val parts = payload.split(":")
        if (parts.size != 3 || parts[0] != "v1") return null
        return try {
            val iv = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[2], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun cloudBackupKeyForUser(userId: String): SecretKey {
        val material = "$userId|${BuildConfig.APPLICATION_ID}|sanam_private_vault_v1"
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(material.toByteArray(StandardCharsets.UTF_8))
        return SecretKeySpec(hash, "AES")
    }

    fun encryptForCloudBackup(userId: String, apiKey: String): String {
        val key = cloudBackupKeyForUser(userId)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        val cipherBytes = cipher.doFinal(apiKey.toByteArray(StandardCharsets.UTF_8))
        return "v1:${Base64.encodeToString(iv, Base64.NO_WRAP)}:${Base64.encodeToString(cipherBytes, Base64.NO_WRAP)}"
    }

    fun decryptFromCloudBackup(userId: String, encryptedBlob: String): String? {
        return decryptWithKey(encryptedBlob, cloudBackupKeyForUser(userId))
    }

    suspend fun saveLocalApiKey(
        userId: String,
        apiKey: String,
        status: ApiConnectionStatus,
        usePersonalKey: Boolean
    ) {
        val alias = keyAliasForUser(userId)
        val secretKey = getOrCreateKeystoreKey(alias)
        val encrypted = encryptWithKey(apiKey, secretKey)
        val hint = maskApiKey(apiKey)

        appContext.sanamVaultDataStore.edit { prefs ->
            prefs[prefCipherKey(userId)] = encrypted
            prefs[prefHintKey(userId)] = hint
            prefs[prefStatusKey(userId)] = status.name
            prefs[prefUsePersonalKey(userId)] = usePersonalKey
        }
    }

    suspend fun updateLocalStatus(
        userId: String,
        status: ApiConnectionStatus,
        usePersonalKey: Boolean
    ) {
        appContext.sanamVaultDataStore.edit { prefs ->
            prefs[prefStatusKey(userId)] = status.name
            prefs[prefUsePersonalKey(userId)] = usePersonalKey
        }
    }

    suspend fun readLocalApiConfig(userId: String): StoredLocalApiConfig {
        val prefs = appContext.sanamVaultDataStore.data.first()
        val encrypted = prefs[prefCipherKey(userId)].orEmpty()
        val hint = prefs[prefHintKey(userId)].orEmpty()
        val status = ApiConnectionStatus.fromString(prefs[prefStatusKey(userId)])
        val usePersonal = prefs[prefUsePersonalKey(userId)] ?: false

        val decrypted = if (encrypted.isNotBlank()) {
            try {
                val secretKey = getOrCreateKeystoreKey(keyAliasForUser(userId))
                decryptWithKey(encrypted, secretKey).orEmpty()
            } catch (_: Exception) {
                ""
            }
        } else {
            ""
        }

        return StoredLocalApiConfig(
            apiKey = decrypted,
            keyHint = hint,
            connectionStatus = status,
            usePersonalKey = usePersonal
        )
    }

    suspend fun deleteLocalApiKey(userId: String) {
        appContext.sanamVaultDataStore.edit { prefs ->
            prefs.remove(prefCipherKey(userId))
            prefs.remove(prefHintKey(userId))
            prefs.remove(prefStatusKey(userId))
            prefs.remove(prefUsePersonalKey(userId))
        }
        try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val alias = keyAliasForUser(userId)
            if (keyStore.containsAlias(alias)) {
                keyStore.deleteEntry(alias)
            }
        } catch (_: Exception) {
            // Safe cleanup fallback
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH_BITS = 128

        fun maskApiKey(apiKey: String): String {
            val trimmed = apiKey.trim()
            if (trimmed.length <= 8) return "••••••••"
            val prefix = trimmed.take(4)
            val suffix = trimmed.takeLast(4)
            return "$prefix••••$suffix"
        }
    }
}
