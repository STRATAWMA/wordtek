package com.wordtek.telegrab.browser

import com.wordtek.telegrab.data.SearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlUtilsTest {

    private val engine = SearchEngine.GOOGLE

    @Test
    fun `a full url is passed through untouched`() {
        assertEquals(
            "https://example.com/a?b=c",
            UrlUtils.toUrlOrSearch("https://example.com/a?b=c", engine),
        )
        assertEquals("http://example.com", UrlUtils.toUrlOrSearch("http://example.com", engine))
    }

    @Test
    fun `a bare host gets https`() {
        assertEquals("https://example.com", UrlUtils.toUrlOrSearch("example.com", engine))
        assertEquals("https://sub.example.co.id/x", UrlUtils.toUrlOrSearch("sub.example.co.id/x", engine))
    }

    @Test
    fun `an ip address with a port is treated as a host`() {
        assertEquals("https://192.168.1.5:8080", UrlUtils.toUrlOrSearch("192.168.1.5:8080", engine))
    }

    @Test
    fun `localhost with a port is a host`() {
        assertTrue(UrlUtils.toUrlOrSearch("localhost:3000", engine).startsWith("https://localhost"))
    }

    @Test
    fun `words with a space become a search`() {
        val result = UrlUtils.toUrlOrSearch("kucing lucu", engine)
        assertTrue(result.startsWith(SearchEngine.GOOGLE.queryUrl))
        assertTrue(result.contains("kucing"))
    }

    @Test
    fun `a single word that is not a host becomes a search`() {
        val result = UrlUtils.toUrlOrSearch("telegram", engine)
        assertTrue(result.startsWith(SearchEngine.GOOGLE.queryUrl))
    }

    @Test
    fun `empty input goes nowhere`() {
        assertEquals("about:blank", UrlUtils.toUrlOrSearch("   ", engine))
    }

    @Test
    fun `search terms are percent encoded`() {
        val result = UrlUtils.toUrlOrSearch("a&b=c", engine)
        assertFalse("raw ampersand would break the query", result.endsWith("a&b=c"))
    }

    @Test
    fun `each engine builds its own query url`() {
        SearchEngine.entries.forEach { candidate ->
            val result = UrlUtils.toUrlOrSearch("halo dunia", candidate)
            assertTrue(result.startsWith(candidate.queryUrl))
        }
    }

    @Test
    fun `display host drops the www prefix`() {
        assertEquals("example.com", UrlUtils.displayHost("https://www.example.com/path"))
        assertEquals("sub.example.com", UrlUtils.displayHost("https://sub.example.com"))
    }

    @Test
    fun `display host falls back to the input when it cannot be parsed`() {
        assertEquals("tidak valid", UrlUtils.displayHost("tidak valid"))
    }

    @Test
    fun `https is recognised as secure`() {
        assertTrue(UrlUtils.isSecure("https://a.com"))
        assertFalse(UrlUtils.isSecure("http://a.com"))
    }
}
