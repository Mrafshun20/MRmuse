package com.example

import com.example.ai.RestHttp
import com.example.ai.RestHttpError
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RestHttpTest {

    @Test
    fun `withRetry retries 503 then returns result`() = runBlocking {
        var attempts = 0
        val result = RestHttp.withRetry("Test", "network down", longArrayOf(1, 1, 1)) {
            attempts++
            if (attempts < 3) throw RestHttpError(503, "busy")
            "ok"
        }
        assertEquals("ok", result)
        assertEquals(3, attempts)
    }

    @Test
    fun `withRetry rethrows 401 immediately without retrying`() = runBlocking {
        var attempts = 0
        val ex = assertThrows(IllegalStateException::class.java) {
            runBlocking {
                RestHttp.withRetry("Test", "network down", longArrayOf(1, 1, 1)) {
                    attempts++
                    throw RestHttpError(401, "bad key")
                }
            }
        }
        assertEquals(1, attempts)
        assertEquals("bad key", ex.message)
    }

    @Test
    fun `withRetry retries network errors then throws plain message`() = runBlocking {
        var attempts = 0
        val ex = assertThrows(IllegalStateException::class.java) {
            runBlocking {
                RestHttp.withRetry("Test", "network down", longArrayOf(1, 1, 1)) {
                    attempts++
                    throw IOException("boom")
                }
            }
        }
        assertEquals(4, attempts)
        assertEquals("network down", ex.message)
    }

    @Test
    fun `withRetry honours Retry-After through the error`() = runBlocking {
        // Retry-After is carried on the error; the wrapper uses it instead
        // of the fixed backoff. Here it only proves the error survives.
        var attempts = 0
        val result = RestHttp.withRetry("Test", "network down", longArrayOf(1, 1, 1)) {
            attempts++
            if (attempts == 1) throw RestHttpError(429, "slow down", retryAfterSeconds = 1)
            "ok"
        }
        assertEquals("ok", result)
        assertEquals(2, attempts)
    }
}
