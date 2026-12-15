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
        assertEquals(
            "high",
            userContent.getJSONObject(1).getJSONObject("image_url").getString("detail"),
        )
    }

    @Test
    fun buildRequestBody_includesAllSegmentedImagesWithHighDetail() {
        val body = JSONObject(
            AiScreenshotProtocol.buildRequestBody(
                settings,
                listOf(
                    "data:image/jpeg;base64,AAAA",
                    "data:image/jpeg;base64,BBBB",
                ),
                null,
            ),
        )
        val userContent = body.getJSONArray("messages")
            .getJSONObject(1)
            .getJSONArray("content")

        assertEquals(3, userContent.length())
        val prompt = userContent.getJSONObject(0).getString("text")
        assertTrue(prompt.contains("2 个分段图片"))
        assertTrue(prompt.contains("从上到下的顺序"))
        assertTrue(prompt.contains("相邻分段可能包含重叠的行或时间"))
        assertTrue(prompt.contains("重复出现的线路或时间只保留一次"))

        val first = userContent.getJSONObject(1).getJSONObject("image_url")
        val second = userContent.getJSONObject(2).getJSONObject("image_url")
        assertEquals("data:image/jpeg;base64,AAAA", first.getString("url"))
        assertEquals("data:image/jpeg;base64,BBBB", second.getString("url"))
        assertEquals("high", first.getString("detail"))
        assertEquals("high", second.getString("detail"))
    }

    @Test
    fun prompt_forbidsInventingAndRequiresVerbatimScreenshotEvidence() {
        val body = JSONObject(
            AiScreenshotProtocol.buildRequestBody(
                settings,
                "data:image/png;base64,AAAA",
                "这可能是机场快线",
            ),
        )
        val messages = body.getJSONArray("messages")
        val systemPrompt = messages.getJSONObject(0).getString("content")
        val userPrompt = messages.getJSONObject(1)
            .getJSONArray("content")
            .getJSONObject(0)
            .getString("text")

        assertTrue(systemPrompt.contains("严禁使用常识"))
        assertTrue(systemPrompt.contains("不得根据车次号推断线路或始发终到站"))
        assertTrue(systemPrompt.contains("原样抄录"))
        assertTrue(systemPrompt.contains("截图没有显示对应列或无法确认时，不要输出该线路"))
        assertTrue(systemPrompt.contains("至少有一个明确时间"))
        assertTrue(systemPrompt.contains("输出前逐条自查"))
        assertFalse(systemPrompt.contains("如果只有起终点，可用"))

        assertTrue(userPrompt.contains("只逐字摘录截图中可确认的"))
        assertTrue(userPrompt.contains("禁止用常识补全站名、车次或班次"))
        assertTrue(userPrompt.contains("仅用于消歧"))
        assertTrue(userPrompt.contains("不能作为新增车次、站点名或发车时间的依据"))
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
