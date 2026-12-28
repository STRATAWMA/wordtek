package com.wordtek.telegrab.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FilesTest {

    @Test
    fun `extensions map to the right bucket`() {
        assertEquals(FileKind.IMAGE, FileKind.ofExtension("JPG"))
        assertEquals(FileKind.IMAGE, FileKind.ofExtension("heic"))
        assertEquals(FileKind.VIDEO, FileKind.ofExtension("mkv"))
        assertEquals(FileKind.AUDIO, FileKind.ofExtension("opus"))
        assertEquals(FileKind.DOCUMENT, FileKind.ofExtension("pdf"))
        assertEquals(FileKind.ARCHIVE, FileKind.ofExtension("7z"))
        assertEquals(FileKind.APP, FileKind.ofExtension("apk"))
        assertEquals(FileKind.OTHER, FileKind.ofExtension("qqq"))
    }

    @Test
    fun `kind is derived from the name including dotted names`() {
        assertEquals(FileKind.VIDEO, FileKind.ofName("liburan.bali.2024.mp4"))
        assertEquals(FileKind.OTHER, FileKind.ofName("README"))
    }

    @Test
    fun `mime types cover the common cases and fall back by bucket`() {
        assertEquals("image/jpeg", mimeTypeOf("foto.jpeg"))
        assertEquals("video/x-matroska", mimeTypeOf("film.mkv"))
        assertEquals("application/pdf", mimeTypeOf("surat.pdf"))
        assertEquals("application/octet-stream", mimeTypeOf("entah.qqq"))
    }

    @Test
    fun `sanitize strips path separators and control characters`() {
        assertEquals("a_b_c.jpg", sanitizeFileName("a/b\\c.jpg"))
        assertEquals("no_colon.txt", sanitizeFileName("no:colon.txt"))
        assertTrue(sanitizeFileName("   ").isNotBlank())
    }

    @Test
    fun `sanitize keeps the extension when shortening a very long name`() {
        val long = "x".repeat(400) + ".mp4"
        val result = sanitizeFileName(long)
        assertTrue("name should be shortened", result.length <= 125)
        assertTrue("extension should survive", result.endsWith(".mp4"))
    }

    @Test
    fun `sanitize never returns a name of only dots`() {
        assertEquals("file", sanitizeFileName("..."))
    }

    @Test
    fun `duplicate suffix goes before the extension`() {
        assertEquals("foto (2).jpg", withDuplicateSuffix("foto.jpg", 2))
        assertEquals("arsip (7)", withDuplicateSuffix("arsip", 7))
        assertEquals("a.b (3).c", withDuplicateSuffix("a.b.c", 3))
    }
}
