package com.wordtek.telegrab.ui.viewer

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.wordtek.telegrab.core.FileKind
import com.wordtek.telegrab.core.formatBytes
import com.wordtek.telegrab.explorer.FileOps
import com.wordtek.telegrab.ui.common.EmptyState
import java.io.File
import java.util.Locale

/**
 * One screen that opens everything the app can render itself, so the user does
 * not have to leave for another app: images, video, audio, PDF, plain text and
 * source code, and the contents of ZIP archives. Anything else offers a handoff
 * to an external app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerScreen(path: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val file = remember(path) { File(path) }
    val kind = remember(path) { FileKind.ofName(file.name) }
    val extension = remember(path) { file.extension.lowercase(Locale.US) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                ),
                title = {
                    Column {
                        Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (file.exists()) {
                            Text(
                                formatBytes(file.length()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            FileOps.shareIntent(context, listOf(path))?.let {
                                context.startActivity(Intent.createChooser(it, "Bagikan lewat"))
                            }
                        }
                    ) { Icon(Icons.Default.Share, contentDescription = "Bagikan") }

                    IconButton(
                        onClick = {
                            FileOps.openWithIntent(context, path)?.let {
                                runCatching { context.startActivity(it) }
                            }
                        }
                    ) { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Buka dengan aplikasi lain") }
                },
            )
        },
    ) { padding ->
        Box(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            when {
                !file.exists() -> EmptyState(
                    icon = Icons.Default.ErrorOutline,
                    title = "Berkas tidak ditemukan",
                    description = path,
                )

                kind == FileKind.IMAGE -> ImageViewer(file)

                kind == FileKind.VIDEO -> MediaPlayerViewer(file, showArtwork = false)

                kind == FileKind.AUDIO -> MediaPlayerViewer(file, showArtwork = true)

                extension == "pdf" -> PdfViewer(file)

                extension == "zip" || extension == "apk" || extension == "jar" ||
                    extension == "aab" || extension == "xapk" -> ArchiveViewer(file)

                isTextLike(extension, kind) -> TextViewer(file)

                else -> UnsupportedViewer(file)
            }
        }
    }
}

/** Extensions worth showing as text even when the kind bucket says otherwise. */
private fun isTextLike(extension: String, kind: FileKind): Boolean {
    if (kind == FileKind.DOCUMENT && extension in TEXT_EXTENSIONS) return true
    return extension in TEXT_EXTENSIONS
}

private val TEXT_EXTENSIONS = setOf(
    "txt", "md", "markdown", "log", "csv", "tsv", "json", "xml", "yaml", "yml", "ini", "conf",
    "cfg", "properties", "env", "html", "htm", "css", "scss", "js", "mjs", "ts", "tsx", "jsx",
    "kt", "kts", "java", "c", "h", "cpp", "hpp", "cc", "cs", "py", "rb", "go", "rs", "php",
    "sh", "bash", "zsh", "sql", "gradle", "toml", "lua", "pl", "r", "swift", "dart", "vue",
    "srt", "vtt", "gitignore", "editorconfig",
)

@Composable
private fun UnsupportedViewer(file: File) {
    val context = LocalContext.current
    EmptyState(
        icon = Icons.AutoMirrored.Filled.OpenInNew,
        title = "Format ini belum punya penampil bawaan",
        description = "${file.extension.uppercase(Locale.US).ifBlank { "Berkas" }} " +
            "(${formatBytes(file.length())}). Buka dengan aplikasi lain lewat tombol di pojok kanan atas.",
        action = {
            androidx.compose.material3.Button(
                onClick = {
                    FileOps.openWithIntent(context, file.absolutePath)?.let {
                        runCatching { context.startActivity(it) }
                    }
                }
            ) { Text("Buka dengan…") }
        },
    )
}
