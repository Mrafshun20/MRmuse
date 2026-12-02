package com.example

import com.example.data.MuseRepository
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MuseRepositoryTest {

    @Test
    fun `normalizeDomain strips scheme www and path`() {
        assertEquals("github.com", MuseRepository.normalizeDomain("https://github.com/login"))
        assertEquals("github.com", MuseRepository.normalizeDomain("https://www.github.com"))
        assertEquals("github.com", MuseRepository.normalizeDomain("github.com"))
        assertEquals("torob.com", MuseRepository.normalizeDomain("WWW.TOROB.COM"))
        assertEquals("sub.example.com", MuseRepository.normalizeDomain("https://sub.example.com/a/b?x=1"))
    }

    @Test
    fun `normalizeDomain returns empty for blank input`() {
        assertEquals("", MuseRepository.normalizeDomain(""))
        assertEquals("", MuseRepository.normalizeDomain("   "))
    }

    @Test
    fun `ensureHttps keeps existing scheme and adds https otherwise`() {
        assertEquals("https://example.com", MuseRepository.ensureHttps("example.com"))
        assertEquals("https://example.com", MuseRepository.ensureHttps("https://example.com"))
        assertEquals("http://example.com", MuseRepository.ensureHttps("http://example.com"))
        assertEquals("https://torob.com", MuseRepository.ensureHttps("  torob.com  "))
    }
}
