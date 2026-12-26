package com.wordtek.telegrab.explorer

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.wordtek.telegrab.core.mimeTypeOf
import com.wordtek.telegrab.core.sanitizeFileName
import com.wordtek.telegrab.core.withDuplicateSuffix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Rename, delete, copy, move and share, as batch operations over paths. */
object FileOps {

    suspend fun delete(paths: List<String>): OperationResult = withContext(Dispatchers.IO) {
        var ok = 0
        var bad = 0
        paths.forEach { path ->
            if (deleteRecursively(File(path))) ok++ else bad++
        }
        OperationResult(
            succeeded = ok,
            failed = bad,
            message = when {
                bad == 0 && ok == 1 -> "1 item dihapus"
                bad == 0 -> "$ok item dihapus"
                ok == 0 -> "Gagal menghapus $bad item"
                else -> "$ok dihapus, $bad gagal"
            },
        )
    }

    suspend fun rename(path: String, newName: String): OperationResult = withContext(Dispatchers.IO) {
        val source = File(path)
        val safe = sanitizeFileName(newName, source.name)
        if (safe.isBlank()) return@withContext OperationResult(0, 1, "Nama tidak boleh kosong")
        if (!source.exists()) return@withContext OperationResult(0, 1, "Item sudah tidak ada")

        val target = File(source.parentFile, safe)
        when {
            target.absolutePath == source.absolutePath ->
                OperationResult(1, 0, "Nama tidak berubah")
            target.exists() ->
                OperationResult(0, 1, "\"$safe\" sudah ada di folder ini")
            source.renameTo(target) ->
                OperationResult(1, 0, "Diubah menjadi \"$safe\"")
            else ->
                OperationResult(0, 1, "Gagal mengubah nama")
        }
    }

    suspend fun createDirectory(parent: String, name: String): OperationResult =
        withContext(Dispatchers.IO) {
            val safe = sanitizeFileName(name, "Folder baru")
            val target = File(parent, safe)
            when {
                target.exists() -> OperationResult(0, 1, "\"$safe\" sudah ada")
                target.mkdirs() -> OperationResult(1, 0, "Folder \"$safe\" dibuat")
                else -> OperationResult(0, 1, "Gagal membuat folder")
            }
        }

    /**
     * @param move true to move (rename, falling back to copy-then-delete when the
     *   destination is on another volume), false to copy.
     */
    suspend fun transfer(
        paths: List<String>,
        destinationDir: String,
        move: Boolean,
    ): OperationResult = withContext(Dispatchers.IO) {
        val destination = File(destinationDir)
        if (!destination.isDirectory) {
            return@withContext OperationResult(0, paths.size, "Folder tujuan tidak valid")
        }

        var ok = 0
        var bad = 0
        for (path in paths) {
            val source = File(path)
            when {
                !source.exists() -> bad++
                // Moving a folder into itself would recurse forever.
                source.isDirectory && destination.absolutePath.startsWith(source.absolutePath + File.separator) -> bad++
                else -> {
                    val target = uniqueTarget(destination, source.name)
                    val done = runCatching {
                        if (move && source.renameTo(target)) {
                            true
                        } else {
                            copyRecursively(source, target)
                            if (move) deleteRecursively(source) else true
                        }
                    }.getOrDefault(false)
                    if (done) ok++ else bad++
                }
            }
        }

        val verb = if (move) "dipindahkan" else "disalin"
        OperationResult(
            succeeded = ok,
            failed = bad,
            message = when {
                bad == 0 -> "$ok item $verb"
                ok == 0 -> "Gagal: $bad item tidak bisa $verb"
                else -> "$ok $verb, $bad gagal"
            },
        )
    }

    /** Build a share intent for one or more local files. */
    fun shareIntent(context: Context, paths: List<String>): Intent? {
        val uris = paths.mapNotNull { path ->
            runCatching { uriFor(context, File(path)) }.getOrNull()
        }
        if (uris.isEmpty()) return null

        val mime = paths.map { mimeTypeOf(File(it).name) }.distinct()
            .singleOrNull() ?: "*/*"

        return if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uris.first())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mime
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    /** Hand a file to another app, for the rare format the built-in viewer cannot show. */
    fun openWithIntent(context: Context, path: String): Intent? {
        val file = File(path)
        if (!file.exists()) return null
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uriFor(context, file), mimeTypeOf(file.name))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun uriFor(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    private fun uniqueTarget(dir: File, name: String): File {
        var candidate = File(dir, name)
        var index = 2
        while (candidate.exists() && index < 1000) {
            candidate = File(dir, withDuplicateSuffix(name, index++))
        }
        return candidate
    }

    private fun deleteRecursively(file: File): Boolean {
        if (!file.exists()) return false
        if (file.isDirectory) {
            file.listFiles()?.forEach { deleteRecursively(it) }
        }
        return file.delete()
    }

    @Throws(IOException::class)
    private fun copyRecursively(source: File, target: File) {
        if (source.isDirectory) {
            if (!target.exists() && !target.mkdirs()) {
                throw IOException("Gagal membuat ${target.absolutePath}")
            }
            source.listFiles()?.forEach { child ->
                copyRecursively(child, File(target, child.name))
            }
        } else {
            target.parentFile?.mkdirs()
            source.inputStream().use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            target.setLastModified(source.lastModified())
        }
    }
}
