package com.example.ai

import android.util.Log
import kotlinx.coroutines.delay
import java.io.IOException
import java.net.HttpURLConnection

/**
 * Shared HTTP plumbing for the REST planners (Gemini + OpenAI-compatible).
 * Carries the HTTP status so the retry wrapper can tell transient errors
 * apart from permanent ones.
 */
internal class RestHttpError(
    val status: Int,
    message: String,
    val retryAfterSeconds: Long? = null
) : IllegalStateException(message)

internal object RestHttp {

    /** HTTP statuses worth retrying (overload / rate limit / gateway). */
    val RETRYABLE_STATUSES = setOf(429, 500, 502, 503, 504)

    /** Backoff between retries. Kept short so retries fit the 55s call timeout. */
    val RETRY_DELAYS_MS = longArrayOf(2_000L, 5_000L, 10_000L)

    /**
     * Runs [block], automatically retrying transient failures (503 overload,
     * 429 rate limit, 5xx gateway, DNS/connection errors) with backoff — a
     * single "high demand" spike must not kill the mission. Non-retryable
     * errors (400/401/403/404) are thrown immediately. [delaysMs] is
     * injectable so unit tests can retry without waiting.
     */
    suspend fun <T> withRetry(
        tag: String,
        networkErrorMessage: String,
        delaysMs: LongArray = RETRY_DELAYS_MS,
        block: suspend () -> T
    ): T {
        var lastError: RestHttpError? = null
        for (attempt in 0..delaysMs.size) {
            try {
                return block()
            } catch (e: RestHttpError) {
                if (e.status !in RETRYABLE_STATUSES || attempt == delaysMs.size) throw e
                lastError = e
                val waitMs = e.retryAfterSeconds?.let { minOf(it * 1_000L, 10_000L) }
                    ?: delaysMs[attempt]
                Log.w(tag, "REST ${e.status}, retry ${attempt + 1}/${delaysMs.size} after ${waitMs}ms")
                delay(waitMs)
            } catch (e: IOException) {
                // DNS / connection failure (e.g. "Unable to resolve host") —
                // retry briefly, then say it plainly instead of showing the
                // raw English error.
                if (attempt == delaysMs.size) throw IllegalStateException(networkErrorMessage)
                Log.w(tag, "REST network error, retry ${attempt + 1}/${delaysMs.size}", e)
                delay(delaysMs[attempt])
            }
        }
        throw lastError ?: IllegalStateException(networkErrorMessage)
    }

    /**
     * Reads the body of an [HttpURLConnection] after the request. On a
     * non-2xx status throws [RestHttpError] with a friendly message from
     * [friendlyError].
     */
    fun readResponse(
        connection: HttpURLConnection,
        friendlyError: (status: Int, body: String) -> String
    ): String {
        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val body = stream?.bufferedReader(Charsets.UTF_8)?.readText().orEmpty()
        if (status !in 200..299) {
            val retryAfter = connection.getHeaderField("Retry-After")?.toLongOrNull()
            throw RestHttpError(status, friendlyError(status, body), retryAfter)
        }
        return body
    }
}
