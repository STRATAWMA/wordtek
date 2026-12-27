package com.wordtek.telegrab.data

import com.wordtek.telegrab.core.FileKind
import com.wordtek.telegrab.core.formatStamp
import com.wordtek.telegrab.core.mimeTypeOf
import com.wordtek.telegrab.core.sanitizeFileName
import com.wordtek.telegrab.tdlib.TdException
import com.wordtek.telegrab.tdlib.TelegramClient
import com.wordtek.telegrab.tdlib.bool
import com.wordtek.telegrab.tdlib.int
import com.wordtek.telegrab.tdlib.long
import com.wordtek.telegrab.tdlib.obj
import com.wordtek.telegrab.tdlib.objects
import com.wordtek.telegrab.tdlib.str
import com.wordtek.telegrab.tdlib.strOr
import com.wordtek.telegrab.tdlib.tdType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.put

/** Narrowing applied while scanning, mirroring the filter sheet in the UI. */
data class ScanCriteria(
    val filters: Set<MediaFilter> = MediaFilter.DEFAULTS,
    val minSizeBytes: Long = 0,
    /** 0 means no upper bound. */
    val maxSizeBytes: Long = 0,
    /** Unix seconds; 0 means no bound. */
    val fromDate: Long = 0,
    val untilDate: Long = 0,
    /** Free-text match against file name and caption. */
    val query: String = "",
) {
    fun accepts(item: MediaItem): Boolean {
        if (item.size < minSizeBytes) return false
        if (maxSizeBytes > 0 && item.size > maxSizeBytes) return false
        if (fromDate > 0 && item.date < fromDate) return false
        if (untilDate > 0 && item.date > untilDate) return false
        if (query.isNotBlank()) {
            val needle = query.trim().lowercase()
            val hit = item.fileName.lowercase().contains(needle) ||
                item.caption.lowercase().contains(needle)
            if (!hit) return false
        }
        return true
    }
}

/** What a running scan reports back to the UI. */
sealed interface ScanEvent {
    data class Started(val chatCount: Int) : ScanEvent
    data class ChatStarted(val chat: ChatSummary, val index: Int, val total: Int) : ScanEvent
    data class Found(val items: List<MediaItem>) : ScanEvent
    data class ChatSkipped(val chat: ChatSummary, val reason: String) : ScanEvent
    data class Throttled(val seconds: Int) : ScanEvent
    data class Failed(val chat: ChatSummary?, val message: String) : ScanEvent
    data class Completed(val found: Int) : ScanEvent
}

/**
 * Finds downloadable media inside chats.
 *
 * Telegram has no "list every file in this chat" call, so the scan runs one
 * paged `searchChatMessages` per media type per chat. Results stream out as they
 * arrive, because a busy group can hold tens of thousands of messages and the
 * user should be able to start downloading before the sweep finishes.
 */
class MediaRepository(private val client: TelegramClient) {

    /**
     * Parsing message pages is CPU work and runs in the collector's context by
     * default, so it is pinned to IO the same way the duplicate scan is.
     */
    fun scan(chats: List<ChatSummary>, criteria: ScanCriteria): Flow<ScanEvent> = flow {
        emit(ScanEvent.Started(chats.size))
        val seen = HashSet<String>()
        var found = 0

        chats.forEachIndexed { index, chat ->
            emit(ScanEvent.ChatStarted(chat, index + 1, chats.size))

            if (!chat.canSaveContent) {
                emit(ScanEvent.ChatSkipped(chat, "Chat ini melarang penyimpanan konten"))
                return@forEachIndexed
            }

            for (filter in criteria.filters) {
                try {
                    found += scanOneFilter(chat, filter, criteria, seen) { batch ->
                        emit(ScanEvent.Found(batch))
                    }
                } catch (e: TdException) {
                    val wait = e.retryAfterSeconds
                    if (wait != null) {
                        emit(ScanEvent.Throttled(wait))
                        delay(wait * 1000L)
                    } else {
                        emit(ScanEvent.Failed(chat, e.message))
                    }
                }
            }
        }
        emit(ScanEvent.Completed(found))
    }.flowOn(Dispatchers.IO)

    /**
     * Page through one media type in one chat.
     *
     * @param seen remote unique ids already reported, so the same file forwarded
     *   many times is offered once.
     * @return how many new items were emitted.
     */
    private suspend inline fun scanOneFilter(
        chat: ChatSummary,
        filter: MediaFilter,
        criteria: ScanCriteria,
        seen: MutableSet<String>,
        emitBatch: (List<MediaItem>) -> Unit,
    ): Int {
        var fromMessageId = 0L
        var total = 0
        var guard = 0

        while (guard++ < MAX_PAGES) {
            val response = client.send(timeoutMs = 90_000) {
                put("@type", "searchChatMessages")
                put("chat_id", chat.id)
                put("query", "")
                put("from_message_id", fromMessageId)
                put("offset", 0)
                put("limit", PAGE_SIZE)
                put("filter", kotlinx.serialization.json.buildJsonObject {
                    put("@type", filter.tdFilter)
                })
            }

            val messages = response.objects("messages")
            if (messages.isEmpty()) break

            val batch = messages.mapNotNull { message ->
                MediaExtractor.extract(message, chat, filter)
            }.filter { item ->
                criteria.accepts(item) && seen.add(item.remoteUniqueId.ifBlank { item.key })
            }

            if (batch.isNotEmpty()) {
                total += batch.size
                emitBatch(batch)
            }

            fromMessageId = messages.last().long("id")
            if (fromMessageId == 0L) break

            // Stay well under Telegram's rate limits on long sweeps.
            delay(PAGE_DELAY_MS)
        }
        return total
    }

    private companion object {
        const val PAGE_SIZE = 100
        const val MAX_PAGES = 1000
        const val PAGE_DELAY_MS = 120L
    }
}
