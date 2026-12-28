package com.wordtek.telegrab.download

import com.wordtek.telegrab.core.FileKind
import com.wordtek.telegrab.data.FolderLayout
import com.wordtek.telegrab.data.MediaFilter
import com.wordtek.telegrab.data.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where a downloaded file is filed away, per the chosen folder layout. */
class FileSaverTest {

    private fun item(chat: String = "Grup Keluarga", kind: FileKind = FileKind.IMAGE) = MediaItem(
        chatId = 1,
        chatTitle = chat,
        messageId = 1,
        fileId = 1,
        remoteUniqueId = "u",
        filter = MediaFilter.PHOTO,
        kind = kind,
        fileName = "a.jpg",
        mimeType = "image/jpeg",
        size = 100,
        date = 1_700_000_000,
        caption = "",
        durationSeconds = 0,
        width = 0,
        height = 0,
        thumbnailFileId = null,
        canBeSaved = true,
        localPath = null,
    )

    @Test
    fun `flat layout uses no sub folders`() {
        assertEquals(emptyList<String>(), FileSaver.relativeDirs(item(), FolderLayout.FLAT))
    }

    @Test
    fun `by chat uses the chat title`() {
        assertEquals(
            listOf("Grup Keluarga"),
            FileSaver.relativeDirs(item(), FolderLayout.BY_CHAT),
        )
    }

    @Test
    fun `by type uses the kind label`() {
        assertEquals(listOf("Foto"), FileSaver.relativeDirs(item(), FolderLayout.BY_TYPE))
        assertEquals(
            listOf("Video"),
            FileSaver.relativeDirs(item(kind = FileKind.VIDEO), FolderLayout.BY_TYPE),
        )
    }

    @Test
    fun `by chat and type nests one inside the other`() {
        assertEquals(
            listOf("Grup Keluarga", "Foto"),
            FileSaver.relativeDirs(item(), FolderLayout.BY_CHAT_AND_TYPE),
        )
    }

    @Test
    fun `by date groups into year and month`() {
        val dirs = FileSaver.relativeDirs(item(), FolderLayout.BY_DATE)
        assertEquals(1, dirs.size)
        assertTrue(
            "harus berbentuk yyyy-MM, dapat ${dirs.first()}",
            Regex("""\d{4}-\d{2}""").matches(dirs.first()),
        )
    }

    @Test
    fun `a chat title with separators cannot escape the download folder`() {
        val dirs = FileSaver.relativeDirs(item(chat = "../../etc"), FolderLayout.BY_CHAT)
        assertTrue("tidak boleh ada pemisah path", dirs.none { it.contains('/') })
        assertTrue("tidak boleh jadi parent dir", dirs.none { it == ".." })
    }

    @Test
    fun `a chat title that is only dots still yields a usable folder`() {
        val dirs = FileSaver.relativeDirs(item(chat = "..."), FolderLayout.BY_CHAT)
        assertEquals(1, dirs.size)
        assertTrue(dirs.first().isNotBlank())
        assertFalse(dirs.first() == "..")
    }

    @Test
    fun `a blank chat title falls back to a placeholder`() {
        val dirs = FileSaver.relativeDirs(item(chat = "   "), FolderLayout.BY_CHAT)
        assertEquals(listOf("chat"), dirs)
    }

    @Test
    fun `every layout produces at most two levels`() {
        FolderLayout.entries.forEach { layout ->
            assertTrue(
                "layout $layout terlalu dalam",
                FileSaver.relativeDirs(item(), layout).size <= 2,
            )
        }
    }

    @Test
    fun `gallery kinds are images and videos`() {
        assertTrue(FileKind.IMAGE in FileSaver.GALLERY_KINDS)
        assertTrue(FileKind.VIDEO in FileSaver.GALLERY_KINDS)
        assertFalse(FileKind.DOCUMENT in FileSaver.GALLERY_KINDS)
    }
}
