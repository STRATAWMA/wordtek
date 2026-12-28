package com.wordtek.telegrab.explorer

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileOpsTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `rename moves the file to the new name`() = runTest {
        val file = folder.newFile("lama.txt").apply { writeText("isi") }
        val result = FileOps.rename(file.absolutePath, "baru.txt")

        assertTrue(result.isSuccess)
        assertFalse(file.exists())
        val renamed = File(folder.root, "baru.txt")
        assertTrue(renamed.exists())
        assertEquals("isi", renamed.readText())
    }

    @Test
    fun `rename refuses to overwrite an existing name`() = runTest {
        folder.newFile("ada.txt")
        val other = folder.newFile("lain.txt")

        val result = FileOps.rename(other.absolutePath, "ada.txt")

        assertFalse(result.isSuccess)
        assertTrue(other.exists())
    }

    @Test
    fun `rename sanitises a name with path separators`() = runTest {
        val file = folder.newFile("x.txt")
        FileOps.rename(file.absolutePath, "../evil.txt")

        // The file must stay inside its own directory.
        assertFalse(File(folder.root.parentFile, "evil.txt").exists())
        assertTrue(folder.root.listFiles().orEmpty().any { it.name.contains("evil") })
    }

    @Test
    fun `rename reports a missing file`() = runTest {
        val result = FileOps.rename(File(folder.root, "hantu.txt").absolutePath, "apa.txt")
        assertFalse(result.isSuccess)
    }

    @Test
    fun `delete removes files and whole folders`() = runTest {
        val file = folder.newFile("buang.txt")
        val dir = folder.newFolder("buangdir")
        File(dir, "dalam.txt").writeText("x")
        File(dir, "nested").mkdirs()
        File(dir, "nested/lebih-dalam.txt").writeText("y")

        val result = FileOps.delete(listOf(file.absolutePath, dir.absolutePath))

        assertEquals(2, result.succeeded)
        assertEquals(0, result.failed)
        assertFalse(file.exists())
        assertFalse(dir.exists())
    }

    @Test
    fun `delete counts what it could not remove`() = runTest {
        val result = FileOps.delete(listOf(File(folder.root, "tidak-ada").absolutePath))
        assertEquals(0, result.succeeded)
        assertEquals(1, result.failed)
    }

    @Test
    fun `create directory makes a new folder once`() = runTest {
        val first = FileOps.createDirectory(folder.root.absolutePath, "Foto Baru")
        assertTrue(first.isSuccess)
        assertTrue(File(folder.root, "Foto Baru").isDirectory)

        val again = FileOps.createDirectory(folder.root.absolutePath, "Foto Baru")
        assertFalse("folder yang sama tidak boleh dibuat dua kali", again.isSuccess)
    }

    @Test
    fun `copy leaves the source in place`() = runTest {
        val source = folder.newFile("asal.txt").apply { writeText("halo") }
        val destination = folder.newFolder("tujuan")

        val result = FileOps.transfer(listOf(source.absolutePath), destination.absolutePath, move = false)

        assertTrue(result.isSuccess)
        assertTrue(source.exists())
        assertEquals("halo", File(destination, "asal.txt").readText())
    }

    @Test
    fun `move removes the source`() = runTest {
        val source = folder.newFile("pindah.txt").apply { writeText("data") }
        val destination = folder.newFolder("kesini")

        val result = FileOps.transfer(listOf(source.absolutePath), destination.absolutePath, move = true)

        assertTrue(result.isSuccess)
        assertFalse(source.exists())
        assertEquals("data", File(destination, "pindah.txt").readText())
    }

    @Test
    fun `transfer into a name clash keeps both copies`() = runTest {
        val destination = folder.newFolder("bentrok")
        File(destination, "sama.txt").writeText("lama")
        val source = folder.newFile("sama.txt").apply { writeText("baru") }

        FileOps.transfer(listOf(source.absolutePath), destination.absolutePath, move = false)

        val names = destination.listFiles().orEmpty().map { it.name }.sorted()
        assertEquals(listOf("sama (2).txt", "sama.txt"), names)
    }

    @Test
    fun `copying a folder copies its whole tree`() = runTest {
        val tree = folder.newFolder("pohon")
        File(tree, "a/b").mkdirs()
        File(tree, "a/b/daun.txt").writeText("hijau")
        val destination = folder.newFolder("salinan")

        val result = FileOps.transfer(listOf(tree.absolutePath), destination.absolutePath, move = false)

        assertTrue(result.isSuccess)
        assertEquals("hijau", File(destination, "pohon/a/b/daun.txt").readText())
    }

    @Test
    fun `a folder cannot be moved inside itself`() = runTest {
        val outer = folder.newFolder("luar")
        val inner = File(outer, "dalam").apply { mkdirs() }

        val result = FileOps.transfer(listOf(outer.absolutePath), inner.absolutePath, move = true)

        assertEquals(0, result.succeeded)
        assertEquals(1, result.failed)
        assertTrue("folder asal harus tetap ada", outer.exists())
    }

    @Test
    fun `transfer rejects a destination that is not a folder`() = runTest {
        val source = folder.newFile("s.txt")
        val notADir = folder.newFile("bukan-folder.txt")

        val result = FileOps.transfer(listOf(source.absolutePath), notADir.absolutePath, move = false)

        assertFalse(result.isSuccess)
    }
}
