package com.senk.bus.ai

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AiScreenshotProtocolTest {

    private val settings = AiSettings(
        baseUrl = "https://api.openai.com/v1",
        model = "gpt-4o-mini",
        apiKey = "test-key",
    )

    @Test
    fun buildRequestBody_includesModelImageAndAdditionalContext() {
        val body = JSONObject(
            AiScreenshotProtocol.buildRequestBody(
                settings,
                "data:image/png;base64,AAAA",
                "只识别 18:00 之后的班次",
            ),
        )

        assertEquals("gpt-4o-mini", body.getString("model"))
        assertFalse(body.has("temperature"))
        val messages = body.getJSONArray("messages")
        assertEquals(2, messages.length())
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        assertTrue(messages.getJSONObject(0).getString("content").contains("HH:mm"))

        val userContent = messages.getJSONObject(1).getJSONArray("content")
        assertEquals(2, userContent.length())
        val prompt = userContent.getJSONObject(0).getString("text")
        assertTrue(prompt.contains("只识别 18:00 之后的班次"))
        assertEquals(
            "data:image/png;base64,AAAA",
            userContent.getJSONObject(1).getJSONObject("image_url").getString("url"),
        )
    }

    @Test
    fun extractAssistantContent_supportsStringAndContentPartArray() {
        val stringResponse = """
            {"choices":[{"message":{"role":"assistant","content":"{\"routes\":[]}"}}]}
        """.trimIndent()
        assertEquals(
            "{\"routes\":[]}",
            AiScreenshotProtocol.extractAssistantContent(stringResponse),
        )

        val arrayResponse = """
            {"choices":[{"message":{"content":[
              {"type":"text","text":"prefix "},
              {"type":"text","text":"{\"routes\":[]}"}
            ]}}]}
        """.trimIndent()
        assertEquals(
            "prefix {\"routes\":[]}",
            AiScreenshotProtocol.extractAssistantContent(arrayResponse),
        )
    }

    @Test
    fun extractAssistantContent_rejectsMissingChoices() {
        val error = assertThrows(AiException::class.java) {
            AiScreenshotProtocol.extractAssistantContent(
                """{"error":{"message":"invalid api key"}}""",
            )
        }
        assertEquals(AiException.Kind.INVALID_RESPONSE, error.kind)
        assertEquals("invalid api key", error.detail)
    }

    @Test
    fun parseRoutes_normalizesMergesDeduplicatesAndCountsInvalidEntries() {
        val content = """
            ```json
            {
              "routes": [
                {
                  "name": "机场快线",
                  "origin": "公司",
                  "destination": "机场",
                  "departureTimes": ["8:05", "08:05", "18:30", "25:00"]
                },
                {
                  "name": "机场快线",
                  "origin": "公司",
                  "destination": "机场",
                  "schedules": [
                    {"departureTime": "09:00"},
                    {"time": "7:45"}
                  ]
                },
                {
                  "name": " ",
                  "origin": "A",
                  "destination": "B",
                  "departureTimes": ["08:00"]
                },
                {
                  "route": "夜班",
                  "from": "车站",
                  "to": "家",
                  "times": "22:10，23:30、bad"
                }
              ]
            }
            ```
        """.trimIndent()

        val result = AiScreenshotProtocol.parseRoutes(content)

        assertEquals(2, result.routes.size)
        assertEquals(3, result.skippedEntries)

        val airport = result.routes[0]
        assertEquals("机场快线", airport.name)
        assertEquals("公司", airport.origin)
        assertEquals("机场", airport.destination)
        assertEquals(listOf("07:45", "08:05", "09:00", "18:30"), airport.departureTimes)
        assertFalse(airport.isDefault)
        assertFalse(airport.isFavorite)

        val night = result.routes[1]
        assertEquals("夜班", night.name)
        assertEquals(listOf("22:10", "23:30"), night.departureTimes)
    }

    @Test
    fun parseRoutes_acceptsRootArrayAndFullWidthColon() {
        val result = AiScreenshotProtocol.parseRoutes(
            """[{"name":"R","origin":"O","destination":"D","departureTimes":"7：05"}]""",
        )

        assertEquals(1, result.routes.size)
        assertEquals(listOf("07:05"), result.routes[0].departureTimes)
        assertEquals(0, result.skippedEntries)
    }

    @Test
    fun parseRoutes_rejectsPayloadWithoutRoutesArray() {
        val error = assertThrows(AiException::class.java) {
            AiScreenshotProtocol.parseRoutes("""{"result":"none"}""")
        }
        assertEquals(AiException.Kind.INVALID_RESPONSE, error.kind)
    }

    @Test
    fun normalizeTime_acceptsOnlyClockTimes() {
        assertEquals("08:30", AiScreenshotProtocol.normalizeTime("08:30"))
        assertEquals("08:30", AiScreenshotProtocol.normalizeTime("8：30"))
        assertEquals("23:59", AiScreenshotProtocol.normalizeTime(" 23:59 "))
        assertNull(AiScreenshotProtocol.normalizeTime("24:00"))
        assertNull(AiScreenshotProtocol.normalizeTime("08:99"))
        assertNull(AiScreenshotProtocol.normalizeTime("8:5"))
        assertNull(AiScreenshotProtocol.normalizeTime("abc"))
    }
}
