package com.senk.bus.ai

import java.net.URI

/**
 * OpenAI-compatible multimodal endpoint settings.
 *
 * The API key is held in memory only while the app is running and is encrypted at rest by
 * [AiSettingsStore]. The base URL is intentionally restricted to HTTPS so the key and screenshot
 * are never sent over cleartext HTTP.
 */
data class AiSettings(
    val baseUrl: String = DEFAULT_BASE_URL,
    val model: String = DEFAULT_MODEL,
    val apiKey: String = "",
) {

    fun normalized(): AiSettings = copy(
        baseUrl = normalizeBaseUrl(baseUrl),
        model = model.trim(),
        apiKey = apiKey.trim(),
    )

    /** Returns field-level validation errors; an empty list means the settings are usable. */
    fun validationErrors(): List<AiSettingsError> {
        val normalized = normalized()
        val errors = ArrayList<AiSettingsError>()
        when {
            normalized.baseUrl.isEmpty() -> errors.add(AiSettingsError.BASE_URL_REQUIRED)
            !normalized.baseUrl.startsWith("https://", ignoreCase = true) ->
                errors.add(AiSettingsError.BASE_URL_INSECURE)

            !isValidHttpsBaseUrl(normalized.baseUrl) ->
                errors.add(AiSettingsError.BASE_URL_INVALID)
        }
        if (normalized.model.isEmpty()) {
            errors.add(AiSettingsError.MODEL_REQUIRED)
        }
        if (normalized.apiKey.isEmpty()) {
            errors.add(AiSettingsError.API_KEY_REQUIRED)
        }
        return errors
    }

    fun isComplete(): Boolean = validationErrors().isEmpty()

    /** Resolves either a base URL (…/v1) or a full chat-completions URL. */
    fun endpoint(): String = resolveEndpoint(normalized().baseUrl)

    companion object {
        const val DEFAULT_BASE_URL = "https://api.deepseek.com"
        const val DEFAULT_MODEL = "deepseek-flash"

        @JvmStatic
        fun resolveEndpoint(baseUrl: String): String {
            val trimmed = baseUrl.trim().trimEnd('/')
            if (trimmed.isEmpty()) {
                return ""
            }
            return if (trimmed.endsWith(CHAT_COMPLETIONS_SUFFIX)) {
                trimmed
            } else {
                trimmed + CHAT_COMPLETIONS_SUFFIX
            }
        }

        private const val CHAT_COMPLETIONS_SUFFIX = "/chat/completions"
        private const val HTTPS_PREFIX = "https://"

        private fun normalizeBaseUrl(raw: String): String {
            var trimmed = raw.trim()
            // Keep the scheme intact (turning "https://" into "https:" would hide the real error).
            while (trimmed.endsWith('/') && trimmed.length > HTTPS_PREFIX.length) {
                trimmed = trimmed.dropLast(1)
            }
            return trimmed
        }

        private fun isValidHttpsBaseUrl(value: String): Boolean {
            val uri = try {
                URI(value)
            } catch (e: Exception) {
                return false
            }
            return uri.scheme.equals("https", ignoreCase = true) &&
                !uri.host.isNullOrBlank() &&
                uri.userInfo == null &&
                uri.rawQuery == null &&
                uri.rawFragment == null
        }
    }
}

enum class AiSettingsError {
    BASE_URL_REQUIRED,
    BASE_URL_INSECURE,
    BASE_URL_INVALID,
    MODEL_REQUIRED,
    API_KEY_REQUIRED,
}
