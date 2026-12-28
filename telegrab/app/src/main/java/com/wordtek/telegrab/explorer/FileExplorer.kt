package com.wordtek.telegrab.explorer

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import com.wordtek.telegrab.core.FileKind
import com.wordtek.telegrab.core.mimeTypeOf
import com.wordtek.telegrab.download.FileSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Directory listing for the file-explorer tab.
 *
 * Everything here goes through `java.io.File`, which on Android 11+ means the
 * explorer can only see the whole card once the user grants all-files access.
 * [hasFullAccess] reports that, and the UI asks for it rather than silently
 * showing an almost-empty tree.
 */
class FileExplorer(private val context: Context) {

    private val downloadRoot: File by lazy { FileSaver(context).legacyRoot() }

    /** True when the app may read the shared storage tree in full. */
    fun hasFullAccess(): Boolean = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> Environment.isExternalStorageManager()
        else -> true
    }

    /** Volumes and handy shortcuts for the explorer's landing screen. */
    fun roots(): List<StorageRoot> {
        val result = mutableListOf<StorageRoot>()

        val primary: File? = Environment.getExternalStorageDirectory()
        if (primary != null && primary.exists()) {
            result += StorageRoot(
                label = "Penyimpanan internal",
                path = primary.absolutePath,
                totalBytes = totalBytes(primary),
                freeBytes = freeBytes(primary),
            )
        }

        // Removable volumes: the app-specific dirs are the only ones reachable
        // without extra grants, so walk up to the volume root from there.
        context.getExternalFilesDirs(null)
            .filterNotNull()
            .drop(1)
            .forEach { appDir ->
                val volume = appDir.absolutePath.substringBefore("/Android/data")
                val dir = File(volume)
                if (dir.exists() && result.none { it.path == dir.absolutePath }) {
                    result += StorageRoot(
                        label = "Kartu SD",
                        path = dir.absolutePath,
                        totalBytes = totalBytes(dir),
                        freeBytes = freeBytes(dir),
                        isRemovable = true,
                    )
                }
            }

        val shortcuts = listOf(
            "Unduhan TeleGrab" to downloadRoot,
            "Download" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "Kamera" to File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
                "Camera",
            ),
            "Pictures" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
            "Movies" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
            "Music" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
            "Documents" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
            // Android/media is NOT subject to the Android/data lockdown, and it
            // is where WhatsApp and similar apps keep their photos and videos.
            "Media aplikasi" to File(Environment.getExternalStorageDirectory(), "Android/media"),
        )
        shortcuts.forEach { (label, dir) ->
            if (dir.exists()) {
                result += StorageRoot(
                    label = label,
                    path = dir.absolutePath,
                    totalBytes = 0,
                    freeBytes = 0,
                    isShortcut = true,
                )
            }
        }

        // The whole filesystem. Most of it (/system, /proc, /sys, /vendor) is
        // world-readable without root; the parts that are not say so when opened.
        result += StorageRoot(
            label = "Root sistem (/)",
            path = "/",
            totalBytes = 0,
            freeBytes = 0,
            isShortcut = true,
        )

        // App-private storage always works, with no permission at all.
        context.getExternalFilesDir(null)?.let { dir ->
            result += StorageRoot(
                label = "Folder aplikasi",
                path = dir.absolutePath,
                totalBytes = 0,
                freeBytes = 0,
                isShortcut = true,
            )
        }

        return result
    }

    /**
     * True when Android itself forbids listing [path], whatever permission the
     * user granted.
     *
     * Since Android 11, `Android/data` and `Android/obb` are off limits to every
     * app except the one that owns the sub-folder — all-files access does not
     * lift it, and no file manager can work around it. Worth saying plainly
     * instead of showing an empty folder.
     */
    /** True when the folder exists but this app may not read it. */
    fun isUnreadable(path: String): Boolean {
        val dir = File(path)
        return dir.isDirectory && !dir.canRead()
    }

    /** Why [path] is refused, and therefore what would actually fix it. */
    fun accessRequirement(path: String): AccessRequirement = AccessPolicy.classify(
        path = path,
        sdkInt = Build.VERSION.SDK_INT,
        hasAllFilesAccess = hasFullAccess(),
        ownPackage = context.packageName,
        canRead = File(path).canRead(),
    )

    /** True when a superuser binary is present, so root mode is worth offering. */
    fun isRootAvailable(): Boolean = RootAccess.isAvailable()

    fun isBlockedByPlatform(path: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val normalized = path.trimEnd('/')
        val ownPackage = "/Android/data/${context.packageName}"
        if (normalized.contains(ownPackage)) return false
        return normalized.contains("/Android/data") || normalized.contains("/Android/obb")
    }

    /**
     * List [path], applying [options].
     *
     * When the directory cannot be read and [ExplorerOptions.useRoot] is on, the
     * listing is retried through `su`. Returns an empty list when neither works;
     * [isUnreadable] tells the caller which case that was.
     */
    suspend fun list(path: String, options: ExplorerOptions): List<ExplorerEntry> =
        withContext(Dispatchers.IO) {
            val dir = File(path)
            if (!dir.isDirectory) return@withContext emptyList()

            val raw: List<ExplorerEntry> = if (dir.canRead()) {
                dir.listFiles().orEmpty().map { it.toEntry(countChildren = false) }
            } else {
                if (!options.useRoot) return@withContext emptyList()
                RootAccess.list(path) ?: return@withContext emptyList()
            }

            raw.asSequence()
                .filter { entry -> options.showHidden || !entry.isHidden }
                .filter { entry -> matchesKind(entry, options.kinds) }
                .filter { entry -> matchesQuery(entry, options.query) }
                .toList()
                .sortedWith(comparatorFor(options))
        }

    /** Recursive search below [path]; capped so a huge tree cannot hang the UI. */
    suspend fun search(
        path: String,
        options: ExplorerOptions,
        limit: Int = 500,
    ): List<ExplorerEntry> = withContext(Dispatchers.IO) {
        if (options.query.isBlank()) return@withContext emptyList()
        val results = mutableListOf<ExplorerEntry>()
        val queue = ArrayDeque(listOf(File(path)))
        var visited = 0

        while (queue.isNotEmpty() && results.size < limit && visited < MAX_SEARCH_NODES) {
            val dir = queue.removeFirst()
            val children = dir.listFiles().orEmpty()
            for (child in children) {
                visited++
                val entry = child.toEntry(countChildren = false)
                if (!options.showHidden && entry.isHidden) continue
                if (child.isDirectory) {
                    queue.addLast(child)
                }
                if (matchesQuery(entry, options.query) && matchesKind(entry, options.kinds)) {
                    results += entry
                    if (results.size >= limit) break
                }
            }
        }
        results.sortedWith(comparatorFor(options))
    }

    /** Directory size, computed on demand because it needs a full walk. */
    suspend fun directorySize(path: String): Long = withContext(Dispatchers.IO) {
        var total = 0L
        val queue = ArrayDeque(listOf(File(path)))
        while (queue.isNotEmpty()) {
            val dir = queue.removeFirst()
            dir.listFiles().orEmpty().forEach { child ->
                if (child.isDirectory) queue.addLast(child) else total += child.length()
            }
        }
        total
    }

    fun entryFor(path: String): ExplorerEntry? {
        val file = File(path)
        return if (file.exists()) file.toEntry(countChildren = true) else null
    }

    /** Breadcrumb segments for [path], relative to the deepest known root. */
    fun breadcrumbs(path: String): List<Pair<String, String>> {
        val segments = path.trim('/').split('/').filter { it.isNotBlank() }
        val crumbs = mutableListOf<Pair<String, String>>()
        var accumulated = ""
        for (segment in segments) {
            accumulated += "/$segment"
            crumbs += segment to accumulated
        }
        return crumbs
    }

    private fun File.toEntry(countChildren: Boolean): ExplorerEntry {
        val directory = isDirectory
        return ExplorerEntry(
            name = name,
            path = absolutePath,
            isDirectory = directory,
            size = if (directory) 0 else length(),
            lastModified = lastModified(),
            kind = if (directory) FileKind.OTHER else FileKind.ofName(name),
            mimeType = if (directory) "resource/folder" else mimeTypeOf(name),
            childCount = if (directory && countChildren) list()?.size ?: -1 else -1,
            isHidden = name.startsWith("."),
        )
    }

    private fun matchesKind(entry: ExplorerEntry, kinds: Set<FileKind>): Boolean =
        kinds.isEmpty() || entry.isDirectory || entry.kind in kinds

    private fun matchesQuery(entry: ExplorerEntry, query: String): Boolean =
        query.isBlank() || entry.name.contains(query.trim(), ignoreCase = true)

    private fun comparatorFor(options: ExplorerOptions): Comparator<ExplorerEntry> {
        val base: Comparator<ExplorerEntry> = when (options.sortBy) {
            SortBy.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            SortBy.SIZE -> compareBy { it.size }
            SortBy.DATE -> compareBy { it.lastModified }
            SortBy.TYPE -> compareBy<ExplorerEntry> { it.kind.ordinal }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        }
        val directed = if (options.ascending) base else base.reversed()
        // Folders stay on top in both directions; that is what file managers do.
        return compareByDescending<ExplorerEntry> { it.isDirectory }.then(directed)
    }

    private fun totalBytes(dir: File): Long =
        runCatching { StatFs(dir.absolutePath).let { it.blockCountLong * it.blockSizeLong } }
            .getOrDefault(0L)

    private fun freeBytes(dir: File): Long =
        runCatching { StatFs(dir.absolutePath).let { it.availableBlocksLong * it.blockSizeLong } }
            .getOrDefault(0L)

    private companion object {
        const val MAX_SEARCH_NODES = 200_000
    }
}
