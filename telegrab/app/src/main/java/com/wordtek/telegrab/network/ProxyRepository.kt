package com.wordtek.telegrab.network

import com.wordtek.telegrab.tdlib.TdException
import com.wordtek.telegrab.tdlib.TelegramClient
import com.wordtek.telegrab.tdlib.bool
import com.wordtek.telegrab.tdlib.double
import com.wordtek.telegrab.tdlib.int
import com.wordtek.telegrab.tdlib.obj
import com.wordtek.telegrab.tdlib.objects
import com.wordtek.telegrab.tdlib.strOr
import com.wordtek.telegrab.tdlib.tdType
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The user's proxy list, stored by TDLib itself.
 *
 * TDLib already persists proxies in its own database and knows how to measure
 * them, so this keeps no parallel copy: it reads from TDLib and writes back.
 * Nothing is pre-populated — a proxy sees the traffic that passes through it,
 * so every entry is one the user added and can inspect.
 */
class ProxyRepository(private val client: TelegramClient) {

    private val _proxies = MutableStateFlow<List<ProxyConfig>>(emptyList())
    val proxies: StateFlow<List<ProxyConfig>> = _proxies.asStateFlow()

    private val _activeId = MutableStateFlow(0)
    val activeId: StateFlow<Int> = _activeId.asStateFlow()

    suspend fun refresh() {
        val response = client.sendOrNull { put("@type", "getProxies") } ?: return
        val parsed = response.objects("proxies").mapNotNull(::toConfig)
        // Keep ping results from this session; TDLib does not store them.
        val previous = _proxies.value.associateBy { it.tdProxyId }
        _proxies.value = parsed.map { fresh ->
            previous[fresh.tdProxyId]?.let { fresh.copy(pingMillis = it.pingMillis) } ?: fresh
        }
        _activeId.value = response.objects("proxies")
            .firstOrNull { it.bool("is_enabled") }?.int("id") ?: 0
    }

    /** Register a proxy with TDLib without switching to it. */
    suspend fun add(config: ProxyConfig): Result<ProxyConfig> = runCatching {
        val response = client.send {
            put("@type", "addProxy")
            put("server", config.server)
            put("port", config.port)
            put("enable", false)
            put("type", typeOf(config))
        }
        toConfig(response) ?: throw TdException(-1, "Jawaban proxy tidak dikenali", "addProxy")
    }.onSuccess { refresh() }

    suspend fun remove(proxyId: Int) {
        client.sendOrNull {
            put("@type", "removeProxy")
            put("proxy_id", proxyId)
        }
        refresh()
    }

    suspend fun enable(proxyId: Int) {
        client.sendOrNull {
            put("@type", "enableProxy")
            put("proxy_id", proxyId)
        }
        refresh()
    }

    suspend fun disable() {
        client.sendOrNull { put("@type", "disableProxy") }
        refresh()
    }

    /**
     * Measure every proxy and return them fastest first.
     *
     * TDLib's pingProxy opens a real connection, so a server that is blocked or
     * dead reports as unreachable rather than simply slow. The pings run
     * concurrently; one dead server should not hold up the rest.
     */
    suspend fun pingAll(): List<ProxyConfig> {
        val current = _proxies.value
        if (current.isEmpty()) return emptyList()

        val measured = coroutineScope {
            current.map { proxy ->
                async { proxy.copy(pingMillis = ping(proxy.tdProxyId)) }
            }.map { it.await() }
        }
        _proxies.value = measured.sortedBy { it.pingMillis }
        return _proxies.value
    }

    /** Ping one proxy, in milliseconds, or [ProxyConfig.UNREACHABLE]. */
    private suspend fun ping(proxyId: Int): Int {
        val response = client.sendOrNull(timeoutMs = PING_TIMEOUT_MS) {
            put("@type", "pingProxy")
            put("proxy_id", proxyId)
        } ?: return ProxyConfig.UNREACHABLE
        val seconds = response.double("seconds", -1.0)
        return if (seconds < 0) ProxyConfig.UNREACHABLE else (seconds * 1000).toInt()
    }

    /**
     * Measure everything, then switch to whichever answered quickest.
     *
     * @return the chosen proxy, or null when none of them answered.
     */
    suspend fun enableFastest(): ProxyConfig? {
        val ranked = pingAll()
        val best = ranked.firstOrNull { it.pingMillis < ProxyConfig.UNREACHABLE } ?: return null
        enable(best.tdProxyId)
        return best
    }

    private fun typeOf(config: ProxyConfig): JsonObject = buildJsonObject {
        when (config.kind) {
            ProxyKind.MTPROTO -> {
                put("@type", "proxyTypeMtproto")
                put("secret", config.secret)
            }
            ProxyKind.SOCKS5 -> {
                put("@type", "proxyTypeSocks5")
                put("username", config.username)
                put("password", config.password)
            }
            ProxyKind.HTTP -> {
                put("@type", "proxyTypeHttp")
                put("username", config.username)
                put("password", config.password)
                put("http_only", false)
            }
        }
    }

    private fun toConfig(proxy: JsonObject): ProxyConfig? {
        if (proxy.tdType != "proxy") return null
        val type = proxy.obj("type") ?: return null
        val kind = when (type.tdType) {
            "proxyTypeMtproto" -> ProxyKind.MTPROTO
            "proxyTypeSocks5" -> ProxyKind.SOCKS5
            "proxyTypeHttp" -> ProxyKind.HTTP
            else -> return null
        }
        return ProxyConfig(
            server = proxy.strOr("server"),
            port = proxy.int("port"),
            kind = kind,
            secret = type.strOr("secret"),
            username = type.strOr("username"),
            password = type.strOr("password"),
            tdProxyId = proxy.int("id"),
        )
    }

    private companion object {
        const val PING_TIMEOUT_MS = 15_000L
    }
}
