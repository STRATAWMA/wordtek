package com.wordtek.telegrab.explorer

import android.util.Log
import com.wordtek.telegrab.core.FileKind
import com.wordtek.telegrab.core.mimeTypeOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Reads directories that normal app permissions cannot, by asking the device's
 * own superuser helper.
 *
 * This grants nothing by itself: it only works on a phone the owner has already
 * rooted, and the superuser manager still prompts before the first command.
 * On a stock phone [isAvailable] is false and every call returns null, so the
 * explorer simply falls back to what it could already see.
 */
object RootAccess {

    private const val TAG = "RootAccess"
    private const val TIMEOUT_SECONDS = 15L

    private val suCandidates = listOf(
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/su/bin/su",
        "/magisk/.core/bin/su",
        "/debug_ramdisk/su",
    )

    /** True when a superuser binary exists on this device. */
    fun isAvailable(): Boolean = suCandidates.any { File(it).exists() }

    /**
     * `ls -la` the given path through `su`.
     *
     * @return the entries, or null when root is unavailable or the command
     *   failed — the caller then keeps whatever it already had.
     */
    suspend fun list(path: String): List<ExplorerEntry>? = withContext(Dispatchers.IO) {
        val output = runCommand("ls -la ${shellQuote(path)}") ?: return@withContext null
        output.lineSequence()
            .mapNotNull { line -> LsParser.parse(line, path) }
            .toList()
    }

    /** Whether a superuser shell actually answers, which needs the user's consent. */
    suspend fun canElevate(): Boolean = withContext(Dispatchers.IO) {
        runCommand("id")?.contains("uid=0") == true
    }

    private fun runCommand(command: String): String? {
        if (!isAvailable()) return null
        return runCatching {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(false)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroy()
                return null
            }
            if (process.exitValue() == 0) output else null
        }.onFailure { Log.w(TAG, "perintah root gagal", it) }.getOrNull()
    }

    /** Wrap a path in single quotes for the shell, escaping any it contains. */
    fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}

/**
 * Parser for `ls -la` output, kept apart from the shell call so the fiddly part
 * can be tested without a rooted device.
 *
 * Expected shape (toybox, which is what Android ships):
 * ```
 * drwxr-xr-x  2 root root 4096 2024-03-07 12:00 nama folder
 * -rw-r--r--  1 root root  123 2024-03-07 12:00 berkas.txt
 * lrwxrwxrwx  1 root root   11 2024-03-07 12:00 tautan -> /target
 * ```
 */
object LsParser {

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    private val permissions = Regex("^[-dlbcps][-rwxSstT]{9}\\+?$")

    /** One output line to an entry, or null for headers and anything unparseable. */
    fun parse(line: String, parentPath: String): ExplorerEntry? {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("total ")) return null

        // perms links owner group size date time name...
        val parts = trimmed.split(Regex("\\s+"), limit = 8)
        if (parts.size < 8) return null
        if (!permissions.matches(parts[0])) return null

        val isDirectory = parts[0].startsWith('d')
        val isLink = parts[0].startsWith('l')
        val size = parts[4].toLongOrNull() ?: 0L

        // A symlink line carries "name -> target"; keep only the name.
        var name = parts[7]
        if (isLink) name = name.substringBefore(" -> ")
        if (name.isEmpty() || name == "." || name == "..") return null

        val modified = runCatching {
            dateFormat.parse("${parts[5]} ${parts[6]}")?.time ?: 0L
        }.getOrDefault(0L)

        return ExplorerEntry(
            name = name,
            path = if (parentPath.endsWith('/')) "$parentPath$name" else "$parentPath/$name",
            isDirectory = isDirectory,
            size = if (isDirectory) 0 else size,
            lastModified = modified,
            kind = if (isDirectory) FileKind.OTHER else FileKind.ofName(name),
            mimeType = if (isDirectory) "resource/folder" else mimeTypeOf(name),
            isHidden = name.startsWith("."),
        )
    }
}
