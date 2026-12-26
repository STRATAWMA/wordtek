package com.wordtek.telegrab.tdlib

/**
 * JNI entry points for TDLib's C JSON interface.
 *
 * Loading is deliberately lenient: the app ships without `libtdjson.so` (see
 * docs/TDLIB.md), and everything that does not touch Telegram — the file
 * explorer, the duplicate scanner — must keep working when the library is
 * absent. Callers check [available] first.
 */
object TdJsonBridge {

    private var loadFailure: String? = null

    val available: Boolean = runCatching { System.loadLibrary("tdjsonbridge") }
        .onFailure { loadFailure = it.message ?: it.javaClass.simpleName }
        .isSuccess

    /** Human-readable reason [available] is false, or null when it is true. */
    val loadError: String?
        get() = loadFailure

    external fun nativeCreateClientId(): Int

    external fun nativeSend(clientId: Int, request: ByteArray)

    external fun nativeReceive(timeout: Double): ByteArray?

    external fun nativeExecute(request: ByteArray): ByteArray?
}
