package com.example

import com.example.ai.GeminiRestPlanner
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GeminiRestPlannerTest {

    @Test
    fun `buildRequestJson contains prompt and action schema without image`() {
        val json = GeminiRestPlanner.buildRequestJson("do the thing", null)
        val root = JSONObject(json)
        val parts = root.getJSONArray("contents")
            .getJSONObject(0)
            .getJSONArray("parts")
        assertEquals(1, parts.length())
        assertEquals("do the thing", parts.getJSONObject(0).getString("text"))
        val config = root.getJSONObject("generationConfig")
        assertEquals("application/json", config.getString("responseMimeType"))
        val schema = config.getJSONObject("responseSchema")
        assertEquals("OBJECT", schema.getString("type"))
        assertTrue(schema.getJSONArray("required").toString().contains("action"))
        assertEquals(
            "NAVIGATE",
            schema.getJSONObject("properties")
                .getJSONObject("action")
                .getJSONArray("enum")
                .getString(0)
        )
    }

    @Test
    fun `buildRequestJson embeds screenshot as inline_data`() {
        val json = GeminiRestPlanner.buildRequestJson("look at this", "aGVsbG8=")
        val parts = JSONObject(json).getJSONArray("contents")
            .getJSONObject(0)
            .getJSONArray("parts")
        assertEquals(2, parts.length())
        val image = parts.getJSONObject(1).getJSONObject("inline_data")
        assertEquals("image/jpeg", image.getString("mime_type"))
        assertEquals("aGVsbG8=", image.getString("data"))
    }

    @Test
    fun `extractResponseText returns model text`() {
        val response = """
            {"candidates": [{"content": {"parts": [{"text": "{\"thought\": \"ok\", \"action\": \"DONE\", \"finalSummary\": \"done\"}"}], "role": "model"}}]}
        """.trimIndent()
        val text = GeminiRestPlanner.extractResponseText(response)
        assertTrue(text.contains("\"action\": \"DONE\""))
        assertFalse(text.contains("```"))
    }

    @Test
    fun `extractResponseText strips markdown fences`() {
        val response = """
            {"candidates": [{"content": {"parts": [{"text": "```json
            {\"thought\": \"x\", \"action\": \"WAIT\"}
            ```"}], "role": "model"}}]}
        """.trimIndent()
        val text = GeminiRestPlanner.extractResponseText(response)
        assertTrue(text.startsWith("{"))
        assertTrue(text.endsWith("}"))
    }

    @Test(expected = IllegalStateException::class)
    fun `extractResponseText throws on empty candidates`() {
        GeminiRestPlanner.extractResponseText("""{"candidates": []}""")
    }
}
