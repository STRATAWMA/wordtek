package com.wordtek.telegrab.explorer

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

/**
 * The duplicate scan must not run on the thread that collects it.
 *
 * Regression: the flow had no `flowOn`, so a cold `flow { }` executed in the
 * collector's context. A ViewModel collects on the main thread, so the whole
 * directory walk and every SHA-256 ran there and the app froze for the length
 * of the scan.
 *
 * The test reproduces that shape: it collects on a single-threaded dispatcher
 * and keeps a heartbeat coroutine on that same thread. If the scan ran inline
 * the heartbeat would be starved; with the work on IO it keeps ticking.
 */
class DedupeThreadingTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun buildGallery(root: File, files: Int, sizeBytes: Int) {
        // Pairs of identical files, so the scan reaches the full-hash stage
        // rather than stopping at the cheap size comparison.
        repeat(files / 2) { index ->
            val bytes = Random(index).nextBytes(sizeBytes)
            File(root, "a$index.jpg").writeBytes(bytes)
            File(root, "b$index.jpg").writeBytes(bytes)
        }
    }

    @Test
    fun `scanning does not starve the collecting thread`() {
        val root = folder.newFolder("galeri")
        buildGallery(root, files = 120, sizeBytes = 256 * 1024)

        val executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "collector")
        }
        val collector: CoroutineDispatcher = executor.asCoroutineDispatcher()
        val heartbeats = AtomicInteger(0)

        try {
            runBlocking {
                withContext(collector) {
                    val pulse = launch {
                        while (isActive) {
                            heartbeats.incrementAndGet()
                            delay(2)
                        }
                    }

                    var finished: DedupeEvent.Finished? = null
                    DuplicateFinder()
                        .scan(listOf(root.absolutePath), DedupeCriteria(minSizeBytes = 0))
                        .collect { event ->
                            // Coroutine debug mode appends " @coroutine#n", so
                            // match the prefix rather than the whole name.
                            assertTrue(
                                "hasil harus sampai di thread pengumpul, bukan " +
                                    Thread.currentThread().name,
                                Thread.currentThread().name.startsWith("collector"),
                            )
                            if (event is DedupeEvent.Finished) finished = event
                        }

                    pulse.cancel()
                    assertEquals("60 pasang duplikat", 60, finished?.groups?.size)
                }
            }
        } finally {
            executor.shutdownNow()
        }

        assertTrue(
            "thread pengumpul tersumbat selama pemindaian (hanya ${heartbeats.get()} detak)",
            heartbeats.get() > 5,
        )
    }

    @Test
    fun `results still arrive in order and are correct`() = runBlocking {
        val root = folder.newFolder("urut")
        buildGallery(root, files = 8, sizeBytes = 64 * 1024)
        File(root, "sendirian.jpg").writeBytes(Random(999).nextBytes(64 * 1024))

        val events = mutableListOf<DedupeEvent>()
        DuplicateFinder()
            .scan(listOf(root.absolutePath), DedupeCriteria(minSizeBytes = 0))
            .collect { events += it }

        assertTrue("harus ada tahap pengumpulan", events.any { it is DedupeEvent.Collecting })
        assertTrue(
            "Finished harus jadi kejadian terakhir",
            events.last() is DedupeEvent.Finished,
        )
        assertEquals(4, (events.last() as DedupeEvent.Finished).groups.size)
    }
}
