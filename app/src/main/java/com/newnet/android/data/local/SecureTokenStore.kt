package com.newnet.android.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.credentialsDataStore: DataStore<Preferences> by preferencesDataStore(name = "newnet_secure_creds")

data class ProviderCredentialsStatus(
    val lastFmConnected: Boolean = false,
    val lastFmHasError: Boolean = false,
    val listenBrainzConnected: Boolean = false,
    val listenBrainzHasError: Boolean = false,
)

data class LastFmCredentials(
    val apiKey: String,
    val apiSecret: String,
    val sessionKey: String,
    val username: String,
)

data class ListenBrainzCredentials(
    val token: String,
    val username: String,
)

/**
 * Encrypts API keys, shared secrets, session keys, and user tokens at rest using
 * Android Keystore AES-256-GCM before persisting them in DataStore.
 * Raw credentials are never logged or exposed to the Settings UI once saved.
 */
class SecureTokenStore(private val context: Context) {

    private object Keys {
        val LASTFM_API_KEY = stringPreferencesKey("lfm_ak")
        val LASTFM_API_SECRET = stringPreferencesKey("lfm_as")
        val LASTFM_SESSION_KEY = stringPreferencesKey("lfm_sk")
        val LASTFM_USERNAME = stringPreferencesKey("lfm_un")
        val LASTFM_ERROR = stringPreferencesKey("lfm_err")

        val LB_TOKEN = stringPreferencesKey("lb_tk")
        val LB_USERNAME = stringPreferencesKey("lb_un")
        val LB_ERROR = stringPreferencesKey("lb_err")
    }

    val statusFlow: Flow<ProviderCredentialsStatus> = context.credentialsDataStore.data.map { prefs ->
        ProviderCredentialsStatus(
            lastFmConnected = !prefs[Keys.LASTFM_SESSION_KEY].isNullOrBlank() &&
                !prefs[Keys.LASTFM_API_KEY].isNullOrBlank() &&
                !prefs[Keys.LASTFM_API_SECRET].isNullOrBlank(),
            lastFmHasError = !prefs[Keys.LASTFM_ERROR].isNullOrBlank(),
            listenBrainzConnected = !prefs[Keys.LB_TOKEN].isNullOrBlank(),
            listenBrainzHasError = !prefs[Keys.LB_ERROR].isNullOrBlank(),
        )
    }

    suspend fun saveLastFm(apiKey: String, apiSecret: String, sessionKey: String, username: String) {
        context.credentialsDataStore.edit { prefs ->
            prefs[Keys.LASTFM_API_KEY] = encrypt(apiKey.trim())
            prefs[Keys.LASTFM_API_SECRET] = encrypt(apiSecret.trim())
            prefs[Keys.LASTFM_SESSION_KEY] = encrypt(sessionKey.trim())
            prefs[Keys.LASTFM_USERNAME] = encrypt(username.trim())
            prefs.remove(Keys.LASTFM_ERROR)
        }
    }

    suspend fun getLastFm(): LastFmCredentials? {
        val prefs = context.credentialsDataStore.data.first()
        val ak = prefs[Keys.LASTFM_API_KEY]?.let(::decryptOrNull) ?: return null
        val secret = prefs[Keys.LASTFM_API_SECRET]?.let(::decryptOrNull) ?: return null
        val sk = prefs[Keys.LASTFM_SESSION_KEY]?.let(::decryptOrNull) ?: return null
        val un = prefs[Keys.LASTFM_USERNAME]?.let(::decryptOrNull).orEmpty()
        if (ak.isBlank() || secret.isBlank() || sk.isBlank()) return null
        return LastFmCredentials(ak, secret, sk, un)
    }

    suspend fun setLastFmError(error: String?) {
        context.credentialsDataStore.edit { prefs ->
            if (error.isNullOrBlank()) prefs.remove(Keys.LASTFM_ERROR)
            else prefs[Keys.LASTFM_ERROR] = error
        }
    }

    suspend fun getLastFmError(): String? {
        return context.credentialsDataStore.data.first()[Keys.LASTFM_ERROR]
    }

    suspend fun clearLastFm() {
        context.credentialsDataStore.edit { prefs ->
            prefs.remove(Keys.LASTFM_API_KEY)
            prefs.remove(Keys.LASTFM_API_SECRET)
            prefs.remove(Keys.LASTFM_SESSION_KEY)
            prefs.remove(Keys.LASTFM_USERNAME)
            prefs.remove(Keys.LASTFM_ERROR)
        }
    }

    suspend fun saveListenBrainz(token: String, username: String) {
        context.credentialsDataStore.edit { prefs ->
            prefs[Keys.LB_TOKEN] = encrypt(token.trim())
            prefs[Keys.LB_USERNAME] = encrypt(username.trim())
            prefs.remove(Keys.LB_ERROR)
        }
    }

    suspend fun getListenBrainz(): ListenBrainzCredentials? {
        val prefs = context.credentialsDataStore.data.first()
        val token = prefs[Keys.LB_TOKEN]?.let(::decryptOrNull) ?: return null
        val un = prefs[Keys.LB_USERNAME]?.let(::decryptOrNull).orEmpty()
        if (token.isBlank()) return null
        return ListenBrainzCredentials(token, un)
    }

    suspend fun setListenBrainzError(error: String?) {
        context.credentialsDataStore.edit { prefs ->
            if (error.isNullOrBlank()) prefs.remove(Keys.LB_ERROR)
            else prefs[Keys.LB_ERROR] = error
        }
    }

    suspend fun getListenBrainzError(): String? {
        return context.credentialsDataStore.data.first()[Keys.LB_ERROR]
    }

    suspend fun clearListenBrainz() {
        context.credentialsDataStore.edit { prefs ->
            prefs.remove(Keys.LB_TOKEN)
            prefs.remove(Keys.LB_USERNAME)
            prefs.remove(Keys.LB_ERROR)
        }
    }

    private fun getOrCreateKey(): SecretKey {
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

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + encrypted.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptOrNull(encoded: String): String? {
        return runCatching {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            val ivLength = combined[0].toInt() and 0xFF
            val iv = combined.copyOfRange(1, 1 + ivLength)
            val cipherText = combined.copyOfRange(1 + ivLength, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        }.getOrNull()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "newnet_creds_aes_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
