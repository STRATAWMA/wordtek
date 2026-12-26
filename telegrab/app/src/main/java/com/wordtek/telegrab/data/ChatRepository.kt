package com.wordtek.telegrab.data

import com.wordtek.telegrab.tdlib.TdException
import com.wordtek.telegrab.tdlib.TelegramClient
import com.wordtek.telegrab.tdlib.bool
import com.wordtek.telegrab.tdlib.int
import com.wordtek.telegrab.tdlib.long
import com.wordtek.telegrab.tdlib.longs
import com.wordtek.telegrab.tdlib.obj
import com.wordtek.telegrab.tdlib.objects
import com.wordtek.telegrab.tdlib.str
import com.wordtek.telegrab.tdlib.strOr
import com.wordtek.telegrab.tdlib.tdType
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Builds the chat picker's list.
 *
 * TDLib keeps chats in a lazily-loaded, server-ordered list: `loadChats` pulls
 * the next page from the server and `getChats` returns what is known locally, in
 * order. So the flow here is "page until the server says there is no more, then
 * read the whole local list".
 */
class ChatRepository(private val client: TelegramClient) {

    /**
     * @param onProgress called with the number of chats discovered so far, so
     *   the UI can show something during the paging phase.
     */
    suspend fun loadAllChats(onProgress: (Int) -> Unit = {}): List<ChatSummary> {
        loadChatPages(onProgress)

        val ids = client.send {
            put("@type", "getChats")
            putJsonObject("chat_list") { put("@type", "chatListMain") }
            put("limit", MAX_CHATS)
        }.longs("chat_ids")

        // Chat details are independent of each other; fetch them with a bounded
        // fan-out so a 500-chat account does not fire 500 requests at once.
        val gate = Semaphore(DETAIL_CONCURRENCY)
        return coroutineScope {
            ids.map { id ->
                async { gate.withPermit { runCatching { fetchChat(id) }.getOrNull() } }
            }.mapNotNull { it.await() }
        }.sortedWith(
            compareByDescending<ChatSummary> { it.isPinned }.thenByDescending { it.lastActivity }
        )
    }

    private suspend fun loadChatPages(onProgress: (Int) -> Unit) {
        var loaded = 0
        while (loaded < MAX_CHATS) {
            try {
                client.send {
                    put("@type", "loadChats")
                    putJsonObject("chat_list") { put("@type", "chatListMain") }
                    put("limit", PAGE_SIZE)
                }
            } catch (e: TdException) {
                // 404 is TDLib's way of saying "the list is fully loaded".
                if (e.code == 404) return
                throw e
            }
            loaded += PAGE_SIZE
            onProgress(loaded)
        }
    }

    private suspend fun fetchChat(chatId: Long): ChatSummary? {
        val chat = client.send {
            put("@type", "getChat")
            put("chat_id", chatId)
        }

        val typeObj = chat.obj("type")
        val category = categoryOf(typeObj)
        val position = chat.objects("positions").firstOrNull {
            it.obj("list")?.tdType == "chatListMain"
        }

        return ChatSummary(
            id = chatId,
            title = chat.strOr("title").ifBlank { "Tanpa nama" },
            category = category,
            photoFileId = chat.obj("photo")?.obj("small")?.int("id")?.takeIf { it != 0 },
            photoPath = chat.obj("photo")?.obj("small")?.obj("local")
                ?.takeIf { it.bool("is_downloading_completed") }?.str("path"),
            memberCount = memberCountOf(typeObj),
            unreadCount = chat.int("unread_count"),
            lastActivity = chat.obj("last_message")?.long("date") ?: 0L,
            isPinned = position?.bool("is_pinned") ?: false,
            canSaveContent = !chat.bool("has_protected_content"),
        )
    }

    private suspend fun categoryOf(type: JsonObject?): ChatCategory = when (type?.tdType) {
        "chatTypePrivate" -> if (isBot(type.long("user_id"))) ChatCategory.BOT else ChatCategory.PRIVATE
        "chatTypeBasicGroup" -> ChatCategory.GROUP
        "chatTypeSupergroup" ->
            if (type.bool("is_channel")) ChatCategory.CHANNEL else ChatCategory.GROUP
        "chatTypeSecret" -> ChatCategory.OTHER
        else -> ChatCategory.OTHER
    }

    private suspend fun isBot(userId: Long): Boolean {
        if (userId == 0L) return false
        val user = client.sendOrNull {
            put("@type", "getUser")
            put("user_id", userId)
        } ?: return false
        return user.obj("type")?.tdType == "userTypeBot"
    }

    private suspend fun memberCountOf(type: JsonObject?): Int = when (type?.tdType) {
        "chatTypeBasicGroup" -> client.sendOrNull {
            put("@type", "getBasicGroup")
            put("basic_group_id", type.long("basic_group_id"))
        }?.int("member_count") ?: 0

        "chatTypeSupergroup" -> client.sendOrNull {
            put("@type", "getSupergroup")
            put("supergroup_id", type.long("supergroup_id"))
        }?.int("member_count") ?: 0

        else -> 0
    }

    private companion object {
        const val PAGE_SIZE = 200
        const val MAX_CHATS = 2000
        const val DETAIL_CONCURRENCY = 8
    }
}
