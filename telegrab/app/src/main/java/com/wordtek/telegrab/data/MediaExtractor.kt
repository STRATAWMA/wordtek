package com.wordtek.telegrab.data

import com.wordtek.telegrab.core.FileKind
import com.wordtek.telegrab.core.formatStamp
import com.wordtek.telegrab.core.mimeTypeOf
import com.wordtek.telegrab.core.sanitizeFileName
import com.wordtek.telegrab.tdlib.bool
import com.wordtek.telegrab.tdlib.int
import com.wordtek.telegrab.tdlib.long
import com.wordtek.telegrab.tdlib.obj
import com.wordtek.telegrab.tdlib.objects
import com.wordtek.telegrab.tdlib.str
import com.wordtek.telegrab.tdlib.strOr
import com.wordtek.telegrab.tdlib.tdType
import kotlinx.serialization.json.JsonObject

/**
 * Turns one TDLib `message` object into a [MediaItem].
 *
 * Kept apart from [MediaRepository] because it is pure: no client, no network,
 * no Android. That makes the message-shape handling — which is where TDLib's
 * schema is fiddliest — straightforward to unit-test against captured JSON.
 */
object MediaExtractor {

    /** Pull the downloadable file out of one message, or null if there is none. */
    fun extract(message: JsonObject, chat: ChatSummary, filter: MediaFilter): MediaItem? {
        val content = message.obj("content") ?: return null
        val date = message.long("date")
        val messageId = message.long("id")
        val caption = content.obj("caption")?.strOr("text").orEmpty()

        data class Extracted(
            val file: JsonObject,
            val name: String,
            val mime: String,
            val duration: Int = 0,
            val width: Int = 0,
            val height: Int = 0,
            val thumbFileId: Int? = null,
        )

        val extracted: Extracted? = when (content.tdType) {
            "messagePhoto" -> {
                val photo = content.obj("photo")
                // sizes[] is ordered smallest-first; the last one is the original.
                val best = photo?.objects("sizes")?.maxByOrNull {
                    it.obj("photo")?.long("size") ?: (it.int("width").toLong() * it.int("height"))
                }
                best?.obj("photo")?.let { file ->
                    Extracted(
                        file = file,
                        name = "IMG_${formatStamp(date)}_$messageId.jpg",
                        mime = "image/jpeg",
                        width = best.int("width"),
                        height = best.int("height"),
                        thumbFileId = photo.objects("sizes").firstOrNull()
                            ?.obj("photo")?.int("id")?.takeIf { it != 0 },
                    )
                }
            }

            "messageVideo" -> content.obj("video")?.let { video ->
                video.obj("video")?.let { file ->
                    Extracted(
                        file = file,
                        name = video.str("file_name")?.takeIf { it.isNotBlank() }
                            ?: "VID_${formatStamp(date)}_$messageId.mp4",
                        mime = video.strOr("mime_type", "video/mp4"),
                        duration = video.int("duration"),
                        width = video.int("width"),
                        height = video.int("height"),
                        thumbFileId = video.obj("thumbnail")?.obj("file")?.int("id")?.takeIf { it != 0 },
                    )
                }
            }

            "messageDocument" -> content.obj("document")?.let { doc ->
                doc.obj("document")?.let { file ->
                    Extracted(
                        file = file,
                        name = doc.str("file_name")?.takeIf { it.isNotBlank() }
                            ?: "DOC_${formatStamp(date)}_$messageId",
                        mime = doc.strOr("mime_type", "application/octet-stream"),
                        thumbFileId = doc.obj("thumbnail")?.obj("file")?.int("id")?.takeIf { it != 0 },
                    )
                }
            }

            "messageAudio" -> content.obj("audio")?.let { audio ->
                audio.obj("audio")?.let { file ->
                    val title = audio.str("title")?.takeIf { it.isNotBlank() }
                    val performer = audio.str("performer")?.takeIf { it.isNotBlank() }
                    val derived = listOfNotNull(performer, title).joinToString(" - ")
                    Extracted(
                        file = file,
                        name = audio.str("file_name")?.takeIf { it.isNotBlank() }
                            ?: if (derived.isNotBlank()) "$derived.mp3"
                            else "AUD_${formatStamp(date)}_$messageId.mp3",
                        mime = audio.strOr("mime_type", "audio/mpeg"),
                        duration = audio.int("duration"),
                    )
                }
            }

            "messageVoiceNote" -> content.obj("voice_note")?.let { voice ->
                voice.obj("voice")?.let { file ->
                    Extracted(
                        file = file,
                        name = "VOICE_${formatStamp(date)}_$messageId.ogg",
                        mime = voice.strOr("mime_type", "audio/ogg"),
                        duration = voice.int("duration"),
                    )
                }
            }

            "messageAnimation" -> content.obj("animation")?.let { anim ->
                anim.obj("animation")?.let { file ->
                    Extracted(
                        file = file,
                        name = anim.str("file_name")?.takeIf { it.isNotBlank() }
                            ?: "GIF_${formatStamp(date)}_$messageId.mp4",
                        mime = anim.strOr("mime_type", "video/mp4"),
                        duration = anim.int("duration"),
                        width = anim.int("width"),
                        height = anim.int("height"),
                        thumbFileId = anim.obj("thumbnail")?.obj("file")?.int("id")?.takeIf { it != 0 },
                    )
                }
            }

            "messageVideoNote" -> content.obj("video_note")?.let { note ->
                note.obj("video")?.let { file ->
                    Extracted(
                        file = file,
                        name = "VNOTE_${formatStamp(date)}_$messageId.mp4",
                        mime = "video/mp4",
                        duration = note.int("duration"),
                    )
                }
            }

            else -> null
        }

        val info = extracted ?: return null
        val fileId = info.file.int("id")
        if (fileId == 0) return null

        val size = info.file.long("size").takeIf { it > 0 }
            ?: info.file.long("expected_size")
        val local = info.file.obj("local")
        val name = sanitizeFileName(info.name, fallback = "telegram_$messageId")

        return MediaItem(
            chatId = chat.id,
            chatTitle = chat.title,
            messageId = messageId,
            fileId = fileId,
            remoteUniqueId = info.file.obj("remote")?.strOr("unique_id").orEmpty(),
            filter = filter,
            kind = kindFor(filter, name, info.mime),
            fileName = name,
            mimeType = info.mime.ifBlank { mimeTypeOf(name) },
            size = size,
            date = date,
            caption = caption,
            durationSeconds = info.duration,
            width = info.width,
            height = info.height,
            thumbnailFileId = info.thumbFileId,
            canBeSaved = message.bool("can_be_saved", true) && chat.canSaveContent,
            localPath = local?.takeIf { it.bool("is_downloading_completed") }
                ?.str("path")?.takeIf { it.isNotBlank() },
        )
    }

    /** Documents carry arbitrary payloads, so trust the extension over the filter. */
    fun kindFor(filter: MediaFilter, name: String, mime: String): FileKind =
        if (filter == MediaFilter.DOCUMENT) {
            FileKind.ofName(name).takeIf { it != FileKind.OTHER }
                ?: when {
                    mime.startsWith("image/") -> FileKind.IMAGE
                    mime.startsWith("video/") -> FileKind.VIDEO
                    mime.startsWith("audio/") -> FileKind.AUDIO
                    else -> FileKind.DOCUMENT
                }
        } else {
            filter.kind
        }

}
