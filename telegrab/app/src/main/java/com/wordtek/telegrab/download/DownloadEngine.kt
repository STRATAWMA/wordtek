package com.wordtek.telegrab.download

import android.content.Context
import android.util.Log
import com.wordtek.telegrab.core.Hashing
import com.wordtek.telegrab.data.AppSettings
import com.wordtek.telegrab.data.DownloadState
import com.wordtek.telegrab.data.DownloadTask
import com.wordtek.telegrab.data.MediaItem
import com.wordtek.telegrab.data.QueueStats
import com.wordtek.telegrab.data.SettingsRepository
import com.wordtek.telegrab.tdlib.TdException
import com.wordtek.telegrab.tdlib.TelegramClient
import com.wordtek.telegrab.tdlib.bool
import com.wordtek.telegrab.tdlib.int
import com.wordtek.telegrab.tdlib.long
import com.wordtek.telegrab.tdlib.obj
import com.wordtek.telegrab.tdlib.str
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.put
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * The download queue.
 *
 * TDLib downloads into its own cache directory, so each item is a two-step job:
 * ask TDLib for the bytes, then copy them out to wherever the user keeps their
 * files. Progress for step one arrives asynchronously through `updateFile`,
 * which is why file ids are mapped back to queue keys here.
 */
class DownloadEngine(
    private val context: Context,
    private val client: TelegramClient,
    private val saver: FileSaver,
    private val ledger: DownloadLedger,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
) {
    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    private val _stats = MutableStateFlow(QueueStats())
    val stats: StateFlow<QueueStats> = _stats.asStateFlow()

    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()

    /** file id -> queue key, so `updateFile` can be routed to the right row. */
    private val fileIdToKey = ConcurrentHashMap<Int, String>()

    /** Last progress sample per key, for the speed readout. */
    private val lastSample = ConcurrentHashMap<String, Pair<Long, Long>>()

    private var runner: Job? = null

    init {
        scope.launch {
            client.fileUpdates.collect { file ->
                val key = fileIdToKey[file.int("id")] ?: return@collect
                val local = file.obj("local")
                val downloaded = local?.long("downloaded_size") ?: 0L
                val total = file.long("size").takeIf { it > 0 } ?: file.long("expected_size")
                updateTask(key, forceStats = false) { task ->
                    val now = System.currentTimeMillis()
                    val (prevBytes, prevTime) = lastSample[key] ?: (0L to now)
                    val elapsed = now - prevTime
                    val speed = if (elapsed > 500) {
                        ((downloaded - prevBytes) * 1000 / elapsed).coerceAtLeast(0)
                    } else {
                        task.bytesPerSecond
                    }
                    if (elapsed > 500) lastSample[key] = downloaded to now
                    task.copy(
                        downloadedBytes = downloaded,
                        totalBytes = if (total > 0) total else task.totalBytes,
                        bytesPerSecond = speed,
                    )
                }
            }
        }
    }

    // ------------------------------------------------------------ queue edits

    /** Add items, ignoring anything already in the queue. */
    fun enqueue(items: List<MediaItem>) {
        if (items.isEmpty()) return
        _tasks.update { current ->
            val known = current.mapTo(HashSet()) { it.key }
            current + items.filter { known.add(it.key) }.map { DownloadTask(item = it) }
        }
        recomputeStats()
        ensureRunning()
    }

    fun pause() {
        _paused.value = true
        // Tell TDLib to stop the transfers that are in flight; they resume from
        // the same offset when the user presses play again.
        scope.launch {
            _tasks.value.filter { it.state == DownloadState.RUNNING }.forEach { task ->
                runCatching {
                    client.send(timeoutMs = 10_000) {
                        put("@type", "cancelDownloadFile")
                        put("file_id", task.item.fileId)
                        put("only_if_pending", false)
                    }
                }
                updateTask(task.key) { it.copy(state = DownloadState.PAUSED, bytesPerSecond = 0) }
            }
        }
    }

    fun resume() {
        _paused.value = false
        _tasks.update { list ->
            list.map { if (it.state == DownloadState.PAUSED) it.copy(state = DownloadState.QUEUED) else it }
        }
        ensureRunning()
    }

    fun cancelAll() {
        _paused.value = false
        runner?.cancel()
        runner = null
        val inFlight = _tasks.value.filter { it.state == DownloadState.RUNNING }
        scope.launch {
            inFlight.forEach { task ->
                runCatching {
                    client.send(timeoutMs = 10_000) {
                        put("@type", "cancelDownloadFile")
                        put("file_id", task.item.fileId)
                        put("only_if_pending", false)
                    }
                }
            }
        }
        _tasks.update { list ->
            list.map { if (it.isFinished) it else it.copy(state = DownloadState.CANCELLED, bytesPerSecond = 0) }
        }
        fileIdToKey.clear()
        _active.value = false
        recomputeStats()
    }

    fun remove(key: String) {
        _tasks.update { list -> list.filterNot { it.key == key } }
        recomputeStats()
    }

    fun clearFinished() {
        _tasks.update { list -> list.filterNot { it.isFinished } }
        recomputeStats()
    }

    fun retryFailed() {
        _tasks.update { list ->
            list.map {
                if (it.state == DownloadState.FAILED || it.state == DownloadState.CANCELLED) {
                    it.copy(state = DownloadState.QUEUED, error = null, downloadedBytes = 0)
                } else {
                    it
                }
            }
        }
        recomputeStats()
        ensureRunning()
    }

    // ----------------------------------------------------------------- runner

    private fun ensureRunning() {
        if (runner?.isActive == true) return
        runner = scope.launch { runQueue() }
    }

    private suspend fun runQueue() {
        _active.value = true
        try {
            val config = settings.current()
            val gate = Semaphore(config.concurrency)
            coroutineScope {
                while (isActive) {
                    if (_paused.value) {
                        delay(250)
                        continue
                    }
                    val next = claimNextQueued() ?: break
                    launch {
                        gate.withPermit {
                            if (_paused.value) {
                                updateTask(next.key) { it.copy(state = DownloadState.PAUSED) }
                            } else {
                                process(next, config)
                            }
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            if (t !is kotlinx.coroutines.CancellationException) {
                Log.e(TAG, "antrean berhenti tak terduga", t)
            }
        } finally {
            _active.value = false
            ledger.flush()
            recomputeStats()
        }
    }

    /** Atomically take the next queued task and mark it running. */
    private fun claimNextQueued(): DownloadTask? {
        var claimed: DownloadTask? = null
        _tasks.update { list ->
            val index = list.indexOfFirst { it.state == DownloadState.QUEUED }
            if (index < 0) return@update list
            val updated = list[index].copy(state = DownloadState.RUNNING)
            claimed = updated
            list.toMutableList().also { it[index] = updated }
        }
        claimed?.let { recomputeStats() }
        return claimed
    }

    private suspend fun process(task: DownloadTask, config: AppSettings) {
        val item = task.item
        try {
            rejectionReason(item, config)?.let { reason ->
                finish(task.key, DownloadState.SKIPPED, error = reason)
                return
            }

            // Cheapest possible skip: Telegram's own id says we already have it.
            ledger.pathForUniqueId(item.remoteUniqueId)?.let { previous ->
                finish(task.key, DownloadState.SKIPPED, savedPath = previous, error = "Sudah pernah diunduh")
                return
            }

            fileIdToKey[item.fileId] = task.key
            val localPath = item.localPath?.takeIf { File(it).exists() } ?: downloadToCache(item)
            val source = File(localPath)
            if (!source.exists()) {
                finish(task.key, DownloadState.FAILED, error = "Berkas tidak ditemukan setelah diunduh")
                return
            }

            // Identical content under a different Telegram id (forwards, reposts).
            var contentHash: String? = null
            if (config.skipDuplicates) {
                contentHash = runCatching { Hashing.sha256(source) }.getOrNull()
                val existing = contentHash?.let { ledger.pathForHash(it) }
                if (existing != null) {
                    releaseCache(item.fileId)
                    finish(
                        task.key,
                        DownloadState.SKIPPED,
                        savedPath = existing,
                        error = "Duplikat isi, sudah ada",
                    )
                    return
                }
            }

            val saved = saver.save(
                source = source,
                relativeDirs = saver.relativeDirsFor(item, config.folderLayout),
                fileName = item.fileName,
                mimeType = item.mimeType,
                treeUri = config.downloadTreeUri,
                // TDLib's cache copy is ours to consume once it is saved.
                allowMove = false,
                hideFromGallery = config.hideFromGallery,
            )

            ledger.recordUniqueId(item.remoteUniqueId, saved.displayPath)
            contentHash?.let { ledger.recordHash(it, saved.displayPath) }
            releaseCache(item.fileId)
            finish(task.key, DownloadState.DONE, savedPath = saved.displayPath)
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            val message = when (t) {
                is TdException -> t.retryAfterSeconds?.let { "Dibatasi Telegram, coba lagi ${it}s" } ?: t.message
                else -> t.message ?: t.javaClass.simpleName
            }
            Log.w(TAG, "gagal mengunduh ${item.fileName}", t)
            finish(task.key, DownloadState.FAILED, error = message)
        } finally {
            fileIdToKey.remove(item.fileId)
            lastSample.remove(task.key)
        }
    }

    /** Reasons an item must not be downloaded at all. */
    private fun rejectionReason(item: MediaItem, config: AppSettings): String? {
        if (config.respectSaveRestrictions && !item.canBeSaved) {
            return "Chat melarang penyimpanan konten"
        }
        if (config.maxFileSizeMb > 0 && item.size > config.maxFileSizeMb * 1024L * 1024L) {
            return "Lebih besar dari batas ${config.maxFileSizeMb} MB"
        }
        return null
    }

    /** Ask TDLib for the bytes and wait for it to finish; returns the cache path. */
    private suspend fun downloadToCache(item: MediaItem): String {
        val response = client.send(timeoutMs = null) {
            put("@type", "downloadFile")
            put("file_id", item.fileId)
            put("priority", DOWNLOAD_PRIORITY)
            put("offset", 0)
            put("limit", 0)
            // Returns only once the whole file is on disk, which is exactly the
            // signal this queue needs; progress still streams via updateFile.
            put("synchronous", true)
        }
        val local = response.obj("local")
        if (local?.bool("is_downloading_completed") != true) {
            throw TdException(-1, "Unduhan tidak selesai", "downloadFile")
        }
        return local.str("path").orEmpty()
    }

    /** Let TDLib drop its cached copy now that the file has been saved. */
    private suspend fun releaseCache(fileId: Int) {
        runCatching {
            client.send(timeoutMs = 15_000) {
                put("@type", "deleteFile")
                put("file_id", fileId)
            }
        }
    }

    private fun finish(
        key: String,
        state: DownloadState,
        savedPath: String? = null,
        error: String? = null,
    ) {
        updateTask(key) {
            it.copy(
                state = state,
                savedPath = savedPath,
                error = error,
                bytesPerSecond = 0,
                downloadedBytes = if (state == DownloadState.DONE) it.totalBytes else it.downloadedBytes,
            )
        }
    }

    private fun updateTask(
        key: String,
        forceStats: Boolean = true,
        transform: (DownloadTask) -> DownloadTask,
    ) {
        _tasks.update { list ->
            val index = list.indexOfFirst { it.key == key }
            if (index < 0) return@update list
            list.toMutableList().also { it[index] = transform(it[index]) }
        }
        recomputeStats(force = forceStats)
    }

    @Volatile
    private var lastStatsAt = 0L

    /**
     * @param force recompute even inside the coalescing window; used for state
     *   transitions, where an exact count matters more than the cost.
     */
    private fun recomputeStats(force: Boolean = true) {
        val now = System.currentTimeMillis()
        if (!force && now - lastStatsAt < STATS_INTERVAL_MS) return
        lastStatsAt = now
        val list = _tasks.value
        _stats.value = QueueStats(
            total = list.size,
            done = list.count { it.state == DownloadState.DONE },
            failed = list.count { it.state == DownloadState.FAILED },
            skipped = list.count { it.state == DownloadState.SKIPPED },
            running = list.count { it.state == DownloadState.RUNNING },
            downloadedBytes = list.sumOf {
                if (it.state == DownloadState.DONE) it.totalBytes else it.downloadedBytes
            },
            totalBytes = list.sumOf { it.totalBytes },
            bytesPerSecond = list.sumOf { it.bytesPerSecond },
        )
    }

    private companion object {
        const val TAG = "DownloadEngine"
        const val DOWNLOAD_PRIORITY = 16
        const val STATS_INTERVAL_MS = 300L
    }
}
