package com.wordtek.telegrab.browser

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class Bookmark(
    val title: String,
    val url: String,
    val addedAt: Long = System.currentTimeMillis(),
)

@Serializable
data class HistoryEntry(
    val title: String,
    val url: String,
    val visitedAt: Long = System.currentTimeMillis(),
)

/**
 * Bookmarks and history for the browser tab.
 *
 * Deliberately a small JSON file rather than a database: the data is a few
 * hundred rows at most, it is read entirely on open, and keeping it out of Room
 * avoids pulling an annotation processor into the build.
 */
class BrowserStore(private val storeFile: File) {

    @Serializable
    private data class Snapshot(
        val bookmarks: List<Bookmark> = emptyList(),
        val history: List<HistoryEntry> = emptyList(),
    )

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }

    private val _bookmarks = MutableStateFlow<List<Bookmark>>(emptyList())
    val bookmarks: StateFlow<List<Bookmark>> = _bookmarks.asStateFlow()

    private val _history = MutableStateFlow<List<HistoryEntry>>(emptyList())
    val history: StateFlow<List<HistoryEntry>> = _history.asStateFlow()

    init {
        val snapshot = runCatching {
            if (storeFile.exists()) {
                json.decodeFromString(Snapshot.serializer(), storeFile.readText())
            } else {
                Snapshot()
            }
        }.getOrElse {
            Log.w(TAG, "data browser rusak, memulai dari kosong", it)
            Snapshot()
        }
        _bookmarks.value = snapshot.bookmarks
        _history.value = snapshot.history
    }

    fun isBookmarked(url: String): Boolean = _bookmarks.value.any { it.url == url }

    fun addBookmark(title: String, url: String) {
        if (url.isBlank() || isBookmarked(url)) return
        _bookmarks.value = listOf(Bookmark(title.ifBlank { url }, url)) + _bookmarks.value
        persist()
    }

    fun removeBookmark(url: String) {
        _bookmarks.value = _bookmarks.value.filterNot { it.url == url }
        persist()
    }

    fun toggleBookmark(title: String, url: String) {
        if (isBookmarked(url)) removeBookmark(url) else addBookmark(title, url)
    }

    /** Record a page visit, collapsing repeats of the same url. */
    fun recordVisit(title: String, url: String) {
        if (url.isBlank() || url.startsWith("about:")) return
        val entry = HistoryEntry(title.ifBlank { url }, url)
        _history.value = (listOf(entry) + _history.value.filterNot { it.url == url })
            .take(MAX_HISTORY)
        persist()
    }

    fun clearHistory() {
        _history.value = emptyList()
        persist()
    }

    fun removeHistory(url: String) {
        _history.value = _history.value.filterNot { it.url == url }
        persist()
    }

    /** Url suggestions for the address bar, drawn from bookmarks then history. */
    fun suggestions(prefix: String, limit: Int = 8): List<HistoryEntry> {
        if (prefix.isBlank()) return emptyList()
        val needle = prefix.trim().lowercase()
        val fromBookmarks = _bookmarks.value
            .filter { it.url.lowercase().contains(needle) || it.title.lowercase().contains(needle) }
            .map { HistoryEntry(it.title, it.url, it.addedAt) }
        val fromHistory = _history.value
            .filter { it.url.lowercase().contains(needle) || it.title.lowercase().contains(needle) }
        return (fromBookmarks + fromHistory).distinctBy { it.url }.take(limit)
    }

    private fun persist() {
        val text = json.encodeToString(
            Snapshot.serializer(),
            Snapshot(_bookmarks.value, _history.value),
        )
        runCatching {
            storeFile.parentFile?.mkdirs()
            val tmp = File(storeFile.parentFile, storeFile.name + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(storeFile)) {
                storeFile.writeText(text)
                tmp.delete()
            }
        }.onFailure { Log.w(TAG, "gagal menyimpan data browser", it) }
    }

    private companion object {
        const val TAG = "BrowserStore"
        const val MAX_HISTORY = 500
    }
}
