package com.wordtek.telegrab.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Reading the proxy links people actually paste. */
class ProxyLinkParserTest {

    @Test
    fun `a telegram mtproto link gives an MTProto proxy`() {
        val proxy = ProxyLinkParser.parse(
            "tg://proxy?server=proxy.example.com&port=443&secret=ee1603"
        )
        requireNotNull(proxy)
        assertEquals("proxy.example.com", proxy.server)
        assertEquals(443, proxy.port)
        assertEquals(ProxyKind.MTPROTO, proxy.kind)
        assertEquals("ee1603", proxy.secret)
    }

    @Test
    fun `the https form of a telegram link works the same`() {
        val proxy = ProxyLinkParser.parse(
            "https://t.me/proxy?server=1.2.3.4&port=8888&secret=abc"
        )
        requireNotNull(proxy)
        assertEquals("1.2.3.4", proxy.server)
        assertEquals(8888, proxy.port)
        assertEquals(ProxyKind.MTPROTO, proxy.kind)
    }

    @Test
    fun `a telegram link without a secret is SOCKS5`() {
        val proxy = ProxyLinkParser.parse(
            "tg://socks?server=s.example.com&port=1080&user=budi&pass=rahasia"
        )
        requireNotNull(proxy)
        assertEquals(ProxyKind.SOCKS5, proxy.kind)
        assertEquals("budi", proxy.username)
        assertEquals("rahasia", proxy.password)
    }

    @Test
    fun `percent encoding in link parameters is decoded`() {
        val proxy = ProxyLinkParser.parse(
            "tg://socks?server=s.example.com&port=1080&user=a%40b&pass=p%20q"
        )
        requireNotNull(proxy)
        assertEquals("a@b", proxy.username)
        assertEquals("p q", proxy.password)
    }

    @Test
    fun `a socks5 url with credentials is parsed`() {
        val proxy = ProxyLinkParser.parse("socks5://budi:rahasia@10.0.0.1:1080")
        requireNotNull(proxy)
        assertEquals("10.0.0.1", proxy.server)
        assertEquals(1080, proxy.port)
        assertEquals(ProxyKind.SOCKS5, proxy.kind)
        assertEquals("budi", proxy.username)
        assertEquals("rahasia", proxy.password)
    }

    @Test
    fun `a socks5 url without credentials leaves them empty`() {
        val proxy = ProxyLinkParser.parse("socks5://10.0.0.1:1080")
        requireNotNull(proxy)
        assertEquals("", proxy.username)
        assertEquals("", proxy.password)
    }

    @Test
    fun `an http url becomes an HTTP proxy`() {
        val proxy = ProxyLinkParser.parse("http://proxy.example.com:3128")
        requireNotNull(proxy)
        assertEquals(ProxyKind.HTTP, proxy.kind)
        assertEquals(3128, proxy.port)
    }

    @Test
    fun `a bare host and port is accepted as SOCKS5`() {
        val proxy = ProxyLinkParser.parse("1.2.3.4:1080")
        requireNotNull(proxy)
        assertEquals("1.2.3.4", proxy.server)
        assertEquals(1080, proxy.port)
        assertEquals(ProxyKind.SOCKS5, proxy.kind)
    }

    @Test
    fun `surrounding whitespace is ignored`() {
        val proxy = ProxyLinkParser.parse("  1.2.3.4:1080  ")
        requireNotNull(proxy)
        assertEquals("1.2.3.4", proxy.server)
    }

    @Test
    fun `nonsense is rejected rather than guessed at`() {
        assertNull(ProxyLinkParser.parse(""))
        assertNull(ProxyLinkParser.parse("   "))
        assertNull(ProxyLinkParser.parse("halo apa kabar"))
        assertNull(ProxyLinkParser.parse("tg://proxy"))
        assertNull(ProxyLinkParser.parse("1.2.3.4"))
    }

    @Test
    fun `an out of range port is rejected`() {
        assertNull(ProxyLinkParser.parse("1.2.3.4:0"))
        assertNull(ProxyLinkParser.parse("1.2.3.4:70000"))
        assertNull(ProxyLinkParser.parse("tg://proxy?server=a.com&port=99999&secret=x"))
    }

    @Test
    fun `a missing port is rejected`() {
        assertNull(ProxyLinkParser.parse("tg://proxy?server=a.com&secret=x"))
    }

    @Test
    fun `untested proxies say so and tested ones show milliseconds`() {
        val untested = ProxyConfig("a.com", 443, ProxyKind.MTPROTO)
        assertEquals("Belum diuji", untested.pingLabel)
        assertEquals("120 ms", untested.copy(pingMillis = 120).pingLabel)
        assertEquals(
            "Tidak terjangkau",
            untested.copy(pingMillis = ProxyConfig.UNREACHABLE).pingLabel,
        )
    }

    @Test
    fun `the display name is host and port`() {
        assertEquals("a.com:443", ProxyConfig("a.com", 443, ProxyKind.HTTP).displayName)
    }
}
