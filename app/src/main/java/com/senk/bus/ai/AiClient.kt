package com.senk.bus.ai

import com.senk.bus.data.RouteTransferParseResult
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * Sends one screenshot to an OpenAI-compatible Chat Completions endpoint and parses the result.
 *
 * Call this off the main thread (the UI uses `AppExecutors.networkIO`).
 */
class AiClient {

    fun analyze(
        settings: AiSettings,
        imageDataUrls: List<String>,
        additionalContext: String?,
    ): RouteTransferParseResult {
        val normalized = settings.normalized()
        if (!normalized.isComplete()) {
            throw AiException(AiException.Kind.MISSING_SETTINGS)
        }
        if (imageDataUrls.isEmpty()) {
            throw AiException(AiException.Kind.IMAGE_UNREADABLE)
        }
        val endpoint = try {
            URL(normalized.endpoint())
        } catch (e: Exception) {
            throw AiException(AiException.Kind.MISSING_SETTINGS, cause = e)
        }
        val requestBody = AiScreenshotProtocol.buildRequestBody(
            normalized,
            imageDataUrls,
            additionalContext,
        )
        val connection = try {
            endpoint.openConnection() as HttpURLConnection
        } catch (e: IOException) {
            throw AiException(AiException.Kind.NETWORK, cause = e)
        }
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            // Do not forward the Bearer token to an unexpected redirect target.
            connection.instanceFollowRedirects = false
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Authorization", "Bearer ${normalized.apiKey}")
            connection.setRequestProperty("User-Agent", "BusSchedule/1.0")
            val payload = requestBody.toByteArray(StandardCharsets.UTF_8)
            connection.setFixedLengthStreamingMode(payload.size)
            connection.outputStream.use { it.write(payload) }

            val status = connection.responseCode
            val responseBody = readResponseBody(connection, status)
            if (status !in 200..299) {
                throw AiException(
                    AiException.Kind.HTTP,
                    httpStatus = status,
                    detail = apiErrorDetail(responseBody),
                )
            }
            val content = AiScreenshotProtocol.extractAssistantContent(responseBody)
            return AiScreenshotProtocol.parseRoutes(content)
        } catch (e: SocketTimeoutException) {
            throw AiException(AiException.Kind.TIMEOUT, cause = e)
        } catch (e: IOException) {
            throw AiException(AiException.Kind.NETWORK, cause = e)
        } finally {
            connection.disconnect()
        }
    }

    private fun readResponseBody(connection: HttpURLConnection, status: Int): String {
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        return stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
    }

    private fun apiErrorDetail(body: String): String? {
        if (body.isBlank()) {
            return null
        }
        val message = try {
            val root = JSONObject(body)
            root.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: root.optString("message").takeIf { it.isNotBlank() }
        } catch (e: JSONException) {
            body.trim().replace(Regex("\\s+"), " ")
        }
        return message?.trim()?.take(MAX_ERROR_DETAIL)?.takeIf { it.isNotEmpty() }
    }

    companion object {
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 90_000
        private const val MAX_ERROR_DETAIL = 300
    }
}
