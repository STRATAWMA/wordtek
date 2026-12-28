package com.wordtek.telegrab.network

import kotlinx.serialization.Serializable

/** The proxy protocols TDLib can speak. */
enum class ProxyKind(val label: String) {
    MTPROTO("MTProto"),
    SOCKS5("SOCKS5"),
    HTTP("HTTP"),
}

/**
 * One proxy the user has added.
 *
 * Nothing is bundled with the app: every entry here is a server the user chose
 * and can see in full, which is the whole point — a proxy sees the traffic that
 * goes through it, so who runs it has to be the user's decision, not ours.
 */
@Serializable
data class ProxyConfig(
    val server: String,
    val port: Int,
    val kind: ProxyKind,
    /** MTProto only. */
    val secret: String = "",
    val username: String = "",
    val password: String = "",
    /** Round-trip time in milliseconds from the last test; -1 when untested. */
    val pingMillis: Int = -1,
    /** TDLib's id for this proxy once it has been registered. */
    val tdProxyId: Int = 0,
) {
    val id: String get() = "$kind://$server:$port"

    val displayName: String get() = "$server:$port"

    val isTested: Boolean get() = pingMillis >= 0

    /** Reachability summary for the list row. */
    val pingLabel: String
        get() = when {
            pingMillis < 0 -> "Belum diuji"
            pingMillis >= UNREACHABLE -> "Tidak terjangkau"
            else -> "$pingMillis ms"
        }

    companion object {
        /** Sentinel ping for a server that did not answer. */
        const val UNREACHABLE = Int.MAX_VALUE
    }
}
