package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Direct Gemini REST fallback for [MuseAiPlanner].
 *
 * Firebase AI Logic is the primary planning backend, but it only works when the
 * app is configured with a `google-services.json` from a Firebase project.
 * When Firebase is unavailable (fresh clone, no google-services.json, App Check
 * failure) and a `GEMINI_API_KEY` is provided (via `.env`, exposed as
 * `BuildConfig.GEMINI_API_KEY`), the planner falls back to the public Gemini
 * REST API instead of failing outright.
 *
 * The API key is only ever sent to Google's API in the `x-goog-api-key`
 * header. It is never logged, and the request body never contains passwords —
 * only the same masked vault hints the Firebase path uses.
 */
object GeminiRestPlanner {

    private const val TAG = "GeminiRestPlanner"
    // Model is shared with MuseAiPlanner (Firebase path) via its
    // MODEL_NAME — one name for both paths. gemini-2.5-flash 404s on
    // the REST API, so it must not come back here.
    private const val ENDPOINT =
        "https://generativelanguage.googleapis.com/v1beta/models/${MuseAiPlanner.MODEL_NAME}:generateContent"
    private const val TIMEOUT_MS = 55_000L
    private const val CONNECT_TIMEOUT_MS = 15_000

    /**
     * Structured-output schema for the planner action, in Gemini REST format.
     * Mirrors the Firebase AI Logic schema in [MuseAiPlanner].
     */
    val ACTION_RESPONSE_SCHEMA_JSON = """
        {
          "type": "OBJECT",
          "properties": {
            "thought": {"type": "STRING", "description": "Brief reasoning in the user's language (Persian if user wrote Persian) explaining what you see on the page and the exact next step."},
            "action": {"type": "STRING", "enum": ["NAVIGATE", "CLICK", "TYPE", "FILL_CREDENTIAL", "SCROLL", "GO_BACK", "WAIT", "REQUEST_TAKEOVER", "DONE"], "description": "The single atomic browser maneuver to execute next."},
            "url": {"type": "STRING", "description": "Full https:// URL when action is NAVIGATE."},
            "elementId": {"type": "INTEGER", "description": "Target numeric data-muse-id when action is CLICK or TYPE."},
            "text": {"type": "STRING", "description": "Text to type when action is TYPE."},
            "submit": {"type": "BOOLEAN", "description": "Set true to press Enter or submit form after TYPE."},
            "vaultDomain": {"type": "STRING", "description": "Domain name from availableVaultAccounts when action is FILL_CREDENTIAL."},
            "usernameElementId": {"type": "INTEGER", "description": "Numeric data-muse-id of username/email field for FILL_CREDENTIAL."},
            "passwordElementId": {"type": "INTEGER", "description": "Numeric data-muse-id of password field for FILL_CREDENTIAL."},
            "submitElementId": {"type": "INTEGER", "description": "Numeric data-muse-id of login submit button for FILL_CREDENTIAL."},
            "scrollDirection": {"type": "STRING", "enum": ["DOWN", "UP"], "description": "Direction when action is SCROLL."},
            "reason": {"type": "STRING", "description": "Clear explanation to the user when action is REQUEST_TAKEOVER (e.g., CAPTCHA, 2FA/OTP, payment confirmation, or missing login credential)."},
            "finalSummary": {"type": "STRING", "description": "Complete, well-structured final answer/report for the user when action is DONE."}
          },
          "required": ["thought", "action"]
        }
    """.trimIndent()

    /**
     * Calls the Gemini REST API and returns the raw JSON action object
     * produced by the model (the same shape [MuseAiPlanner] parses).
     */
    suspend fun generateActionJson(
        prompt: String,
        screenshot: Bitmap?,
        apiKey: String
    ): String {
        val screenshotBase64 = screenshot?.let { encodeScreenshotToBase64(it) }
        val requestJson = buildRequestJson(prompt, screenshotBase64)
        return try {
            val responseJson = withTimeout(TIMEOUT_MS) {
                postGenerateContent(requestJson, apiKey)
            }
            extractResponseText(responseJson)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini REST call timed out", e)
            throw IllegalStateException("پاسخ‌دهی هوش مصنوعی بیش از حد طول کشید. لطفاً دوباره تلاش کنید.")
        }
    }

