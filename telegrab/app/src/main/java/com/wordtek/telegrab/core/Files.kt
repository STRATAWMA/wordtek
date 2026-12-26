package com.wordtek.telegrab.core

import java.util.Locale

/** Broad buckets the UI filters and groups by. */
enum class FileKind(val label: String) {
    IMAGE("Foto"),
    VIDEO("Video"),
    AUDIO("Audio"),
    DOCUMENT("Dokumen"),
    ARCHIVE("Arsip"),
    APP("Aplikasi"),
    OTHER("Lainnya"),
    ;

    companion object {
        fun ofExtension(extension: String): FileKind {
            return when (extension.lowercase(Locale.US)) {
                "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif", "tiff", "tif",
                "svg", "ico",
                -> IMAGE

                "mp4", "mkv", "webm", "avi", "mov", "3gp", "m4v", "flv", "wmv", "mpg", "mpeg", "ts",
                -> VIDEO

                "mp3", "m4a", "aac", "ogg", "oga", "opus", "wav", "flac", "wma", "amr", "mid",
                -> AUDIO

                "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "rtf", "odt", "ods",
                "odp", "csv", "md", "json", "xml", "html", "htm", "epub", "djvu",
                -> DOCUMENT

                "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "iso", "tgz",
                -> ARCHIVE

                "apk", "apks", "xapk", "aab",
                -> APP

                else -> OTHER
            }
        }

        fun ofName(name: String): FileKind = ofExtension(name.substringAfterLast('.', ""))
    }
}

private val mimeByExtension = mapOf(
    "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "png" to "image/png", "gif" to "image/gif",
    "webp" to "image/webp", "bmp" to "image/bmp", "heic" to "image/heic", "heif" to "image/heif",
    "avif" to "image/avif", "svg" to "image/svg+xml", "tiff" to "image/tiff", "ico" to "image/x-icon",
    "mp4" to "video/mp4", "mkv" to "video/x-matroska", "webm" to "video/webm",
    "avi" to "video/x-msvideo", "mov" to "video/quicktime", "3gp" to "video/3gpp",
    "m4v" to "video/x-m4v", "ts" to "video/mp2t", "flv" to "video/x-flv", "wmv" to "video/x-ms-wmv",
    "mp3" to "audio/mpeg", "m4a" to "audio/mp4", "aac" to "audio/aac", "ogg" to "audio/ogg",
    "oga" to "audio/ogg", "opus" to "audio/opus", "wav" to "audio/wav", "flac" to "audio/flac",
    "wma" to "audio/x-ms-wma", "amr" to "audio/amr", "mid" to "audio/midi",
    "pdf" to "application/pdf", "txt" to "text/plain", "md" to "text/markdown",
    "csv" to "text/csv", "json" to "application/json", "xml" to "text/xml",
    "html" to "text/html", "htm" to "text/html", "rtf" to "application/rtf",
    "epub" to "application/epub+zip", "djvu" to "image/vnd.djvu",
    "doc" to "application/msword",
    "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "xls" to "application/vnd.ms-excel",
    "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "ppt" to "application/vnd.ms-powerpoint",
    "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "odt" to "application/vnd.oasis.opendocument.text",
    "ods" to "application/vnd.oasis.opendocument.spreadsheet",
    "odp" to "application/vnd.oasis.opendocument.presentation",
    "zip" to "application/zip", "rar" to "application/vnd.rar",
    "7z" to "application/x-7z-compressed", "tar" to "application/x-tar",
    "gz" to "application/gzip", "tgz" to "application/gzip",
    "bz2" to "application/x-bzip2", "xz" to "application/x-xz",
    "iso" to "application/x-iso9660-image",
    "apk" to "application/vnd.android.package-archive",
)

fun mimeTypeOf(name: String): String {
    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
    mimeByExtension[ext]?.let { return it }
    return when (FileKind.ofExtension(ext)) {
        FileKind.IMAGE -> "image/*"
        FileKind.VIDEO -> "video/*"
        FileKind.AUDIO -> "audio/*"
        else -> "application/octet-stream"
    }
}

private val illegalNameChars = Regex("""[\\/:*?"<>|\u0000-\u001F]""")

/** Make [raw] safe to use as a file name on FAT/exFAT SD cards too. */
fun sanitizeFileName(raw: String, fallback: String = "file"): String {
    var name = raw.replace(illegalNameChars, "_").trim().trim('.')
    if (name.isEmpty()) name = fallback
    // Keep room for a " (12)" de-duplication suffix and the extension.
    if (name.length > 120) {
        val ext = name.substringAfterLast('.', "")
        val stem = name.substringBeforeLast('.', name).take(110)
        name = if (ext.isEmpty() || ext.length > 12) stem else "$stem.$ext"
    }
    return name
}

/** "foto.jpg" + taken -> "foto (2).jpg" */
fun withDuplicateSuffix(name: String, index: Int): String {
    val ext = name.substringAfterLast('.', "")
    val stem = name.substringBeforeLast('.', name)
    return if (ext.isEmpty()) "$stem ($index)" else "$stem ($index).$ext"
}
