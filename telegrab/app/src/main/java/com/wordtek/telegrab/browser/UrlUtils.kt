package com.wordtek.telegrab.browser

import com.wordtek.telegrab.data.SearchEngine

/** Turning what the user typed into something a WebView can load. */
object UrlUtils {

    private val schemeRegex = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://")
    private val looksLikeHost = Regex("^[\\w-]+(\\.[\\w-]+)+(:\\d+)?(/.*)?$")
    private val ipv4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?(/.*)?$")

    /**
     * Decide whether [input] is an address or a search phrase.
     *
     * "example.com/x" and "localhost:8080" load directly; "kucing lucu" and
     * anything with a space become a search on [engine].
     */
    fun toUrlOrSearch(
        input: String,
        engine: SearchEngine,
        safeSearch: Boolean = true,
    ): String {
        val text = input.trim()
        if (text.isEmpty()) return "about:blank"

        if (schemeRegex.containsMatchIn(text)) return text
        if (text.startsWith("about:") || text.startsWith("file:") || text.startsWith("data:")) return text

        val hasSpace = text.contains(' ')
        val hostLike = !hasSpace && (looksLikeHost.matches(text) || ipv4.matches(text) ||
            text.startsWith("localhost"))

        return if (hostLike) "https://$text" else engine.urlFor(text, safeSearch)
    }

    /** Short label for the address bar: the host, without "www.". */
    fun displayHost(url: String): String = runCatching {
        java.net.URI(url).host?.removePrefix("www.") ?: url
    }.getOrDefault(url)

    fun isSecure(url: String): Boolean = url.startsWith("https://")
}
