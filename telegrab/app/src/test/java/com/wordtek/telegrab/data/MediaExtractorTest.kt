package com.wordtek.telegrab.data

import com.wordtek.telegrab.core.FileKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Parsing of real TDLib message shapes into downloadable items. */
class MediaExtractorTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val chat = ChatSummary(
        id = -1001234L,
        title = "Grup Keluarga",
        category = ChatCategory.GROUP,
        photoFileId = null,
        photoPath = null,
        memberCount = 12,
        unreadCount = 0,
        lastActivity = 1_700_000_000,
        isPinned = false,
        canSaveContent = true,
    )

    private fun message(body: String): JsonObject =
        json.parseToJsonElement(body) as JsonObject

    @Test
    fun `photo picks the largest size and keeps its dimensions`() {
        val item = MediaExtractor.extract(
            message(
                """
                {
                  "@type": "message", "id": 4096, "date": 1700000000, "can_be_saved": true,
                  "content": {
                    "@type": "messagePhoto",
                    "caption": { "@type": "formattedText", "text": "pantai" },
                    "photo": { "@type": "photo", "sizes": [
                      { "@type": "photoSize", "type": "s", "width": 90, "height": 60,
                        "photo": { "@type": "file", "id": 11, "size": 2000,
                          "local": { "is_downloading_completed": false },
                          "remote": { "unique_id": "small" } } },
                      { "@type": "photoSize", "type": "y", "width": 1280, "height": 853,
                        "photo": { "@type": "file", "id": 12, "size": 450000,
                          "local": { "is_downloading_completed": false },
                          "remote": { "unique_id": "big" } } }
                    ] }
                  }
                }
                """.trimIndent()
            ),
            chat,
            MediaFilter.PHOTO,
        )

        assertNotNull(item)
        requireNotNull(item)
        assertEquals(12, item.fileId)
        assertEquals("big", item.remoteUniqueId)
        assertEquals(450_000L, item.size)
        assertEquals(1280, item.width)
        assertEquals(853, item.height)
        assertEquals("pantai", item.caption)
        assertEquals(FileKind.IMAGE, item.kind)
        assertTrue(item.fileName.endsWith(".jpg"))
        assertEquals(11, item.thumbnailFileId)
    }

    @Test
    fun `video keeps its original file name duration and size`() {
        val item = MediaExtractor.extract(
            message(
                """
                {
                  "@type": "message", "id": 77, "date": 1700000500, "can_be_saved": true,
                  "content": {
                    "@type": "messageVideo",
                    "video": {
                      "@type": "video", "duration": 95, "width": 1920, "height": 1080,
                      "file_name": "ulang tahun.mp4", "mime_type": "video/mp4",
                      "video": { "@type": "file", "id": 31, "size": 12345678,
                        "local": { "is_downloading_completed": false },
                        "remote": { "unique_id": "vid-1" } }
                    }
                  }
                }
                """.trimIndent()
            ),
            chat,
            MediaFilter.VIDEO,
        )

        requireNotNull(item)
        assertEquals("ulang tahun.mp4", item.fileName)
        assertEquals(95, item.durationSeconds)
        assertEquals(12_345_678L, item.size)
        assertEquals("video/mp4", item.mimeType)
        assertEquals(FileKind.VIDEO, item.kind)
    }

    @Test
    fun `document name decides the kind, not the search filter`() {
        val item = MediaExtractor.extract(
            message(
                """
                {
                  "@type": "message", "id": 5, "date": 1700000000, "can_be_saved": true,
                  "content": {
                    "@type": "messageDocument",
                    "document": {
                      "@type": "document", "file_name": "kenangan.png", "mime_type": "image/png",
                      "document": { "@type": "file", "id": 9, "size": 70000,
                        "local": { "is_downloading_completed": false },
                        "remote": { "unique_id": "doc-png" } }
                    }
                  }
                }
                """.trimIndent()
            ),
            chat,
            MediaFilter.DOCUMENT,
        )

        requireNotNull(item)
        // Sent as a document but it is really a picture; it should land with photos.
        assertEquals(FileKind.IMAGE, item.kind)
        assertEquals("kenangan.png", item.fileName)
    }

    @Test
    fun `audio without a file name is named from performer and title`() {
        val item = MediaExtractor.extract(
            message(
                """
                {
                  "@type": "message", "id": 8, "date": 1700000000, "can_be_saved": true,
                  "content": {
                    "@type": "messageAudio",
                    "audio": {
                      "@type": "audio", "duration": 210, "title": "Hujan",
                      "performer": "Band Kota", "mime_type": "audio/mpeg",
                      "audio": { "@type": "file", "id": 44, "size": 5000000,
                        "local": { "is_downloading_completed": false },
                        "remote": { "unique_id": "aud-1" } }
                    }
                  }
                }
                """.trimIndent()
            ),
            chat,
            MediaFilter.AUDIO,
        )

        requireNotNull(item)
        assertEquals("Band Kota - Hujan.mp3", item.fileName)
        assertEquals(210, item.durationSeconds)
    }

    @Test
    fun `a message with no media yields nothing`() {
        val item = MediaExtractor.extract(
            message(
                """
                {
                  "@type": "message", "id": 1, "date": 1700000000,
                  "content": { "@type": "messageText",
                    "text": { "@type": "formattedText", "text": "halo" } }
                }
                """.trimIndent()
            ),
            chat,
            MediaFilter.PHOTO,
        )
        assertNull(item)
    }

    @Test
    fun `expected_size is used when size is not known yet`() {
        val item = MediaExtractor.extract(
            message(
                """
                {
                  "@type": "message", "id": 2, "date": 1700000000, "can_be_saved": true,
                  "content": {
                    "@type": "messageDocument",
                    "document": {
                      "@type": "document", "file_name": "besar.bin",
                      "document": { "@type": "file", "id": 3, "size": 0,
                        "expected_size": 9999,
                        "local": { "is_downloading_completed": false },
                        "remote": { "unique_id": "d" } }
                    }
                  }
                }
                """.trimIndent()
            ),
            chat,
            MediaFilter.DOCUMENT,
        )
        requireNotNull(item)
        assertEquals(9999L, item.size)
    }

    @Test
    fun `a protected chat marks its items as not saveable`() {
        val protectedChat = chat.copy(canSaveContent = false)
        val item = MediaExtractor.extract(
            message(
                """
                {
                  "@type": "message", "id": 6, "date": 1700000000, "can_be_saved": true,
                  "content": {
                    "@type": "messageVideo",
                    "video": { "@type": "video", "file_name": "a.mp4",
                      "video": { "@type": "file", "id": 15, "size": 100,
                        "local": { "is_downloading_completed": false },
                        "remote": { "unique_id": "p" } } }
                  }
                }
                """.trimIndent()
            ),
            protectedChat,
            MediaFilter.VIDEO,
        )
        requireNotNull(item)
        assertFalse("chat restriction must win", item.canBeSaved)
    }

    @Test
    fun `an already cached file reports its local path`() {
        val item = MediaExtractor.extract(
            message(
                """
                {
                  "@type": "message", "id": 9, "date": 1700000000, "can_be_saved": true,
                  "content": {
                    "@type": "messageDocument",
                    "document": { "@type": "document", "file_name": "ada.pdf",
                      "document": { "@type": "file", "id": 21, "size": 10,
                        "local": { "is_downloading_completed": true, "path": "/data/x/ada.pdf" },
                        "remote": { "unique_id": "cached" } } }
                  }
                }
                """.trimIndent()
            ),
            chat,
            MediaFilter.DOCUMENT,
        )
        requireNotNull(item)
        assertEquals("/data/x/ada.pdf", item.localPath)
    }

    @Test
    fun `a file without an id is rejected`() {
        val item = MediaExtractor.extract(
            message(
                """
                {
                  "@type": "message", "id": 10, "date": 1700000000,
                  "content": {
                    "@type": "messageDocument",
                    "document": { "@type": "document", "file_name": "x.bin",
                      "document": { "@type": "file", "id": 0, "size": 5,
                        "remote": { "unique_id": "z" } } }
                  }
                }
                """.trimIndent()
            ),
            chat,
            MediaFilter.DOCUMENT,
        )
        assertNull(item)
    }

    @Test
    fun `unsafe characters in a sent file name are neutralised`() {
        val item = MediaExtractor.extract(
            message(
                """
                {
                  "@type": "message", "id": 11, "date": 1700000000, "can_be_saved": true,
                  "content": {
                    "@type": "messageDocument",
                    "document": { "@type": "document", "file_name": "../../etc/passwd",
                      "document": { "@type": "file", "id": 5, "size": 5,
                        "local": { "is_downloading_completed": false },
                        "remote": { "unique_id": "trav" } } }
                  }
                }
                """.trimIndent()
            ),
            chat,
            MediaFilter.DOCUMENT,
        )
        requireNotNull(item)
        assertFalse("path traversal must not survive", item.fileName.contains('/'))
    }
}
