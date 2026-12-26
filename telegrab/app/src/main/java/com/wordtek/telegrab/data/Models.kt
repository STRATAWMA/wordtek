package com.wordtek.telegrab.data

import com.wordtek.telegrab.core.FileKind

/** What kind of conversation a chat is, used for the filter chips. */
enum class ChatCategory(val label: String) {
    PRIVATE("Pribadi"),
    BOT("Bot"),
    GROUP("Grup"),
    CHANNEL("Channel"),
    OTHER("Lainnya"),
}

/** One row in the chat picker. */
data class ChatSummary(
    val id: Long,
    val title: String,
    val category: ChatCategory,
    val photoFileId: Int?,
    val photoPath: String?,
    val memberCount: Int,
    val unreadCount: Int,
    val lastActivity: Long,
    val isPinned: Boolean,
    /**
     * False when the chat has "restrict saving content" switched on. The app
     * honours this and refuses to download from such chats, the same way the
     * official clients do.
     */
    val canSaveContent: Boolean,
) {
    val initials: String
        get() = title.trim().split(' ')
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifEmpty { "?" }
}

/** The media types the scanner can look for, mapped to TDLib search filters. */
enum class MediaFilter(val label: String, val tdFilter: String, val kind: FileKind) {
    PHOTO("Foto", "searchMessagesFilterPhoto", FileKind.IMAGE),
    VIDEO("Video", "searchMessagesFilterVideo", FileKind.VIDEO),
    DOCUMENT("Dokumen", "searchMessagesFilterDocument", FileKind.DOCUMENT),
    AUDIO("Musik", "searchMessagesFilterAudio", FileKind.AUDIO),
    VOICE("Pesan suara", "searchMessagesFilterVoiceNote", FileKind.AUDIO),
    ANIMATION("GIF", "searchMessagesFilterAnimation", FileKind.VIDEO),
    VIDEO_NOTE("Video bulat", "searchMessagesFilterVideoNote", FileKind.VIDEO),
    ;

    companion object {
        /** Sensible default selection: everything a user usually means by "semua file". */
        val DEFAULTS = setOf(PHOTO, VIDEO, DOCUMENT, AUDIO, ANIMATION)
    }
}

/** A downloadable piece of media found in a chat. */
data class MediaItem(
    val chatId: Long,
    val chatTitle: String,
    val messageId: Long,
    val fileId: Int,
    /** Stable across re-downloads; used to skip things already fetched. */
    val remoteUniqueId: String,
    val filter: MediaFilter,
    val kind: FileKind,
    val fileName: String,
    val mimeType: String,
    val size: Long,
    val date: Long,
    val caption: String,
    val durationSeconds: Int,
    val width: Int,
    val height: Int,
    val thumbnailFileId: Int?,
    val canBeSaved: Boolean,
    /** Set when TDLib already holds a fully downloaded copy in its cache. */
    val localPath: String?,
) {
    val key: String get() = "$chatId:$messageId:$fileId"
}

/** How downloaded files are laid out on disk. */
enum class FolderLayout(val label: String) {
    FLAT("Satu folder"),
    BY_CHAT("Per chat"),
    BY_TYPE("Per tipe file"),
    BY_CHAT_AND_TYPE("Per chat lalu tipe"),
    BY_DATE("Per bulan"),
}

/** Progress of one queued download. */
enum class DownloadState(val label: String) {
    QUEUED("Antre"),
    RUNNING("Mengunduh"),
    PAUSED("Dijeda"),
    DONE("Selesai"),
    FAILED("Gagal"),
    SKIPPED("Dilewati"),
    CANCELLED("Dibatalkan"),
}

/** One entry in the download queue. */
data class DownloadTask(
    val item: MediaItem,
    val state: DownloadState = DownloadState.QUEUED,
    val downloadedBytes: Long = 0,
    val totalBytes: Long = item.size,
    val bytesPerSecond: Long = 0,
    val savedPath: String? = null,
    val error: String? = null,
) {
    val key: String get() = item.key

    val progress: Float
        get() = if (totalBytes <= 0) 0f else (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)

    val isFinished: Boolean
        get() = state == DownloadState.DONE ||
            state == DownloadState.FAILED ||
            state == DownloadState.SKIPPED ||
            state == DownloadState.CANCELLED
}

/** Aggregate counters shown in the queue header and the notification. */
data class QueueStats(
    val total: Int = 0,
    val done: Int = 0,
    val failed: Int = 0,
    val skipped: Int = 0,
    val running: Int = 0,
    val downloadedBytes: Long = 0,
    val totalBytes: Long = 0,
    val bytesPerSecond: Long = 0,
) {
    val settled: Int get() = done + failed + skipped
    val remaining: Int get() = (total - settled).coerceAtLeast(0)
    val progress: Float
        get() = if (totalBytes <= 0) 0f else (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
}
