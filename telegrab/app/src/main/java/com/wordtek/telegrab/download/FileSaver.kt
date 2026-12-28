package com.wordtek.telegrab.download

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.wordtek.telegrab.core.FileKind
import com.wordtek.telegrab.core.mimeTypeOf
import com.wordtek.telegrab.core.sanitizeFileName
import com.wordtek.telegrab.core.withDuplicateSuffix
import com.wordtek.telegrab.data.FolderLayout
import com.wordtek.telegrab.data.MediaItem
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Where a saved file ended up. */
data class SavedFile(
    /** Human-readable location shown in the UI. */
    val displayPath: String,
    /** Set when the file lives on the real filesystem and can be hashed/opened directly. */
    val file: File?,
    /** Set when the file is only reachable through a content uri. */
    val uri: Uri?,
    val bytes: Long,
)

/**
 * Writes downloaded files out to wherever the user chose to keep them.
 *
 * Android has three different answers to "write a file the user can find",
 * depending on the release and on what the user granted, so all three live here
 * behind one call:
 *
 *  * a SAF document tree, when the user picked a folder;
 *  * `MediaStore.Downloads` on Android 10+, which needs no permission at all;
 *  * a plain `File` under the public Downloads folder, on Android 9 and older or
 *    when the user granted all-files access.
 */
class FileSaver(private val context: Context) {

    /** Sub-folders the file should land in, derived from the chosen layout. */
    fun relativeDirsFor(item: MediaItem, layout: FolderLayout): List<String> =
        relativeDirs(item, layout)

    /**
     * Copy [source] to the user's download location.
     *
     * @param treeUri SAF tree the user picked, or "" to use the public folder.
     * @param allowMove true when [source] may be moved rather than copied, which
     *   avoids writing the same bytes twice for large videos.
     * @param hideFromGallery keep photos and videos out of gallery apps. This
     *   rules out the MediaStore route entirely — inserting there *is* what
     *   publishes a file — so the file goes to the filesystem next to a
     *   `.nomedia` marker, which is what stops the media scanner picking it up.
     */
    @Throws(IOException::class)
    fun save(
        source: File,
        relativeDirs: List<String>,
        fileName: String,
        mimeType: String,
        treeUri: String,
        allowMove: Boolean,
        hideFromGallery: Boolean = false,
    ): SavedFile {
        require(source.exists()) { "berkas sumber tidak ada: ${source.absolutePath}" }
        val safeName = sanitizeFileName(fileName, "telegram")
        val safeDirs = relativeDirs.map { sanitizeFileName(it, "folder") }.filter { it.isNotBlank() }

        return when {
            treeUri.isNotBlank() ->
                saveToTree(source, safeDirs, safeName, mimeType, Uri.parse(treeUri), hideFromGallery)

            canUseLegacyFiles() ->
                saveToLegacy(source, safeDirs, safeName, allowMove, hideFromGallery)

            // No filesystem access and hiding was asked for: the app's own
            // external folder is never scanned, so nothing reaches the gallery.
            // It shows up in the explorer under "Folder aplikasi".
            hideFromGallery -> saveToPrivate(source, safeDirs, safeName, allowMove)

            else -> saveToMediaStore(source, safeDirs, safeName, mimeType)
        }
    }

    /**
     * Drop a `.nomedia` marker so the media scanner skips this directory.
     *
     * Best effort: a file already indexed before the marker appeared stays
     * indexed until the scanner revisits it.
     */
    private fun ensureNoMedia(dir: File) {
        runCatching {
            val marker = File(dir, NOMEDIA)
            if (!marker.exists()) marker.createNewFile()
        }
    }

