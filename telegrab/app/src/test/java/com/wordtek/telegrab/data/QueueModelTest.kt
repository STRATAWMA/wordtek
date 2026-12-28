package com.wordtek.telegrab.data

import com.wordtek.telegrab.core.FileKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueModelTest {

    private fun item(size: Long = 1_000, id: Int = 1) = MediaItem(
        chatId = 7,
        chatTitle = "Chat",
        messageId = 42,
        fileId = id,
        remoteUniqueId = "u$id",
        filter = MediaFilter.VIDEO,
        kind = FileKind.VIDEO,
        fileName = "a.mp4",
        mimeType = "video/mp4",
        size = size,
        date = 0,
        caption = "",
        durationSeconds = 0,
        width = 0,
        height = 0,
        thumbnailFileId = null,
        canBeSaved = true,
        localPath = null,
    )

    @Test
    fun `task key identifies chat message and file`() {
        assertEquals("7:42:1", DownloadTask(item()).key)
    }

    @Test
    fun `progress is a clamped fraction`() {
        val task = DownloadTask(item(size = 1_000), downloadedBytes = 250)
        assertEquals(0.25f, task.progress, 0.0001f)

        val over = DownloadTask(item(size = 1_000), downloadedBytes = 5_000)
        assertEquals(1f, over.progress, 0.0001f)
    }

    @Test
    fun `progress of an unknown size is zero rather than infinite`() {
        val task = DownloadTask(item(size = 0), downloadedBytes = 10, totalBytes = 0)
        assertEquals(0f, task.progress, 0.0001f)
    }

    @Test
    fun `finished covers every terminal state`() {
        assertTrue(DownloadTask(item(), state = DownloadState.DONE).isFinished)
        assertTrue(DownloadTask(item(), state = DownloadState.FAILED).isFinished)
        assertTrue(DownloadTask(item(), state = DownloadState.SKIPPED).isFinished)
        assertTrue(DownloadTask(item(), state = DownloadState.CANCELLED).isFinished)
        assertFalse(DownloadTask(item(), state = DownloadState.QUEUED).isFinished)
        assertFalse(DownloadTask(item(), state = DownloadState.RUNNING).isFinished)
        assertFalse(DownloadTask(item(), state = DownloadState.PAUSED).isFinished)
    }

    @Test
    fun `queue stats settle and count down`() {
        val stats = QueueStats(total = 10, done = 4, failed = 1, skipped = 2)
        assertEquals(7, stats.settled)
        assertEquals(3, stats.remaining)
    }

    @Test
    fun `remaining never goes negative`() {
        val stats = QueueStats(total = 2, done = 5)
        assertEquals(0, stats.remaining)
    }

    @Test
    fun `queue progress uses bytes not counts`() {
        val stats = QueueStats(downloadedBytes = 500, totalBytes = 2_000)
        assertEquals(0.25f, stats.progress, 0.0001f)
    }

    @Test
    fun `chat initials take at most two letters`() {
        fun chat(title: String) = ChatSummary(
            id = 1, title = title, category = ChatCategory.GROUP, photoFileId = null,
            photoPath = null, memberCount = 0, unreadCount = 0, lastActivity = 0,
            isPinned = false, canSaveContent = true,
        )
        assertEquals("GK", chat("Grup Keluarga").initials)
        assertEquals("T", chat("Telegram").initials)
        assertEquals("?", chat("   ").initials)
        assertEquals("AB", chat("alpha beta gamma").initials)
    }
}
