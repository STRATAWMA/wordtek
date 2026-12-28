package com.wordtek.telegrab.network

import java.net.URI
import java.util.Locale

/**
 * Reads the proxy links people actually paste.
 *
 * Telegram proxies circulate as `tg://proxy?...` or `https://t.me/proxy?...`,
 * and ordinary proxies as `socks5://user:pass@host:port`. Typing the fields by
 * hand is error-prone, so pasting a link is the main way to add one.
 */
object ProxyLinkParser {

    /** @return the parsed proxy, or null when [link] is not one we understand. */
    fun parse(link: String): ProxyConfig? {
        val text = link.trim()
        if (text.isEmpty()) return null

        return when {
            text.startsWith("tg://proxy", ignoreCase = true) ||
                text.startsWith("tg://socks", ignoreCase = true) -> parseTelegram(text)

            text.contains("t.me/proxy", ignoreCase = true) ||
                text.contains("t.me/socks", ignoreCase = true) -> parseTelegram(text)

            text.startsWith("socks5://", ignoreCase = true) ||
                text.startsWith("socks://", ignoreCase = true) -> parseUrl(text, ProxyKind.SOCKS5)

            text.startsWith("http://", ignoreCase = true) ||
                text.startsWith("https://", ignoreCase = true) -> parseUrl(text, ProxyKind.HTTP)

            else -> parseHostPort(text)
        }
    }

    private fun parseTelegram(link: String): ProxyConfig? {
        val query = link.substringAfter('?', "").ifEmpty { return null }
        val params = query.split('&')
            .mapNotNull { pair ->
                val key = pair.substringBefore('=', "")
                val value = pair.substringAfter('=', "")
                if (key.isEmpty()) null else key.lowercase(Locale.US) to urlDecode(value)
            }
            .toMap()

        val server = params["server"].orEmpty()
        val port = params["port"]?.toIntOrNull() ?: return null
        if (server.isBlank() || !isValidPort(port)) return null

        val secret = params["secret"].orEmpty()
        // A secret means MTProto; user/pass means SOCKS5. Telegram uses the same
        // link shape for both.
        return if (secret.isNotBlank()) {
            ProxyConfig(server = server, port = port, kind = ProxyKind.MTPROTO, secret = secret)
        } else {
            ProxyConfig(
                server = server,
                port = port,
                kind = ProxyKind.SOCKS5,
                username = params["user"].orEmpty(),
                password = params["pass"].orEmpty(),
            )
        }
    }

    private fun parseUrl(link: String, kind: ProxyKind): ProxyConfig? = runCatching {
        val uri = URI(link)
        val host = uri.host ?: return null
        val port = uri.port.takeIf { it > 0 } ?: return null
        if (!isValidPort(port)) return null

        val credentials = uri.userInfo.orEmpty()
        ProxyConfig(
            server = host,
            port = port,
            kind = kind,
            username = credentials.substringBefore(':', ""),
            password = credentials.substringAfter(':', ""),
        )
    }.getOrNull()

    /** Bare "host:port", which is how proxies are quoted most often. */
    private fun parseHostPort(text: String): ProxyConfig? {
        val host = text.substringBeforeLast(':', "").ifEmpty { return null }
        val port = text.substringAfterLast(':', "").toIntOrNull() ?: return null
        if (!isValidPort(port) || host.isBlank() || host.contains(' ')) return null
        return ProxyConfig(server = host, port = port, kind = ProxyKind.SOCKS5)
    }

    private fun isValidPort(port: Int): Boolean = port in 1..65_535

    private fun urlDecode(value: String): String =
        runCatching { java.net.URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
}
