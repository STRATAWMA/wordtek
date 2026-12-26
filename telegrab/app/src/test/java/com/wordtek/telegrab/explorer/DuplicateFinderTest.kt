package com.wordtek.telegrab.explorer

import com.wordtek.telegrab.core.FileKind
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.random.Random

class DuplicateFinderTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun entry(name: String, path: String, modified: Long, size: Long = 100) =
        ExplorerEntry(
            name = name,
            path = path,
            isDirectory = false,
            size = size,
            lastModified = modified,
            kind = FileKind.IMAGE,
            mimeType = "image/jpeg",
        )

    // ------------------------------------------------------- keep strategies

    private val group = DuplicateGroup(
        id = "hash",
        size = 1_000,
        entries = listOf(
            entry("b.jpg", "/storage/Download/sub/deep/b.jpg", modified = 300),
            entry("a.jpg", "/storage/Pictures/a.jpg", modified = 100),
            entry("c.jpg", "/storage/Download/c.jpg", modified = 200),
        ),
    )

    @Test
    fun `keeping the oldest deletes the rest`() {
        val toDelete = DuplicateFinder.suggestDeletions(listOf(group), KeepStrategy.OLDEST)
        assertEquals(2, toDelete.size)
        assertTrue(toDelete.none { it.name == "a.jpg" })
    }

    @Test
    fun `keeping the newest deletes the rest`() {
        val toDelete = DuplicateFinder.suggestDeletions(listOf(group), KeepStrategy.NEWEST)
        assertEquals(2, toDelete.size)
        assertTrue(toDelete.none { it.name == "b.jpg" })
    }

    @Test
    fun `keeping the shallowest prefers the shortest path`() {
        val toDelete = DuplicateFinder.suggestDeletions(listOf(group), KeepStrategy.SHALLOWEST)
        assertEquals(2, toDelete.size)
        assertTrue(toDelete.none { it.path == "/storage/Pictures/a.jpg" })
    }

    @Test
    fun `keeping the first name is alphabetical`() {
        val toDelete = DuplicateFinder.suggestDeletions(listOf(group), KeepStrategy.FIRST_NAME)
        assertTrue(toDelete.none { it.name == "a.jpg" })
    }

    @Test
    fun `every strategy always leaves one survivor per group`() {
        KeepStrategy.entries.forEach { strategy ->
            val toDelete = DuplicateFinder.suggestDeletions(listOf(group), strategy)
            assertEquals(
                "strategi $strategy harus menyisakan satu salinan",
                group.entries.size - 1,
                toDelete.size,
            )
        }
    }

    @Test
    fun `wasted bytes count every copy but one`() {
        assertEquals(2_000, group.wastedBytes)
        assertEquals(2_000, DuplicateFinder.reclaimableBytes(listOf(group)))
    }

    @Test
    fun `a group of one wastes nothing`() {
        val single = group.copy(entries = group.entries.take(1))
        assertEquals(0, single.wastedBytes)
    }

    // --------------------------------------------------------- the real scan

    @Test
    fun `scan finds identical content under different names`() = runTest {
        val root = folder.newFolder("galeri")
        val bytes = Random(42).nextBytes(50_000)
        java.io.File(root, "liburan.jpg").writeBytes(bytes)
        java.io.File(root, "IMG_0001.jpg").writeBytes(bytes)
        java.io.File(root, "lain.jpg").writeBytes(Random(43).nextBytes(50_000))

        val events = DuplicateFinder()
            .scan(listOf(root.absolutePath), DedupeCriteria(minSizeBytes = 0))
            .toList()

        val finished = events.filterIsInstance<DedupeEvent.Finished>().single()
        assertEquals(1, finished.groups.size)
        assertEquals(2, finished.groups.first().entries.size)
        assertTrue(
            finished.groups.first().entries.map { it.name }
                .containsAll(listOf("liburan.jpg", "IMG_0001.jpg"))
        )
    }

    @Test
    fun `scan reports nothing when every file differs`() = runTest {
        val root = folder.newFolder("unik")
        repeat(4) { index ->
            java.io.File(root, "f$index.jpg").writeBytes(Random(index).nextBytes(20_000))
        }

        val finished = DuplicateFinder()
            .scan(listOf(root.absolutePath), DedupeCriteria(minSizeBytes = 0))
            .toList()
            .filterIsInstance<DedupeEvent.Finished>()
            .single()

        assertTrue(finished.groups.isEmpty())
    }

    @Test
    fun `scan honours the minimum size`() = runTest {
        val root = folder.newFolder("kecil")
        val tiny = ByteArray(10) { 7 }
        java.io.File(root, "a.jpg").writeBytes(tiny)
        java.io.File(root, "b.jpg").writeBytes(tiny)

        val finished = DuplicateFinder()
            .scan(listOf(root.absolutePath), DedupeCriteria(minSizeBytes = 1024))
            .toList()
            .filterIsInstance<DedupeEvent.Finished>()
            .single()

        assertTrue("berkas di bawah batas harus diabaikan", finished.groups.isEmpty())
    }

    @Test
    fun `scan only looks at the kinds that were asked for`() = runTest {
        val root = folder.newFolder("campur")
        val bytes = Random(9).nextBytes(30_000)
        java.io.File(root, "a.pdf").writeBytes(bytes)
        java.io.File(root, "b.pdf").writeBytes(bytes)

        val onlyImages = DuplicateFinder()
            .scan(
                listOf(root.absolutePath),
                DedupeCriteria(kinds = setOf(FileKind.IMAGE), minSizeBytes = 0),
            )
            .toList()
            .filterIsInstance<DedupeEvent.Finished>()
            .single()
        assertTrue(onlyImages.groups.isEmpty())

        val withDocuments = DuplicateFinder()
            .scan(
                listOf(root.absolutePath),
                DedupeCriteria(kinds = setOf(FileKind.DOCUMENT), minSizeBytes = 0),
            )
            .toList()
            .filterIsInstance<DedupeEvent.Finished>()
            .single()
        assertEquals(1, withDocuments.groups.size)
    }

    @Test
    fun `scan descends into sub folders`() = runTest {
        val root = folder.newFolder("pohon")
        val nested = java.io.File(root, "2024/januari").apply { mkdirs() }
        val bytes = Random(13).nextBytes(40_000)
        java.io.File(root, "atas.jpg").writeBytes(bytes)
        java.io.File(nested, "bawah.jpg").writeBytes(bytes)

        val finished = DuplicateFinder()
            .scan(listOf(root.absolutePath), DedupeCriteria(minSizeBytes = 0))
            .toList()
            .filterIsInstance<DedupeEvent.Finished>()
            .single()

        assertEquals(1, finished.groups.size)
        assertEquals(2, finished.groups.first().entries.size)
    }
}
