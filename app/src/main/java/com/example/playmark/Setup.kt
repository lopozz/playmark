package com.example.playmark

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class Setup(context: Context) {
    val prefs = context.getSharedPreferences("setup", Context.MODE_PRIVATE)
    private val alias = "playmark.gemini"

    private fun secret(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()
        return KeyGenerator.getInstance("AES", "AndroidKeyStore").apply { init(spec) }.generateKey()
    }

    suspend fun readKey(): String? = withContext(Dispatchers.IO) {
        val saved = prefs.getString("key", null) ?: return@withContext null
        runCatching {
            val bytes = Base64.decode(saved, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, bytes, 0, 12))
            cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString()
        }.getOrNull()
    }

    // Listing models checks credentials without submitting a transcript or generating text.
    suspend fun connect(key: String): String? = withContext(Dispatchers.IO) {
        val connection = URL("https://generativelanguage.googleapis.com/v1beta/models?pageSize=1")
            .openConnection() as HttpURLConnection
        val code = try {
            connection.connectTimeout = 15000
            connection.readTimeout = 15000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("x-goog-api-key", key)
            connection.responseCode
        } catch (_: Exception) {
            return@withContext "Could not reach Gemini. Check your connection and try again."
        } finally {
            connection.disconnect()
        }
        when (code) {
            200 -> Unit
            400, 401, 403 -> return@withContext "Check your key and its Gemini API access in Google AI Studio."
            else -> return@withContext "Gemini is unavailable (HTTP $code). Try again later."
        }
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secret())
            val data = cipher.iv + cipher.doFinal(key.encodeToByteArray())
            check(prefs.edit().putString("key", Base64.encodeToString(data, Base64.NO_WRAP)).commit())
            null
        } catch (_: Exception) {
            "Could not securely save the key on this device."
        }
    }
}
