package io.github.aethermusic.app.data.prefs

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import io.github.aethermusic.innertube.client.AuthHelper
import io.github.aethermusic.innertube.model.InnerTubeAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts and stores the user's on-device account session using Android Keystore AES/GCM.
 * Credentials never leave the device except directly to the upstream API.
 */
class AccountSessionManager(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val _session = MutableStateFlow(loadSession())
    val session: StateFlow<InnerTubeAuth?> = _session.asStateFlow()

    val isSignedIn: Boolean
        get() = _session.value?.cookie?.let(AuthHelper::hasRequiredAuthCookies) == true

    fun saveSession(auth: InnerTubeAuth) {
        if (!AuthHelper.hasRequiredAuthCookies(auth.cookie)) return
        runCatching {
            val payload = json.encodeToString(InnerTubeAuth.serializer(), auth)
            val encrypted = encrypt(payload)
            prefs.edit().putString(KEY_SESSION, encrypted).apply()
            _session.value = auth
        }
    }

    fun clearSession() {
        prefs.edit().remove(KEY_SESSION).apply()
        _session.value = null
    }

    private fun loadSession(): InnerTubeAuth? {
        val raw = prefs.getString(KEY_SESSION, null) ?: return null
        return runCatching {
            val decrypted = decrypt(raw)
            json.decodeFromString(InnerTubeAuth.serializer(), decrypted)
                .takeIf { AuthHelper.hasRequiredAuthCookies(it.cookie) }
        }.getOrNull()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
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
        val ct = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(ct, Base64.NO_WRAP)
        return "$ivB64:$ctB64"
    }

    private fun decrypt(encoded: String): String {
        val parts = encoded.split(':', limit = 2)
        require(parts.size == 2) { "Invalid encrypted payload" }
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val ct = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ct), Charsets.UTF_8)
    }

    companion object {
        private const val PREFS_NAME = "aether_secure_session"
        private const val KEY_SESSION = "session_blob"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "aether_session_aes_gcm"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
