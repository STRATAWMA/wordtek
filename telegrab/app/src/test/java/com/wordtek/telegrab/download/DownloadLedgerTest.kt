package com.wordtek.telegrab.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DownloadLedgerTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun ledger(name: String = "ledger.json") =
        DownloadLedger(File(folder.root, name))

    @Test
    fun `an unknown id is not recorded`() {
        assertNull(ledger().pathForUniqueId("nope"))
    }

    @Test
    fun `a recorded id returns its path`() {
        val store = ledger()
        store.recordUniqueId("abc", "/Download/TeleGrab/a.jpg")
        assertEquals("/Download/TeleGrab/a.jpg", store.pathForUniqueId("abc"))
    }

    @Test
    fun `a blank id is ignored in both directions`() {
        val store = ledger()
        store.recordUniqueId("", "/x")
        assertNull(store.pathForUniqueId(""))
        assertEquals(0, store.size)
    }

    @Test
    fun `hashes are tracked separately from ids`() {
        val store = ledger()
        store.recordHash("deadbeef", "/Download/a.jpg")
        assertEquals("/Download/a.jpg", store.pathForHash("deadbeef"))
        assertNull(store.pathForUniqueId("deadbeef"))
    }

    @Test
    fun `records survive a flush and reload`() {
        val file = File(folder.root, "persist.json")
        DownloadLedger(file).apply {
            recordUniqueId("u1", "/a.jpg")
            recordHash("h1", "/a.jpg")
            flush()
        }
        val reloaded = DownloadLedger(file)
        assertEquals("/a.jpg", reloaded.pathForUniqueId("u1"))
        assertEquals("/a.jpg", reloaded.pathForHash("h1"))
    }

    @Test
    fun `forgetting a path clears both of its keys`() {
        val store = ledger()
        store.recordUniqueId("u", "/gone.jpg")
        store.recordHash("h", "/gone.jpg")
        store.forget("/gone.jpg")
        assertNull(store.pathForUniqueId("u"))
        assertNull(store.pathForHash("h"))
    }

    @Test
    fun `clear empties the ledger`() {
        val store = ledger()
        store.recordUniqueId("u", "/a")
        store.clear()
        assertEquals(0, store.size)
        assertNull(store.pathForUniqueId("u"))
    }

    @Test
    fun `a corrupt store file degrades to empty instead of throwing`() {
        val file = File(folder.root, "broken.json")
        file.writeText("{ this is not json")
        val store = DownloadLedger(file)
        assertEquals(0, store.size)
    }
}
