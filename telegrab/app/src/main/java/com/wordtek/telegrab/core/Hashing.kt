package com.wordtek.telegrab.core

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

/**
 * Content hashing for the duplicate finder and the "sudah pernah diunduh" check.
 *
 * Hashing a 2 GB video is slow, so comparison is staged: files are first grouped
 * by size (free), then by a cheap signature over the head and tail of the file,
 * and only the survivors get a full digest. On a typical gallery that turns an
 * O(n) full read into a full read of just the handful of real candidates.
 */
object Hashing {

    const val SIGNATURE_CHUNK = 64 * 1024

    /** Full SHA-256 of the file's bytes, lowercase hex. */
    @Throws(IOException::class)
    fun sha256(file: File, onProgress: ((Long) -> Unit)? = null): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var read = 0L
        file.inputStream().buffered().use { input ->
            while (true) {
                val n = input.read(buffer)
                if (n <= 0) break
                digest.update(buffer, 0, n)
                read += n
                onProgress?.invoke(read)
            }
        }
        return digest.digest().toHex()
    }

    @Throws(IOException::class)
    fun sha256(stream: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        stream.use { input ->
            while (true) {
                val n = input.read(buffer)
                if (n <= 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().toHex()
    }

    /**
     * Cheap fingerprint: size plus a digest of the first and last
     * [SIGNATURE_CHUNK] bytes.
     *
     * Two files with different signatures cannot be identical, so this is only
     * ever used to *rule out* candidates, never to declare a match.
     */
    @Throws(IOException::class)
    fun partialSignature(file: File, chunk: Int = SIGNATURE_CHUNK): String {
        val length = file.length()
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(length.toString().toByteArray())

        file.inputStream().use { input ->
            val head = ByteArray(minOf(chunk.toLong(), length).toInt())
            input.readFully(head)
            digest.update(head)
        }

        if (length > chunk * 2L) {
            java.io.RandomAccessFile(file, "r").use { raf ->
                raf.seek(length - chunk)
                val tail = ByteArray(chunk)
                raf.readFully(tail)
                digest.update(tail)
            }
        }
        return digest.digest().toHex()
    }

    private fun InputStream.readFully(target: ByteArray) {
        var offset = 0
        while (offset < target.size) {
            val n = read(target, offset, target.size - offset)
            if (n <= 0) break
            offset += n
        }
    }

    private fun ByteArray.toHex(): String {
        val out = StringBuilder(size * 2)
        for (b in this) {
            val v = b.toInt() and 0xFF
            out.append(HEX[v ushr 4]).append(HEX[v and 0x0F])
        }
        return out.toString()
    }

    private const val HEX = "0123456789abcdef"
}
