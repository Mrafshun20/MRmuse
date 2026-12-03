package com.example

import com.example.data.ApiKeyCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiKeyCodecTest {
    private val fakeEncrypt: (String) -> String = { it.reversed() }
    private val fakeDecrypt: (String) -> String = { it.reversed() }

    @Test
    fun roundTrip_encryptsAndDecrypts() {
        val stored = ApiKeyCodec.encode("  AIzaSecret  ", fakeEncrypt)
        assertTrue(stored.startsWith(ApiKeyCodec.PREFIX))
        assertTrue(!stored.contains("AIzaSecret"))
        assertEquals("AIzaSecret", ApiKeyCodec.decode(stored, fakeDecrypt))
    }

    @Test
    fun legacyPlainText_isStillReadable() {
        assertEquals("gsk_legacy", ApiKeyCodec.decode("gsk_legacy", fakeDecrypt))
    }

    @Test
    fun blankKey_storesEmpty() {
        assertEquals("", ApiKeyCodec.encode("   ", fakeEncrypt))
        assertEquals("", ApiKeyCodec.decode("", fakeDecrypt))
    }

    @Test
    fun keystoreFailure_fallsBackToPlainSoAppStaysUsable() {
        val stored = ApiKeyCodec.encode("sk-or-x", { throw IllegalStateException("no keystore") })
        assertEquals("sk-or-x", ApiKeyCodec.decode(stored, fakeDecrypt))
    }
}