    /** Builds the `:generateContent` request body. Pure function, unit-tested. */
    fun buildRequestJson(prompt: String, screenshotBase64: String?): String {
        val partsArray = org.json.JSONArray().apply {
            put(JSONObject().put("text", prompt))
            if (!screenshotBase64.isNullOrBlank()) {
                put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject()
                            .put("mime_type", "image/jpeg")
                            .put("data", screenshotBase64)
                    )
                )
            }
        }
        val body = JSONObject()
            .put(
                "contents",
                org.json.JSONArray().put(JSONObject().put("parts", partsArray))
            )
            .put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0.2)
                    .put("responseMimeType", "application/json")
                    .put("responseSchema", JSONObject(ACTION_RESPONSE_SCHEMA_JSON))
            )
        return body.toString()
    }

    /** Extracts the model text from a `:generateContent` response. Pure function, unit-tested. */
    fun extractResponseText(responseJson: String): String {
        val root = JSONObject(responseJson)
        val candidates = root.optJSONArray("candidates")
            ?: throw IllegalStateException("پاسخ هوش مصنوعی فاقد نتیجه بود.")
        if (candidates.length() == 0) {
            val blockReason = root.optJSONObject("promptFeedback")?.optString("blockReason")
            throw IllegalStateException(
                if (!blockReason.isNullOrBlank()) "درخواست توسط فیلتر ایمنی رد شد ($blockReason)."
                else "پاسخ هوش مصنوعی فاقد نتیجه بود."
            )
        }
        val parts = candidates.getJSONObject(0)
            .optJSONObject("content")
            ?.optJSONArray("parts")
            ?: throw IllegalStateException("پاسخ هوش مصنوعی فاقد نتیجه بود.")
        if (parts.length() == 0) {
            throw IllegalStateException("پاسخ هوش مصنوعی فاقد نتیجه بود.")
        }
        val raw = parts.getJSONObject(0).optString("text", "").trim()
        if (raw.isBlank()) throw IllegalStateException("مدل هوش مصنوعی پاسخ خالی برگرداند.")
        // Defensive: strip markdown fences if the model wrapped the JSON.
        return raw
            .removePrefix("```json").removePrefix("```")
            .removeSuffix("```").trim()
    }

    /** Compresses a screenshot to JPEG and Base64-encodes it for `inline_data`. */
    fun encodeScreenshotToBase64(screenshot: Bitmap): String {
        val stream = ByteArrayOutputStream()
        screenshot.compress(Bitmap.CompressFormat.JPEG, 75, stream)
        return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
    }

    /** HTTP statuses worth retrying (overload / rate limit / gateway). */
    private val RETRYABLE_STATUSES = setOf(429, 500, 502, 503, 504)
    private val RETRY_DELAYS_MS = longArrayOf(2_000L, 5_000L, 10_000L)

    /** Carries the HTTP status so the retry wrapper can tell transient errors apart. */
    private class HttpError(val status: Int, message: String, val retryAfterSeconds: Long? = null) :
        IllegalStateException(message)

    /**
     * Posts to :generateContent, automatically retrying transient failures
     * (503 overload, 429 rate limit, 5xx gateway) with backoff — a single
     * "high demand" spike must not kill the mission. Non-retryable errors
     * (400/401/403/404) are thrown immediately.
     */
    private suspend fun postGenerateContent(requestJson: String, apiKey: String): String {
        var lastError: HttpError? = null
        for (attempt in 0..RETRY_DELAYS_MS.size) {
            try {
                return postOnce(requestJson, apiKey)
            } catch (e: HttpError) {
                if (e.status !in RETRYABLE_STATUSES || attempt == RETRY_DELAYS_MS.size) throw e
                lastError = e
                val waitMs = e.retryAfterSeconds?.let { minOf(it * 1_000L, 10_000L) }
                    ?: RETRY_DELAYS_MS[attempt]
                Log.w(TAG, "Gemini REST ${e.status}, retry ${attempt + 1}/${RETRY_DELAYS_MS.size} after ${waitMs}ms")
                delay(waitMs)
            } catch (e: IOException) {
                // DNS / connection failure (e.g. "Unable to resolve host") — retry briefly,
                // then say it plainly in Persian instead of showing the raw English error.
                if (attempt == RETRY_DELAYS_MS.size) {
                    throw IllegalStateException("گوشی به سرور Google وصل نمی‌شود (DNS/اینترنت). VPN یا Wi‑Fi را بررسی کنید و دوباره تلاش کنید.")
                }
                Log.w(TAG, "Gemini REST network error, retry ${attempt + 1}/${RETRY_DELAYS_MS.size}", e)
                delay(RETRY_DELAYS_MS[attempt])
            }
        }
        throw lastError ?: IllegalStateException("خطای Gemini REST.")
    }

    private suspend fun postOnce(requestJson: String, apiKey: String): String =
        withContext(Dispatchers.IO) {
            val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("x-goog-api-key", apiKey)
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = TIMEOUT_MS.toInt()
                doOutput = true
            }
            try {
                connection.outputStream.use { out ->
                    out.write(requestJson.toByteArray(Charsets.UTF_8))
                }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader(Charsets.UTF_8)?.readText().orEmpty()
                if (status !in 200..299) {
                    val retryAfter = connection.getHeaderField("Retry-After")?.toLongOrNull()
                    throw HttpError(status, friendlyErrorMessage(status, body), retryAfter)
                }
                body
            } finally {
                connection.disconnect()
            }
        }

    private fun friendlyErrorMessage(status: Int, body: String): String {
        val serverMessage = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message")
        }.getOrNull().orEmpty()
        return when (status) {
            400 -> "کلید هوش مصنوعی نامعتبر است یا درخواست رد شد. ${serverMessage}".trim()
            401, 403 -> "دسترسی به Gemini با این کلید رد شد (کد $status). کلید API را بررسی کنید."
            404 -> "مدل ${MuseAiPlanner.MODEL_NAME} در دسترس نیست (کد 404)."
            429 -> "سهمیه رایگان Gemini تمام شد یا درخواست‌ها زیاد است (کد 429). کمی بعد دوباره تلاش کنید."
            503 -> "سرور Gemini فعلاً شلوغ است (کد 503). کمی بعد دوباره تلاش کنید."
            else -> "خطای Gemini REST (کد $status). ${serverMessage}".trim()
        }
    }
}
