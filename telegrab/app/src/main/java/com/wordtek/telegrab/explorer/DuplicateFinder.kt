package com.wordtek.telegrab.explorer

import com.wordtek.telegrab.core.FileKind
import com.wordtek.telegrab.core.Hashing
import com.wordtek.telegrab.core.mimeTypeOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File

/** A set of files whose bytes are identical. */
data class DuplicateGroup(
    /** Content hash shared by every member. */
    val id: String,
    val size: Long,
    val entries: List<ExplorerEntry>,
) {
    /** Space that would be freed by keeping exactly one copy. */
    val wastedBytes: Long get() = size * (entries.size - 1).coerceAtLeast(0)
}

/** Which copy to keep when the user asks for "keep one, delete the rest". */
enum class KeepStrategy(val label: String) {
    OLDEST("Simpan yang paling lama"),
    NEWEST("Simpan yang paling baru"),
    SHALLOWEST("Simpan yang paling dekat ke folder utama"),
    FIRST_NAME("Simpan nama paling awal (A-Z)"),
}

data class DedupeCriteria(
    /** Empty means every kind. */
    val kinds: Set<FileKind> = setOf(FileKind.IMAGE, FileKind.VIDEO),
    val minSizeBytes: Long = 8 * 1024,
    val includeHidden: Boolean = false,
)

sealed interface DedupeEvent {
    data class Collecting(val filesSeen: Int, val currentDir: String) : DedupeEvent
    data class Comparing(val candidates: Int) : DedupeEvent
    data class Hashing(val done: Int, val total: Int) : DedupeEvent
    data class Finished(val groups: List<DuplicateGroup>) : DedupeEvent
    data class Failed(val message: String) : DedupeEvent
}

/**
 * Finds files with identical content, regardless of name.
 *
 * Reading every byte of every photo and video would be far too slow on a real
 * gallery, so candidates are narrowed in three stages, each cheaper than the one
 * after it:
 *
 *  1. **size** — free, and files of different length can never match;
 *  2. **partial signature** — head + tail of the file, so near-identical videos
 *     that differ only in the middle are still ruled out after ~128 KB;
 *  3. **full SHA-256** — only for what survives, which is normally a handful.
 */
class DuplicateFinder {

    /**
     * Walking the tree and hashing files is blocking, CPU-heavy work. Without
     * the [flowOn] below it runs in whatever context collects the flow — which
     * for a ViewModel is the main thread, and the app freezes for the whole
     * scan.
     */
    fun scan(roots: List<String>, criteria: DedupeCriteria): Flow<DedupeEvent> = flow {
        try {
            // Stage 0: walk the tree.
            val candidates = mutableListOf<File>()
            var seen = 0
            val queue = ArrayDeque(roots.map(::File).filter { it.isDirectory })
            val visitedDirs = HashSet<String>()

            while (queue.isNotEmpty()) {
                currentCoroutineContext().ensureActive()
                val dir = queue.removeFirst()
                if (!visitedDirs.add(dir.absolutePath)) continue
                if (!criteria.includeHidden && dir.name.startsWith(".")) continue

                val children = dir.listFiles().orEmpty()
                for (child in children) {
                    if (child.isDirectory) {
                        queue.addLast(child)
                        continue
                    }
                    seen++
                    if (accepts(child, criteria)) candidates += child
                }
                if (seen % 200 == 0 || queue.isEmpty()) {
                    emit(DedupeEvent.Collecting(seen, dir.absolutePath))
                }
            }

            // Stage 1: same length.
            val bySize = candidates.groupBy { it.length() }.filterValues { it.size > 1 }
            val afterSize = bySize.values.flatten()
            emit(DedupeEvent.Comparing(afterSize.size))
            if (afterSize.isEmpty()) {
                emit(DedupeEvent.Finished(emptyList()))
                return@flow
            }

            // Stage 2: same head and tail.
            val bySignature = mutableMapOf<String, MutableList<File>>()
            for (group in bySize.values) {
                for (file in group) {
                    currentCoroutineContext().ensureActive()
                    val signature = runCatching { Hashing.partialSignature(file) }.getOrNull()
                        ?: continue
                    bySignature.getOrPut(signature) { mutableListOf() } += file
                }
            }
            val afterSignature = bySignature.values.filter { it.size > 1 }
            val toHash = afterSignature.flatten()
            if (toHash.isEmpty()) {
                emit(DedupeEvent.Finished(emptyList()))
                return@flow
            }

            // Stage 3: full digest.
            val byHash = mutableMapOf<String, MutableList<File>>()
            var hashed = 0
            emit(DedupeEvent.Hashing(0, toHash.size))
            for (group in afterSignature) {
                for (file in group) {
                    currentCoroutineContext().ensureActive()
                    val hash = runCatching { Hashing.sha256(file) }.getOrNull()
                    hashed++
                    if (hash != null) {
                        byHash.getOrPut(hash) { mutableListOf() } += file
                    }
                    if (hashed % 5 == 0 || hashed == toHash.size) {
                        emit(DedupeEvent.Hashing(hashed, toHash.size))
                    }
                }
            }

            val groups = byHash
                .filterValues { it.size > 1 }
                .map { (hash, files) ->
                    DuplicateGroup(
                        id = hash,
                        size = files.first().length(),
                        entries = files.sortedBy { it.absolutePath }.map { it.toEntry() },
                    )
                }
                .sortedByDescending { it.wastedBytes }

            emit(DedupeEvent.Finished(groups))
        } catch (e: Throwable) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            emit(DedupeEvent.Failed(e.message ?: "Pemindaian gagal"))
        }
    }.flowOn(Dispatchers.IO)

    private fun accepts(file: File, criteria: DedupeCriteria): Boolean {
        if (!criteria.includeHidden && file.name.startsWith(".")) return false
        if (file.length() < criteria.minSizeBytes) return false
        if (criteria.kinds.isNotEmpty() && FileKind.ofName(file.name) !in criteria.kinds) return false
        return file.canRead()
    }

    private fun File.toEntry() = ExplorerEntry(
        name = name,
        path = absolutePath,
        isDirectory = false,
        size = length(),
        lastModified = lastModified(),
        kind = FileKind.ofName(name),
        mimeType = mimeTypeOf(name),
        isHidden = name.startsWith("."),
    )

    companion object {
        /**
         * Pick which copies to delete so that exactly one survives per group.
         *
         * Pure on purpose: the UI previews the selection before anything is
         * removed, and this is the part worth unit-testing.
         */
        fun suggestDeletions(
            groups: List<DuplicateGroup>,
            strategy: KeepStrategy,
        ): List<ExplorerEntry> = groups.flatMap { group ->
            val keeper = when (strategy) {
                KeepStrategy.OLDEST -> group.entries.minByOrNull { it.lastModified }
                KeepStrategy.NEWEST -> group.entries.maxByOrNull { it.lastModified }
                KeepStrategy.SHALLOWEST -> group.entries.minByOrNull { it.path.count { c -> c == '/' } }
                KeepStrategy.FIRST_NAME -> group.entries.minByOrNull { it.name.lowercase() }
            } ?: return@flatMap emptyList()
            group.entries.filter { it.path != keeper.path }
        }

        /** Total bytes [suggestDeletions] would free. */
        fun reclaimableBytes(groups: List<DuplicateGroup>): Long =
            groups.sumOf { it.wastedBytes }
    }
}
