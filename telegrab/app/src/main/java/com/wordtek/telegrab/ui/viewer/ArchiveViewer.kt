package com.wordtek.telegrab.ui.viewer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wordtek.telegrab.core.FileKind
import com.wordtek.telegrab.core.formatBytes
import com.wordtek.telegrab.core.formatDateMillis
import com.wordtek.telegrab.ui.common.EmptyState
import com.wordtek.telegrab.ui.common.FileKindAvatar
import com.wordtek.telegrab.ui.common.LoadingState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile

/** One row of an archive's table of contents. */
private data class ArchiveRow(
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val compressed: Long,
    val modified: Long,
)

private sealed interface ArchiveLoad {
    data object Loading : ArchiveLoad
    data class Ready(val rows: List<ArchiveRow>, val totalSize: Long, val totalCompressed: Long) :
        ArchiveLoad
    data class Failed(val message: String) : ArchiveLoad
}

/**
 * Shows what is inside a ZIP-family archive (zip, apk, jar) without unpacking it.
 *
 * Reading the central directory is cheap; extracting is not, so this view lists
 * contents only and leaves extraction to a dedicated app.
 */
@Composable
fun ArchiveViewer(file: File, modifier: Modifier = Modifier) {
    val load by produceState<ArchiveLoad>(initialValue = ArchiveLoad.Loading, file.absolutePath) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                ZipFile(file).use { zip ->
                    val rows = zip.entries().asSequence()
                        .map { entry ->
                            ArchiveRow(
                                name = entry.name,
                                isDirectory = entry.isDirectory,
                                size = entry.size.coerceAtLeast(0),
                                compressed = entry.compressedSize.coerceAtLeast(0),
                                modified = entry.time,
                            )
                        }
                        .sortedWith(
                            compareByDescending<ArchiveRow> { it.isDirectory }
                                .thenBy { it.name.lowercase() }
                        )
                        .toList()
                    ArchiveLoad.Ready(
                        rows = rows,
                        totalSize = rows.sumOf { it.size },
                        totalCompressed = rows.sumOf { it.compressed },
                    )
                }
            }.getOrElse { ArchiveLoad.Failed(it.message ?: "Arsip tidak bisa dibaca") }
        }
    }

    when (val current = load) {
        ArchiveLoad.Loading -> LoadingState("Membaca isi arsip…", modifier = modifier)

        is ArchiveLoad.Failed -> EmptyState(
            icon = Icons.Default.ErrorOutline,
            title = "Arsip tidak bisa dibuka",
            description = buildString {
                append(current.message)
                append("\n\nFormat RAR dan 7z belum didukung penampil bawaan.")
            },
            modifier = modifier,
        )

        is ArchiveLoad.Ready -> Column(modifier.fillMaxSize()) {
            Surface(tonalElevation = 2.dp) {
                Column(Modifier.padding(16.dp)) {
                    Text("${current.rows.size} entri", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = buildString {
                            append(formatBytes(current.totalCompressed))
                            append(" terkompresi → ")
                            append(formatBytes(current.totalSize))
                            if (current.totalSize > 0) {
                                val ratio = 100 - (current.totalCompressed * 100 / current.totalSize)
                                append(" (hemat $ratio%)")
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider()
            LazyColumn(Modifier.fillMaxSize()) {
                items(current.rows) { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FileKindAvatar(
                            kind = if (row.isDirectory) FileKind.OTHER else FileKind.ofName(row.name),
                            isDirectory = row.isDirectory,
                            size = 34,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                row.name.trimEnd('/').substringAfterLast('/'),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = buildString {
                                    if (row.isDirectory) {
                                        append("Folder")
                                    } else {
                                        append(formatBytes(row.size))
                                    }
                                    if (row.modified > 0) {
                                        append(" • ").append(formatDateMillis(row.modified))
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
