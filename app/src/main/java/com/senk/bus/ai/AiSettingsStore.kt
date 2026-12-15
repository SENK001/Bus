package com.senk.bus.ai

import android.content.Context
import java.io.IOException

/**
 * Persists endpoint/model in private SharedPreferences and the API key encrypted with
 * [ApiKeyCipher]. Only the Room database is included in Android auto-backup, so this file and the
 * device-bound Keystore alias remain local to the device.
 */
class AiSettingsStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): AiSettings {
        val baseUrl = prefs.getString(KEY_BASE_URL, null) ?: AiSettings.DEFAULT_BASE_URL
        val model = prefs.getString(KEY_MODEL, null) ?: AiSettings.DEFAULT_MODEL
        val encryptedKey = prefs.getString(KEY_API_KEY, null)
        return AiSettings(
            baseUrl = baseUrl,
            model = model,
            apiKey = ApiKeyCipher.decryptOrNull(encryptedKey).orEmpty(),
        )
    }

    fun save(settings: AiSettings) {
        val normalized = settings.normalized()
        require(normalized.validationErrors().isEmpty()) { "Invalid AI settings" }
        val encryptedKey = ApiKeyCipher.encrypt(normalized.apiKey)
        val saved = prefs.edit()
            .putString(KEY_BASE_URL, normalized.baseUrl)
            .putString(KEY_MODEL, normalized.model)
            .putString(KEY_API_KEY, encryptedKey)
            .commit()
        if (!saved) {
            throw IOException("Failed to persist AI settings")
        }
    }

    companion object {
        private const val PREFS_NAME = "ai_settings"
        private const val KEY_BASE_URL = "api_base_url"
        private const val KEY_MODEL = "model"
        private const val KEY_API_KEY = "api_key_encrypted"
    }
}
