package com.senk.bus.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiSettingsTest {

    @Test
    fun defaultSettings_requireOnlyApiKey() {
        val errors = AiSettings().validationErrors()

        assertEquals(listOf(AiSettingsError.API_KEY_REQUIRED), errors)
        assertFalse(AiSettings().isComplete())
    }

    @Test
    fun validSettings_passValidationAndNormalizeWhitespace() {
        val settings = AiSettings(
            baseUrl = "  https://api.openai.com/v1/  ",
            model = "  gpt-4o-mini  ",
            apiKey = "  sk-test  ",
        )

        assertTrue(settings.isComplete())
        assertEquals("https://api.openai.com/v1", settings.normalized().baseUrl)
        assertEquals("gpt-4o-mini", settings.normalized().model)
        assertEquals("sk-test", settings.normalized().apiKey)
    }

    @Test
    fun resolveEndpoint_appendsPathOnlyOnce() {
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            AiSettings.resolveEndpoint("https://api.openai.com/v1"),
        )
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            AiSettings.resolveEndpoint("https://api.openai.com/v1/chat/completions/"),
        )
        assertEquals(
            "https://example.com/v1/chat/completions",
            AiSettings.resolveEndpoint("https://example.com/v1/"),
        )
    }

    @Test
    fun insecureOrMalformedBaseUrl_isRejected() {
        var errors = AiSettings(
            baseUrl = "http://api.openai.com/v1",
            apiKey = "key",
        ).validationErrors()
        assertEquals(listOf(AiSettingsError.BASE_URL_INSECURE), errors)

        errors = AiSettings(
            baseUrl = "https://api.openai.com/v1?api-version=1",
            apiKey = "key",
        ).validationErrors()
        assertEquals(listOf(AiSettingsError.BASE_URL_INVALID), errors)

        errors = AiSettings(
            baseUrl = "https://",
            apiKey = "key",
        ).validationErrors()
        assertEquals(listOf(AiSettingsError.BASE_URL_INVALID), errors)
    }

    @Test
    fun emptyFields_reportAllRequiredErrors() {
        val errors = AiSettings(baseUrl = " ", model = " ", apiKey = " ").validationErrors()

        assertEquals(
            listOf(
                AiSettingsError.BASE_URL_REQUIRED,
                AiSettingsError.MODEL_REQUIRED,
                AiSettingsError.API_KEY_REQUIRED,
            ),
            errors,
        )
    }
}
