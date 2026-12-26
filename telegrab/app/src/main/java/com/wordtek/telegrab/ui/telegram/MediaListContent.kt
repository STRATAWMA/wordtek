package com.wordtek.telegrab.ui.telegram

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wordtek.telegrab.core.formatBytes
import com.wordtek.telegrab.core.formatDate
import com.wordtek.telegrab.core.formatDuration
import com.wordtek.telegrab.data.MediaFilter
import com.wordtek.telegrab.data.MediaItem
import com.wordtek.telegrab.ui.common.EmptyState
import com.wordtek.telegrab.ui.common.FileKindAvatar

/** The media a scan turned up, with the controls that queue it for download. */
@Composable
fun MediaListContent(
    state: TelegramUiState,
    onToggleItem: (String) -> Unit,
    onSelectAll: () -> Unit,
    onSelectKind: (MediaFilter) -> Unit,
    onClearSelection: () -> Unit,
    onStopScan: () -> Unit,
    onDownloadSelected: () -> Unit,
    onDownloadAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        if (state.scanning) {
            LinearProgressIndicator(
                progress = {
                    if (state.totalChatsToScan == 0) {
                        0f
                    } else {
                        state.scannedChats.toFloat() / state.totalChatsToScan
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (state.scanStatus.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    state.scanStatus,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (state.scanning) {
                    TextButton(onClick = onStopScan) { Text("Hentikan") }
                }
            }
        }

        if (state.items.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MediaFilter.entries
                    .filter { filter -> state.items.any { it.filter == filter } }
                    .forEach { filter ->
                        val count = state.items.count { it.filter == filter }
                        AssistChip(
                            onClick = { onSelectKind(filter) },
                            label = { Text("${filter.label} ($count)") },
                        )
                    }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onSelectAll) {
                    Text(
                        if (state.selectedItemKeys.size == state.items.size) {
                            "Batal pilih semua"
                        } else {
                            "Pilih semua"
                        }
                    )
                }
                if (state.selectedItemKeys.isNotEmpty()) {
                    TextButton(onClick = onClearSelection) { Text("Kosongkan") }
                }
            }
            HorizontalDivider()
        }

        Box(Modifier.weight(1f)) {
            if (state.items.isEmpty()) {
                EmptyState(
                    icon = Icons.Default.PhotoLibrary,
                    title = if (state.scanning) "Memindai…" else "Belum ada hasil",
                    description = if (state.scanning) {
                        "Hasil akan muncul di sini sambil pemindaian berjalan."
                    } else {
                        "Pilih chat di tab sebelah, lalu tekan \"Pindai media\"."
                    },
                )
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(state.items, key = { it.key }) { item ->
                        MediaRow(
                            item = item,
                            selected = item.key in state.selectedItemKeys,
                            onToggle = { onToggleItem(item.key) },
                        )
                    }
                }
            }
        }

        if (state.items.isNotEmpty()) {
            Surface(tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${state.selectedItemKeys.size} dipilih",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            formatBytes(state.selectedBytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(onClick = onDownloadAll) { Text("Semua") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onDownloadSelected,
                        enabled = state.selectedItemKeys.isNotEmpty(),
                    ) { Text("Unduh") }
                }
            }
        }
    }
}

@Composable
private fun MediaRow(item: MediaItem, selected: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = item.canBeSaved, onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = selected, onCheckedChange = { onToggle() }, enabled = item.canBeSaved)
        Spacer(Modifier.width(8.dp))
        FileKindAvatar(kind = item.kind)
        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f)) {
            Text(
                item.fileName,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append(formatBytes(item.size))
                    if (item.durationSeconds > 0) {
                        append(" • ").append(formatDuration(item.durationSeconds.toLong()))
                    }
                    if (item.width > 0 && item.height > 0) {
                        append(" • ${item.width}×${item.height}")
                    }
                    append(" • ").append(formatDate(item.date))
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.chatTitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!item.canBeSaved) {
                Text(
                    "Konten ini dibatasi dan tidak bisa diunduh",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        Spacer(Modifier.height(0.dp))
    }
}
