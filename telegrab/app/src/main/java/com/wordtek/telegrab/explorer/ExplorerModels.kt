package com.wordtek.telegrab.explorer

import com.wordtek.telegrab.core.FileKind

/** One row in the file list. */
data class ExplorerEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
    val kind: FileKind,
    val mimeType: String,
    /** Number of visible children, for directories only; -1 when not counted. */
    val childCount: Int = -1,
    val isHidden: Boolean = false,
) {
    val extension: String get() = if (isDirectory) "" else name.substringAfterLast('.', "")
}

/** A storage volume or a shortcut shown on the explorer's home screen. */
data class StorageRoot(
    val label: String,
    val path: String,
    val totalBytes: Long,
    val freeBytes: Long,
    val isRemovable: Boolean = false,
    val isShortcut: Boolean = false,
) {
    val usedBytes: Long get() = (totalBytes - freeBytes).coerceAtLeast(0)
    val usedFraction: Float
        get() = if (totalBytes <= 0) 0f else (usedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
}

enum class SortBy(val label: String) {
    NAME("Nama"),
    SIZE("Ukuran"),
    DATE("Tanggal"),
    TYPE("Tipe"),
}

data class ExplorerOptions(
    val sortBy: SortBy = SortBy.NAME,
    val ascending: Boolean = true,
    val showHidden: Boolean = false,
    /** Empty means "show every kind". */
    val kinds: Set<FileKind> = emptySet(),
    val query: String = "",
    val gridView: Boolean = false,
    /** Fall back to `su` for folders normal permissions cannot read. */
    val useRoot: Boolean = false,
)

/** Outcome of a batch file operation, reported as one snackbar line. */
data class OperationResult(
    val succeeded: Int,
    val failed: Int,
    val message: String,
) {
    val isSuccess: Boolean get() = failed == 0
}
