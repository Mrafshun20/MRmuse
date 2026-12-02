package com.example

import com.example.ai.OpenAiCompatiblePlanner
import com.example.ai.OpenAiCompatiblePlanner.ProviderConfig
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OpenAiCompatiblePlannerTest {

    private fun localConfig(port: Int, supportsVision: Boolean = false) =
        ProviderConfig(
            baseUrl = "http://127.0.0.1:$port/openai/v1",
            model = "test-model",
            supportsVision = supportsVision
        )

    /** Starts a tiny HTTP server; the handler answers with [status] + [body]. */
    private fun startServer(
        statusForCall: (callNumber: Int) -> Pair<Int, String>
    ): Pair<HttpServer, AtomicInteger> {
        val calls = AtomicInteger(0)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/openai/v1/chat/completions") { exchange ->
            val (status, body) = statusForCall(calls.incrementAndGet())
            val bytes = body.toByteArray(Charsets.UTF_8)
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.executor = null
        server.start()
        return server to calls
    }

    @Test
    fun `buildRequestJson is text-only without image`() {
        val json = OpenAiCompatiblePlanner.buildRequestJson("test-model", "do the thing", null)
        val root = JSONObject(json)
        assertEquals("test-model", root.getString("model"))
        assertEquals(0.2, root.getDouble("temperature"), 0.001)
        assertEquals("json_object", root.getJSONObject("response_format").getString("type"))
        val messages = root.getJSONArray("messages")
        assertEquals(2, messages.length())
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        assertTrue(messages.getJSONObject(0).getString("content").contains("single JSON object"))
        val user = messages.getJSONObject(1)
        assertEquals("user", user.getString("role"))
        val content = user.getJSONArray("content")
        assertEquals(1, content.length())
        assertEquals("text", content.getJSONObject(0).getString("type"))
        assertEquals("do the thing", content.getJSONObject(0).getString("text"))
    }

    @Test
    fun `buildRequestJson embeds screenshot as image_url data URI`() {
        val json = OpenAiCompatiblePlanner.buildRequestJson("test-model", "look", "aGVsbG8=")
        val content = JSONObject(json).getJSONArray("messages")
            .getJSONObject(1)
            .getJSONArray("content")
        assertEquals(2, content.length())
        val image = content.getJSONObject(1)
        assertEquals("image_url", image.getString("type"))
        assertEquals(
            "data:image/jpeg;base64,aGVsbG8=",
            image.getJSONObject("image_url").getString("url")
        )
    }

    @Test
    fun `extractResponseText returns assistant content`() {
        val response = """
            {"choices": [{"message": {"role": "assistant", "content": "{\"thought\": \"ok\", \"action\": \"DONE\", \"finalSummary\": \"done\"}"}}]}
        """.trimIndent()
        val text = OpenAiCompatiblePlanner.extractResponseText(response)
        assertTrue(text.contains("\"action\": \"DONE\""))
        assertFalse(text.contains("```"))
    }

    @Test
    fun `extractResponseText strips markdown fences`() {
        val response = """
            {"choices": [{"message": {"role": "assistant", "content": "```json
            {\"thought\": \"x\", \"action\": \"WAIT\"}
            ```"}}]}
        """.trimIndent()
        val text = OpenAiCompatiblePlanner.extractResponseText(response)
        assertTrue(text.startsWith("{"))
        assertTrue(text.endsWith("}"))
    }

    @Test(expected = IllegalStateException::class)
    fun `extractResponseText throws on empty choices`() {
        OpenAiCompatiblePlanner.extractResponseText("""{"choices": []}""")
    }

    @Test
    fun `generateActionJson retries 503 then succeeds`() = runBlocking {
        val (server, calls) = startServer { call ->
            if (call < 3) {
                503 to """{"error": {"message": "high demand"}}"""
            } else {
                200 to """{"choices": [{"message": {"role": "assistant", "content": "{\"thought\": \"x\", \"action\": \"WAIT\"}"}}]}"""
            }
        }
        try {
            val result = OpenAiCompatiblePlanner.generateActionJson(
                config = localConfig(server.address.port),
                prompt = "do it",
                screenshot = null,
                apiKey = "test-key",
                delaysMs = longArrayOf(1, 1, 1)
            )
            assertTrue(result.contains("\"action\": \"WAIT\""))
            assertEquals(3, calls.get())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `generateActionJson throws clear key message on 401`() = runBlocking {
        val (server, calls) = startServer {
            401 to """{"error": {"message": "Incorrect API key provided", "type": "invalid_request_error", "code": "invalid_api_key"}}"""
        }
        try {
            val ex = assertThrows(IllegalStateException::class.java) {
                runBlocking {
                    OpenAiCompatiblePlanner.generateActionJson(
                        config = localConfig(server.address.port),
                        prompt = "do it",
                        screenshot = null,
                        apiKey = "bad-key",
                        delaysMs = longArrayOf(1, 1, 1)
                    )
                }
            }
            assertTrue(ex.message!!.contains("کلید"))
            assertEquals(1, calls.get())
        } finally {
            server.stop(0)
        }
    }
}
