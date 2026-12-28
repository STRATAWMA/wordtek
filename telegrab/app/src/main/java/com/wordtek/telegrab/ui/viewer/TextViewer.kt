package com.wordtek.telegrab.ui.viewer

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wordtek.telegrab.ui.common.EmptyState
import com.wordtek.telegrab.ui.common.LoadingState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Result of trying to read a file as text. */
private sealed interface TextLoad {
    data object Loading : TextLoad
    data class Ready(val lines: List<String>, val truncated: Boolean) : TextLoad
    data class Failed(val message: String) : TextLoad
}

/** Plain-text and source-code viewer with line numbers. */
@Composable
fun TextViewer(file: File, modifier: Modifier = Modifier) {
    val load by produceState<TextLoad>(initialValue = TextLoad.Loading, file.absolutePath) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                // Reading a multi-gigabyte log into memory would kill the app;
                // show the head and say so.
                val limit = 2 * 1024 * 1024
                val truncated = file.length() > limit
                val text = file.inputStream().use { input ->
                    val buffer = ByteArray(minOf(file.length(), limit.toLong()).toInt())
                    var read = 0
                    while (read < buffer.size) {
                        val n = input.read(buffer, read, buffer.size - read)
                        if (n <= 0) break
                        read += n
                    }
                    String(buffer, 0, read, Charsets.UTF_8)
                }
                TextLoad.Ready(text.split('\n'), truncated)
            }.getOrElse { TextLoad.Failed(it.message ?: "Gagal membaca berkas") }
        }
    }

    when (val current = load) {
        TextLoad.Loading -> LoadingState("Membaca berkas…", modifier = modifier)

        is TextLoad.Failed -> EmptyState(
            icon = Icons.Default.ErrorOutline,
            title = "Tidak bisa dibaca sebagai teks",
            description = current.message,
            modifier = modifier,
        )

        is TextLoad.Ready -> Column(modifier.fillMaxSize()) {
            if (current.truncated) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
                    Text(
                        "Berkas besar — hanya 2 MB pertama yang ditampilkan.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalScroll(rememberScrollState())
            ) {
                itemsIndexed(current.lines) { index, line ->
                    Row(Modifier.padding(horizontal = 8.dp)) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(48.dp),
                        )
                        Text(
                            text = line.ifEmpty { " " },
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