    /** Direct filesystem writes only work pre-Android 10, or with all-files access. */
    private fun canUseLegacyFiles(): Boolean = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> true
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> Environment.isExternalStorageManager()
        else -> false
    }

    // ------------------------------------------------------------------- SAF

    private fun saveToTree(
        source: File,
        dirs: List<String>,
        fileName: String,
        mimeType: String,
        tree: Uri,
        hideFromGallery: Boolean = false,
    ): SavedFile {
        val root = DocumentFile.fromTreeUri(context, tree)
            ?: throw IOException("Folder tujuan tidak bisa dibuka. Pilih ulang di Pengaturan.")

        var dir = root
        for (name in dirs) {
            dir = dir.findFile(name)?.takeIf { it.isDirectory }
                ?: dir.createDirectory(name)
                ?: throw IOException("Gagal membuat folder \"$name\"")
        }

        if (hideFromGallery && dir.findFile(NOMEDIA) == null) {
            dir.createFile("application/octet-stream", NOMEDIA)
        }

        val finalName = uniqueNameInTree(dir, fileName)
        val target = dir.createFile(mimeType.ifBlank { mimeTypeOf(finalName) }, finalName)
            ?: throw IOException("Gagal membuat berkas \"$finalName\"")

        val written = context.contentResolver.openOutputStream(target.uri)?.use { out ->
            source.inputStream().use { it.copyTo(out) }
        } ?: throw IOException("Gagal menulis ke \"$finalName\"")

        return SavedFile(
            displayPath = buildString {
                append(root.name ?: "Folder pilihan")
                dirs.forEach { append('/').append(it) }
                append('/').append(finalName)
            },
            file = null,
            uri = target.uri,
            bytes = written,
        )
    }

    private fun uniqueNameInTree(dir: DocumentFile, fileName: String): String {
        if (dir.findFile(fileName) == null) return fileName
        for (i in 2..999) {
            val candidate = withDuplicateSuffix(fileName, i)
            if (dir.findFile(candidate) == null) return candidate
        }
        return withDuplicateSuffix(fileName, System.currentTimeMillis().toInt())
    }

    // ------------------------------------------------------------- MediaStore

    private fun saveToMediaStore(
        source: File,
        dirs: List<String>,
        fileName: String,
        mimeType: String,
    ): SavedFile {
        val relativePath = (listOf(Environment.DIRECTORY_DOWNLOADS, APP_FOLDER) + dirs)
            .joinToString("/") + "/"

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType.ifBlank { mimeTypeOf(fileName) })
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = context.contentResolver.insert(collection, values)
            ?: throw IOException("Gagal mendaftarkan berkas ke penyimpanan")

        val written = try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                source.inputStream().use { it.copyTo(out) }
            } ?: throw IOException("Gagal membuka aliran tulis")
        } catch (e: Throwable) {
            runCatching { context.contentResolver.delete(uri, null, null) }
            throw e
        }

        context.contentResolver.update(
            uri,
            ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
            null,
            null,
        )

        return SavedFile(
            displayPath = relativePath + fileName,
            file = null,
            uri = uri,
            bytes = written,
        )
    }

    // ----------------------------------------------------------------- legacy

    private fun saveToLegacy(
        source: File,
        dirs: List<String>,
        fileName: String,
        allowMove: Boolean,
        hideFromGallery: Boolean = false,
    ): SavedFile {
        val base = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            APP_FOLDER,
        )
        val dir = dirs.fold(base) { acc, name -> File(acc, name) }
        if (!dir.exists() && !dir.mkdirs()) {
            throw IOException("Gagal membuat folder ${dir.absolutePath}")
        }
        if (hideFromGallery) {
            // Mark the app folder and the leaf, so a scan starting at either
            // level stops before it reaches the files.
            ensureNoMedia(base)
            ensureNoMedia(dir)
        }

        var target = File(dir, fileName)
        var index = 2
        while (target.exists() && index < 1000) {
            target = File(dir, withDuplicateSuffix(fileName, index++))
        }

        // A rename across the same mount is free; fall back to copying when the
        // TDLib cache sits on different storage.
        if (allowMove && source.renameTo(target)) {
            return SavedFile(target.absolutePath, target, null, target.length())
        }

        val written = FileOutputStream(target).use { out: OutputStream ->
            source.inputStream().use { it.copyTo(out) }
        }
        return SavedFile(target.absolutePath, target, null, written)
    }

    /**
     * Write into the app's own external folder.
     *
     * Android never media-scans this tree, so it is the one place that is
     * certain to stay out of the gallery when the user has granted no storage
     * permission at all.
     */
    private fun saveToPrivate(
        source: File,
        dirs: List<String>,
        fileName: String,
        allowMove: Boolean,
    ): SavedFile {
        val base = File(context.getExternalFilesDir(null) ?: context.filesDir, APP_FOLDER)
        val dir = dirs.fold(base) { acc, name -> File(acc, name) }
        if (!dir.exists() && !dir.mkdirs()) {
            throw IOException("Gagal membuat folder ${dir.absolutePath}")
        }
        ensureNoMedia(base)

        var target = File(dir, fileName)
        var index = 2
        while (target.exists() && index < 1000) {
            target = File(dir, withDuplicateSuffix(fileName, index++))
        }
        if (allowMove && source.renameTo(target)) {
            return SavedFile(target.absolutePath, target, null, target.length())
        }
        val written = FileOutputStream(target).use { out: OutputStream ->
            source.inputStream().use { it.copyTo(out) }
        }
        return SavedFile(target.absolutePath, target, null, written)
    }

    /** Default root used when no SAF folder is configured, for display only. */
    fun defaultRootLabel(): String =
        "${Environment.DIRECTORY_DOWNLOADS}/$APP_FOLDER"

    /** Best-effort local directory for the explorer's "Unduhan TeleGrab" shortcut. */
    fun legacyRoot(): File = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
        APP_FOLDER,
    )

    companion object {
        const val APP_FOLDER = "TeleGrab"
        const val NOMEDIA = ".nomedia"

        private val monthFormat = SimpleDateFormat("yyyy-MM", Locale.US)

        /**
         * Sub-folders a file should land in for a given layout.
         *
         * Static on purpose: it needs no Context, which keeps the layout rules —
         * including the path-traversal guard on chat titles — unit-testable on a
         * plain JVM.
         */
        fun relativeDirs(item: MediaItem, layout: FolderLayout): List<String> = when (layout) {
            FolderLayout.FLAT -> emptyList()
            FolderLayout.BY_CHAT -> listOf(sanitizeFileName(item.chatTitle, "chat"))
            FolderLayout.BY_TYPE -> listOf(item.kind.label)
            FolderLayout.BY_CHAT_AND_TYPE ->
                listOf(sanitizeFileName(item.chatTitle, "chat"), item.kind.label)
            FolderLayout.BY_DATE -> listOf(monthFormat.format(Date(item.date * 1000)))
        }

        /** Kinds that belong in the gallery rather than a documents folder. */
        val GALLERY_KINDS = setOf(FileKind.IMAGE, FileKind.VIDEO)
    }
}

/** Remove a file written by [FileSaver.save]; used when it turns out to be a duplicate. */
fun FileSaver.deleteSaved(context: Context, saved: SavedFile): Boolean = runCatching {
    when {
        saved.file != null -> saved.file.delete()
        saved.uri != null -> context.contentResolver.delete(saved.uri, null, null) > 0
        else -> false
    }
}.getOrDefault(false)
