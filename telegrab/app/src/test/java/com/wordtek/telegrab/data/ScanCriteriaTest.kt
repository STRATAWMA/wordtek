package com.wordtek.telegrab.data

import com.wordtek.telegrab.core.FileKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanCriteriaTest {

    private fun item(
        size: Long = 1_000,
        date: Long = 1_700_000_000,
        name: String = "foto.jpg",
        caption: String = "",
    ) = MediaItem(
        chatId = 1,
        chatTitle = "Chat",
        messageId = 1,
        fileId = 1,
        remoteUniqueId = "u",
        filter = MediaFilter.PHOTO,
        kind = FileKind.IMAGE,
        fileName = name,
        mimeType = "image/jpeg",
        size = size,
        date = date,
        caption = caption,
        durationSeconds = 0,
        width = 0,
        height = 0,
        thumbnailFileId = null,
        canBeSaved = true,
        localPath = null,
    )

    @Test
    fun `defaults accept everything`() {
        assertTrue(ScanCriteria().accepts(item()))
    }

    @Test
    fun `minimum size excludes smaller files`() {
        val criteria = ScanCriteria(minSizeBytes = 5_000)
        assertFalse(criteria.accepts(item(size = 1_000)))
        assertTrue(criteria.accepts(item(size = 5_000)))
        assertTrue(criteria.accepts(item(size = 9_000)))
    }

    @Test
    fun `a zero maximum means no upper bound`() {
        val criteria = ScanCriteria(maxSizeBytes = 0)
        assertTrue(criteria.accepts(item(size = Long.MAX_VALUE / 2)))
    }

    @Test
    fun `maximum size excludes larger files`() {
        val criteria = ScanCriteria(maxSizeBytes = 2_000)
        assertTrue(criteria.accepts(item(size = 2_000)))
        assertFalse(criteria.accepts(item(size = 2_001)))
    }

    @Test
    fun `date bounds are inclusive`() {
        val criteria = ScanCriteria(fromDate = 100, untilDate = 200)
        assertFalse(criteria.accepts(item(date = 99)))
        assertTrue(criteria.accepts(item(date = 100)))
        assertTrue(criteria.accepts(item(date = 200)))
        assertFalse(criteria.accepts(item(date = 201)))
    }

    @Test
    fun `query matches the file name case insensitively`() {
        val criteria = ScanCriteria(query = "LIBURAN")
        assertTrue(criteria.accepts(item(name = "liburan-bali.mp4")))
        assertFalse(criteria.accepts(item(name = "kerja.mp4")))
    }

    @Test
    fun `query also matches the caption`() {
        val criteria = ScanCriteria(query = "pantai")
        assertTrue(criteria.accepts(item(name = "IMG_1.jpg", caption = "Sore di Pantai")))
    }

    @Test
    fun `the default filter set covers the usual kinds`() {
        assertTrue(MediaFilter.PHOTO in MediaFilter.DEFAULTS)
        assertTrue(MediaFilter.VIDEO in MediaFilter.DEFAULTS)
        assertTrue(MediaFilter.DOCUMENT in MediaFilter.DEFAULTS)
        assertTrue(MediaFilter.AUDIO in MediaFilter.DEFAULTS)
    }

    @Test
    fun `every filter maps to a tdlib search filter name`() {
        MediaFilter.entries.forEach { filter ->
            assertTrue(
                "filter ${filter.name} harus punya nama TDLib",
                filter.tdFilter.startsWith("searchMessagesFilter"),
            )
        }
    }
}
