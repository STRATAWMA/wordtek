package com.wordtek.telegrab.explorer

import com.wordtek.telegrab.core.FileKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `ls -la` parsing for root mode.
 *
 * This is the part of root access that can be checked without a rooted device,
 * and it is also the part most likely to be wrong: names with spaces, symlinks,
 * and the header line all have to be handled.
 */
class LsParserTest {

    private fun parse(line: String) = LsParser.parse(line, "/system")

    @Test
    fun `a regular file is parsed with size and path`() {
        val entry = parse("-rw-r--r-- 1 root root 1234 2024-03-07 12:00 build.prop")
        requireNotNull(entry)
        assertEquals("build.prop", entry.name)
        assertEquals("/system/build.prop", entry.path)
        assertFalse(entry.isDirectory)
        assertEquals(1234L, entry.size)
    }

    @Test
    fun `a directory is flagged and reports no size`() {
        val entry = parse("drwxr-xr-x 24 root root 4096 2024-03-07 12:00 app")
        requireNotNull(entry)
        assertTrue(entry.isDirectory)
        assertEquals(0L, entry.size)
        assertEquals("resource/folder", entry.mimeType)
    }

    @Test
    fun `a symlink keeps the name and drops the target`() {
        val entry = parse("lrwxrwxrwx 1 root root 21 2024-03-07 12:00 etc -> /system/etc")
        requireNotNull(entry)
        assertEquals("etc", entry.name)
        assertEquals("/system/etc", entry.path)
    }

    @Test
    fun `a name containing spaces survives intact`() {
        val entry = parse("-rw-r--r-- 1 root root 10 2024-03-07 12:00 Foto Liburan 2024.jpg")
        requireNotNull(entry)
        assertEquals("Foto Liburan 2024.jpg", entry.name)
        assertEquals(FileKind.IMAGE, entry.kind)
    }

    @Test
    fun `the total header is skipped`() {
        assertNull(parse("total 1234"))
    }

    @Test
    fun `blank lines are skipped`() {
        assertNull(parse(""))
        assertNull(parse("   "))
    }

    @Test
    fun `dot and dot-dot are skipped`() {
        assertNull(parse("drwxr-xr-x 2 root root 4096 2024-03-07 12:00 ."))
        assertNull(parse("drwxr-xr-x 2 root root 4096 2024-03-07 12:00 .."))
    }

    @Test
    fun `garbage lines are rejected rather than guessed at`() {
        assertNull(parse("ls: /data: Permission denied"))
        assertNull(parse("not even close"))
        assertNull(parse("xrw-r--r-- 1 root root 10 2024-03-07 12:00 aneh.txt"))
    }

    @Test
    fun `a hidden file is marked hidden`() {
        val entry = parse("-rw-r--r-- 1 root root 0 2024-03-07 12:00 .nomedia")
        requireNotNull(entry)
        assertTrue(entry.isHidden)
    }

    @Test
    fun `the modification time is read`() {
        val entry = parse("-rw-r--r-- 1 root root 5 2024-03-07 12:00 a.txt")
        requireNotNull(entry)
        assertTrue("waktu harus terbaca", entry.lastModified > 0)
    }

    @Test
    fun `an unparseable date does not lose the entry`() {
        val entry = parse("-rw-r--r-- 1 root root 5 bukan-tanggal 99:99 a.txt")
        requireNotNull(entry)
        assertEquals("a.txt", entry.name)
        assertEquals(0L, entry.lastModified)
    }

    @Test
    fun `a trailing slash on the parent is not doubled`() {
        val entry = LsParser.parse("-rw-r--r-- 1 root root 5 2024-03-07 12:00 a.txt", "/")
        requireNotNull(entry)
        assertEquals("/a.txt", entry.path)
    }

    @Test
    fun `an selinux permission suffix is accepted`() {
        val entry = parse("-rw-r--r--+ 1 root root 5 2024-03-07 12:00 a.txt")
        requireNotNull(entry)
        assertEquals("a.txt", entry.name)
    }

    @Test
    fun `shell quoting escapes embedded quotes`() {
        assertEquals("'/sdcard/a b'", RootAccess.shellQuote("/sdcard/a b"))
        assertEquals("""'it'\''s'""", RootAccess.shellQuote("it's"))
    }
}
