package com.wordtek.telegrab.ui.queue

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wordtek.telegrab.TeleGrabApp
import com.wordtek.telegrab.core.formatBytes
import com.wordtek.telegrab.core.formatEta
import com.wordtek.telegrab.core.formatSpeed
import com.wordtek.telegrab.data.DownloadState
import com.wordtek.telegrab.data.DownloadTask
import com.wordtek.telegrab.ui.common.EmptyState
import com.wordtek.telegrab.ui.common.FileKindAvatar

/** Live view of the download queue, with pause, retry and per-item status. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val engine = remember(context) { (context.applicationContext as TeleGrabApp).container.downloadEngine }

    val tasks by engine.tasks.collectAsStateWithLifecycle()
    val stats by engine.stats.collectAsStateWithLifecycle()
    val paused by engine.paused.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Antrean unduhan") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    if (tasks.isNotEmpty()) {
                        IconButton(onClick = { if (paused) engine.resume() else engine.pause() }) {
                            Icon(
                                imageVector = if (paused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = if (paused) "Lanjutkan" else "Jeda",
                            )
                        }
                        IconButton(onClick = { engine.cancelAll() }) {
                            Icon(Icons.Default.Close, contentDescription = "Batalkan semua")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            if (tasks.isNotEmpty()) {
                Surface(tonalElevation = 2.dp) {
                    Column(Modifier.padding(16.dp)) {
                        LinearProgressIndicator(
                            progress = { stats.progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.padding(4.dp))
                        Text(
                            text = buildString {
                                append("${stats.settled}/${stats.total} selesai")
                                if (stats.failed > 0) append(" • ${stats.failed} gagal")
                                if (stats.skipped > 0) append(" • ${stats.skipped} dilewati")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = buildString {
                                append(formatBytes(stats.downloadedBytes))
                                append(" / ").append(formatBytes(stats.totalBytes))
                                if (stats.bytesPerSecond > 0) {
                                    append(" • ").append(formatSpeed(stats.bytesPerSecond))
                                    formatEta(
                                        stats.totalBytes - stats.downloadedBytes,
                                        stats.bytesPerSecond,
                                    )?.let { append(" • sisa ").append(it) }
                                }
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (stats.failed > 0) {
                                TextButton(onClick = { engine.retryFailed() }) { Text("Ulangi yang gagal") }
                            }
                            if (stats.settled > 0) {
                                TextButton(onClick = { engine.clearFinished() }) { Text("Bersihkan selesai") }
                            }
                        }
                    }
                }
                HorizontalDivider()
            }

            Box(Modifier.weight(1f)) {
                if (tasks.isEmpty()) {
                    EmptyState(
                        icon = Icons.Default.DownloadDone,
                        title = "Antrean kosong",
                        description = "Pilih berkas di tab Telegram, lalu tekan Unduh.",
                    )
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(tasks, key = { it.key }) { task ->
                            TaskRow(task = task, onRemove = { engine.remove(task.key) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskRow(task: DownloadTask, onRemove: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileKindAvatar(kind = task.item.kind)
        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f)) {
            Text(
                task.item.fileName,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (task.state == DownloadState.RUNNING) {
                LinearProgressIndicator(
                    progress = { task.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                )
            }
            Text(
                text = buildString {
                    append(task.state.label)
                    when (task.state) {
                        DownloadState.RUNNING -> {
                            append(" • ").append(formatBytes(task.downloadedBytes))
                            append(" / ").append(formatBytes(task.totalBytes))
                            if (task.bytesPerSecond > 0) {
                                append(" • ").append(formatSpeed(task.bytesPerSecond))
                            }
                        }
                        DownloadState.DONE -> task.savedPath?.let { append(" • ").append(it) }
                        else -> task.error?.let { append(" • ").append(it) }
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = when (task.state) {
                    DownloadState.FAILED -> MaterialTheme.colorScheme.error
                    DownloadState.DONE -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        IconButton(onClick = onRemove) {
            Icon(Icons.Default.Close, contentDescription = "Hapus dari antrean")
        }
    }
}
