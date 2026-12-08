package com.zeus.core.network.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.KeyStore
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class EncryptedEntry(
    val ivBase64: String,
    val cipherBase64: String,
)

/**
 * Android Keystore AES-256-GCM vault storing encrypted provider API keys
 * in an app-private file (no SharedPreferences). Secrets are never logged.
 */
@Singleton
class KeystoreSecretVault @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val vaultFile = File(context.filesDir, "zeus_keystore_vault.json")
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private val memoryCache = ConcurrentHashMap<String, String>()

    @Volatile
    private var activeAccountKey: String = ""

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    suspend fun storeSecret(accountId: String, plainSecret: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            memoryCache[accountId] = plainSecret
            val entries = readEntriesUnsafe().toMutableMap()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val encrypted = cipher.doFinal(plainSecret.toByteArray(Charsets.UTF_8))
            entries[accountId] = EncryptedEntry(
                ivBase64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP),
                cipherBase64 = Base64.encodeToString(encrypted, Base64.NO_WRAP),
            )
            vaultFile.writeText(json.encodeToString(entries))
        }
    }

    suspend fun getSecret(accountId: String): String? = withContext(Dispatchers.IO) {
        memoryCache[accountId]?.let { return@withContext it }
        mutex.withLock {
            val entry = readEntriesUnsafe()[accountId] ?: return@withLock null
            val iv = Base64.decode(entry.ivBase64, Base64.NO_WRAP)
            val ciphertext = Base64.decode(entry.cipherBase64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            val plain = String(cipher.doFinal(ciphertext), Charsets.UTF_8)
            memoryCache[accountId] = plain
            plain
        }
    }

    suspend fun removeSecret(accountId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            memoryCache.remove(accountId)
            val entries = readEntriesUnsafe().toMutableMap()
            if (entries.remove(accountId) != null) {
                vaultFile.writeText(json.encodeToString(entries))
            }
        }
    }

    fun setActiveSessionToken(token: String) {
        activeAccountKey = token
    }

    fun currentSessionToken(): String = activeAccountKey

    private fun readEntriesUnsafe(): Map<String, EncryptedEntry> {
        if (!vaultFile.exists()) return emptyMap()
        val raw = vaultFile.readText()
        if (raw.isBlank()) return emptyMap()
        return runCatching { json.decodeFromString<Map<String, EncryptedEntry>>(raw) }
            .getOrDefault(emptyMap())
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "zeus_debrid_master_aes_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
