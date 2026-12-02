package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * OpenAI-compatible chat-completions planner (Groq, OpenRouter, ...).
 *
 * Same role as [GeminiRestPlanner]: when Firebase AI Logic is unavailable,
 * planning falls back to a plain HTTPS call instead of failing outright.
 * The provider's key is only ever sent to that provider's API in the
 * `Authorization: Bearer` header. It is never logged, and the request body
 * never contains passwords — only the same masked vault hints the Firebase
 * path uses.
 *
 * The returned JSON action string has exactly the shape [MuseAiPlanner]
 * parses, so planning works unchanged whichever provider answers.
 */
object OpenAiCompatiblePlanner {

    private const val TAG = "OpenAiCompatiblePlanner"
    private const val TIMEOUT_MS = 55_000L
    private const val CONNECT_TIMEOUT_MS = 15_000

    data class ProviderConfig(
        val baseUrl: String,
        val model: String,
        val supportsVision: Boolean
    )

    /** Forces a single JSON object; the planner prompt already carries the full rules. */
    private const val SYSTEM_PROMPT = "You are Muse, an autonomous AI web browser agent. " +
        "Reply with a single JSON object only — no other text, no markdown fences. " +
        "The object must have \"thought\" (string, brief reasoning) and \"action\" " +
        "(one of NAVIGATE, CLICK, TYPE, FILL_CREDENTIAL, SCROLL, GO_BACK, WAIT, " +
        "REQUEST_TAKEOVER, DONE), plus the fields the action needs: url, elementId, " +
        "text, submit, vaultDomain, usernameElementId, passwordElementId, " +
        "submitElementId, scrollDirection, reason, finalSummary."

    /**
     * Calls the provider's chat-completions endpoint and returns the raw JSON
     * action object produced by the model (the same shape [MuseAiPlanner]
     * parses). The screenshot is sent only when the model supports vision;
     * text-only models still work because the prompt carries the page
     * accessibility snapshot.
     */
    suspend fun generateActionJson(
        config: ProviderConfig,
        prompt: String,
        screenshot: Bitmap?,
        apiKey: String,
        delaysMs: LongArray = RestHttp.RETRY_DELAYS_MS
    ): String {
        val screenshotBase64 = if (config.supportsVision) {
            screenshot?.let { GeminiRestPlanner.encodeScreenshotToBase64(it) }
        } else {
            null
        }
        val requestJson = buildRequestJson(config.model, prompt, screenshotBase64)
        return try {
            val responseJson = withTimeout(TIMEOUT_MS) {
                postChatCompletions(config, requestJson, apiKey, delaysMs)
            }
            extractResponseText(responseJson)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "chat completions call timed out", e)
            throw IllegalStateException("پاسخ‌دهی هوش مصنوعی بیش از حد طول کشید. لطفاً دوباره تلاش کنید.")
        }
    }

    /** Builds the chat-completions request body. Pure function, unit-tested. */
    fun buildRequestJson(model: String, prompt: String, screenshotBase64: String?): String {
        val userContent = JSONArray().apply {
            put(JSONObject().put("type", "text").put("text", prompt))
            if (!screenshotBase64.isNullOrBlank()) {
                put(
                    JSONObject().put("type", "image_url").put(
                        "image_url",
                        JSONObject().put("url", "data:image/jpeg;base64,$screenshotBase64")
                    )
                )
            }
        }
        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
            put(JSONObject().put("role", "user").put("content", userContent))
        }
        return JSONObject()
            .put("model", model)
            .put("temperature", 0.2)
            .put("messages", messages)
            .put("response_format", JSONObject().put("type", "json_object"))
            .toString()
    }

    /** Extracts the assistant message from a chat-completions response. Pure function, unit-tested. */
    fun extractResponseText(responseJson: String): String {
        val root = JSONObject(responseJson)
        val choices = root.optJSONArray("choices")
            ?: throw IllegalStateException("پاسخ هوش مصنوعی فاقد نتیجه بود.")
        if (choices.length() == 0) {
            throw IllegalStateException("پاسخ هوش مصنوعی فاقد نتیجه بود.")
        }
        val raw = choices.getJSONObject(0)
            .optJSONObject("message")
            ?.optString("content", "").orEmpty().trim()
        if (raw.isBlank()) throw IllegalStateException("مدل هوش مصنوعی پاسخ خالی برگرداند.")
        // Defensive: strip markdown fences if the model wrapped the JSON.
        return raw
            .removePrefix("```json").removePrefix("```")
            .removeSuffix("```").trim()
    }

    private suspend fun postChatCompletions(
        config: ProviderConfig,
        requestJson: String,
        apiKey: String,
        delaysMs: LongArray
    ): String =
        RestHttp.withRetry(
            tag = TAG,
            networkErrorMessage = "گوشی به سرور هوش مصنوعی وصل نمی‌شود (DNS/اینترنت). VPN یا Wi‑Fi را بررسی کنید و دوباره تلاش کنید.",
            delaysMs = delaysMs
        ) {
            postOnce(config, requestJson, apiKey)
        }

    private suspend fun postOnce(
        config: ProviderConfig,
        requestJson: String,
        apiKey: String
    ): String =
        withContext(Dispatchers.IO) {
            val connection = (URL("${config.baseUrl}/chat/completions").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Authorization", "Bearer $apiKey")
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = TIMEOUT_MS.toInt()
                doOutput = true
            }
            try {
                connection.outputStream.use { out ->
                    out.write(requestJson.toByteArray(Charsets.UTF_8))
                }
                RestHttp.readResponse(connection, ::friendlyErrorMessage)
            } finally {
                connection.disconnect()
            }
        }

    private fun friendlyErrorMessage(status: Int, body: String): String {
        val serverMessage = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message")
        }.getOrNull().orEmpty()
        return when (status) {
            400 -> "درخواست به هوش مصنوعی رد شد. ${serverMessage}".trim()
            401, 403 -> "دسترسی با این کلید رد شد (کد $status). کلید را بررسی کنید."
            404 -> "مدل در دسترس نیست (کد 404). سرویس دیگری را انتخاب کنید."
            429 -> "سهمیه رایگان تمام شد یا درخواست‌ها زیاد است (کد 429). کمی بعد دوباره تلاش کنید یا سرویس دیگری را انتخاب کنید."
            503 -> "سرور هوش مصنوعی فعلاً شلوغ است (کد 503). کمی بعد دوباره تلاش کنید."
            else -> "خطای سرویس هوش مصنوعی (کد $status). ${serverMessage}".trim()
        }
    }
}
