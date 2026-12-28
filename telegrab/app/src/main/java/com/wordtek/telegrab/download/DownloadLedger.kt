package com.wordtek.telegrab.download

import android.util.Log
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Remembers what has already been downloaded, so a repeat run over the same chat
 * does not fetch the same bytes twice.
 *
 * Two keys are tracked:
 *  * `remote unique id` — Telegram's own stable id for a file. Cheap, and known
 *    *before* downloading, so it is what actually saves bandwidth.
 *  * `content hash` — computed after saving, which catches the same photo
 *    re-uploaded under a different id in a different chat.
 */
class DownloadLedger(private val storeFile: File) {

    @Serializable
    private data class Snapshot(
        val byUniqueId: MutableMap<String, String> = mutableMapOf(),
        val byHash: MutableMap<String, String> = mutableMapOf(),
    )

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }
    private val lock = Any()
    private var snapshot: Snapshot = load()
    private var dirty = false

    private fun load(): Snapshot = runCatching {
        if (!storeFile.exists()) return@runCatching Snapshot()
        json.decodeFromString(Snapshot.serializer(), storeFile.readText())
    }.getOrElse {
        Log.w(TAG, "catatan unduhan rusak, memulai dari kosong", it)
        Snapshot()
    }

    /** Path a file with this Telegram id was saved to, or null. */
    fun pathForUniqueId(uniqueId: String): String? = synchronized(lock) {
        if (uniqueId.isBlank()) null else snapshot.byUniqueId[uniqueId]
    }

    /** Path a file with this content hash was saved to, or null. */
    fun pathForHash(hash: String): String? = synchronized(lock) {
        snapshot.byHash[hash]
    }

    fun recordUniqueId(uniqueId: String, path: String) {
        if (uniqueId.isBlank()) return
        synchronized(lock) {
            snapshot.byUniqueId[uniqueId] = path
            dirty = true
        }
    }

    fun recordHash(hash: String, path: String) {
        synchronized(lock) {
            snapshot.byHash[hash] = path
            dirty = true
        }
    }

    /** Drop entries whose file no longer exists, so deletions free up the skip. */
    fun forget(path: String) {
        synchronized(lock) {
            snapshot.byUniqueId.entries.removeAll { it.value == path }
            snapshot.byHash.entries.removeAll { it.value == path }
            dirty = true
        }
    }

    fun clear() {
        synchronized(lock) {
            snapshot = Snapshot()
            dirty = true
        }
        flush()
    }

    val size: Int get() = synchronized(lock) { snapshot.byUniqueId.size }

    fun flush() {
        val text = synchronized(lock) {
            if (!dirty) return
            dirty = false
            json.encodeToString(Snapshot.serializer(), snapshot)
        }
        runCatching {
            storeFile.parentFile?.mkdirs()
            // Write through a temp file so a kill mid-write cannot truncate the ledger.
            val tmp = File(storeFile.parentFile, storeFile.name + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(storeFile)) {
                storeFile.writeText(text)
                tmp.delete()
            }
        }.onFailure { Log.w(TAG, "gagal menyimpan catatan unduhan", it) }
    }

    private companion object {
        const val TAG = "DownloadLedger"
    }
}
