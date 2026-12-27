package com.wordtek.telegrab.tdlib

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Small accessor layer over TDLib's JSON objects.
 *
 * TDLib's schema has well over a thousand types; generating bindings for all of
 * them would dwarf this app. Only a couple of dozen fields are actually read, so
 * the objects are kept as [JsonObject] and poked at through these helpers, which
 * never throw on a missing or mistyped field.
 */

/** The `@type` discriminator, or "" when absent. */
val JsonObject.tdType: String
    get() = (this["@type"] as? JsonPrimitive)?.contentOrNull.orEmpty()

fun JsonObject.str(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

fun JsonObject.strOr(key: String, fallback: String = ""): String = str(key) ?: fallback

fun JsonObject.long(key: String, fallback: Long = 0L): Long =
    (this[key] as? JsonPrimitive)?.longOrNull ?: fallback

fun JsonObject.int(key: String, fallback: Int = 0): Int = long(key, fallback.toLong()).toInt()

fun JsonObject.double(key: String, fallback: Double = 0.0): Double =
    (this[key] as? JsonPrimitive)?.doubleOrNull ?: fallback

fun JsonObject.bool(key: String, fallback: Boolean = false): Boolean =
    (this[key] as? JsonPrimitive)?.booleanOrNull ?: fallback

fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

fun JsonObject.arr(key: String): JsonArray = this[key] as? JsonArray ?: JsonArray(emptyList())

fun JsonObject.objects(key: String): List<JsonObject> = arr(key).filterIsInstance<JsonObject>()

fun JsonObject.longs(key: String): List<Long> =
    arr(key).mapNotNull { (it as? JsonPrimitive)?.longOrNull }

fun JsonElement.asObject(): JsonObject? = this as? JsonObject

/**
 * An error returned by TDLib for a request.
 *
 * [message] stays exactly what TDLib said, because callers match on it.
 * The code and the originating request are folded into [toString] instead, so
 * they reach the log without disturbing that matching — overriding `message`
 * would otherwise hide them, since `Throwable.toString()` reads the override.
 */
class TdException(
    val code: Int,
    override val message: String,
    val request: String? = null,
) : Exception(message) {

    override fun toString(): String = buildString {
        append("TDLib ").append(code).append(": ").append(message)
        request?.let { append(" (").append(it).append(')') }
    }

    /** Session died or was logged out elsewhere; the UI has to re-authenticate. */
    val isUnauthorized: Boolean get() = code == 401

    /**
     * True when the request failed only because the work was already done.
     *
     * TDLib answers a second `setTdlibParameters` this way. It is not a real
     * failure: the client is configured, just not by this call.
     */
    val isAlreadyApplied: Boolean
        get() = message.contains("Unexpected setTdlibParameters", ignoreCase = true)

    /** TDLib asks the caller to wait N seconds before retrying. */
    val retryAfterSeconds: Int?
        get() = Regex("""Too Many Requests: retry after (\d+)""")
            .find(message)?.groupValues?.get(1)?.toIntOrNull()
}

/** Raised when the native TDLib library is not installed in the APK. */
class TdLibMissingException(reason: String?) : Exception(
    buildString {
        append("Library TDLib (libtdjson.so) belum terpasang di aplikasi ini.")
        if (!reason.isNullOrBlank()) append(" Detail: ").append(reason)
    }
)

/** Shorthand for the lambda that builds a TDLib request body. */
typealias JsonObjectBuilderScope = kotlinx.serialization.json.JsonObjectBuilder.() -> Unit
