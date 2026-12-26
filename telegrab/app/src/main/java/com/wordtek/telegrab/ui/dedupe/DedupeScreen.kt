package com.wordtek.telegrab.ui.dedupe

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.wordtek.telegrab.core.FileKind
import com.wordtek.telegrab.core.formatBytes
import com.wordtek.telegrab.core.formatDateMillis
import com.wordtek.telegrab.explorer.DuplicateGroup
import com.wordtek.telegrab.explorer.ExplorerEntry
import com.wordtek.telegrab.explorer.KeepStrategy
import com.wordtek.telegrab.ui.common.ConfirmDialog
import com.wordtek.telegrab.ui.common.EmptyState
import com.wordtek.telegrab.ui.common.FileKindAvatar

/** Finds byte-identical photos, videos and files, and removes the extra copies. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DedupeScreen(
    viewModel: DedupeViewModel,
    onOpenFile: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showStrategyMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.dismissMessage()
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Cari duplikat") },
                actions = {
                    if (state.scanning) {
                        TextButton(onClick = viewModel::stop) { Text("Hentikan") }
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
            ScanControls(
                state = state,
                onToggleRoot = viewModel::toggleRoot,
                onToggleKind = viewModel::toggleKind,
                onStart = viewModel::start,
            )

            if (state.scanning) {
                LinearProgressIndicator(
                    progress = { if (state.hashedTotal > 0) state.hashProgress else 0f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (state.phase.isNotBlank()) {
                Text(
                    text = buildString {
                        append(state.phase)
                        if (state.scanning && state.filesSeen > 0) {
                            append(" (${state.filesSeen} berkas)")
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            if (state.groups.isNotEmpty()) {
                SummaryBar(
                    state = state,
                    showStrategyMenu = showStrategyMenu,
                    onShowStrategyMenu = { showStrategyMenu = it },
                    onApplyStrategy = viewModel::applyStrategy,
                    onClearSelection = viewModel::clearSelection,
                )
            }

            Box(Modifier.weight(1f)) {
                when {
                    state.groups.isEmpty() && state.finished -> EmptyState(
                        icon = Icons.Default.CheckCircle,
                        title = "Tidak ada duplikat",
                        description = "Semua berkas di folder yang dipilih punya isi yang berbeda.",
                    )

                    state.groups.isEmpty() -> EmptyState(
                        icon = Icons.Default.FindReplace,
                        title = "Belum dipindai",
                        description = "Pilih folder dan tipe berkas di atas, lalu tekan " +
                            "\"Mulai pindai\". Perbandingan memakai isi berkas, bukan nama.",
                    )

                    else -> LazyColumn(Modifier.fillMaxSize()) {
                        state.groups.forEach { group ->
                            item(key = group.id) {
                                GroupCard(
                                    group = group,
                                    selectedPaths = state.selectedPaths,
                                    onToggle = viewModel::togglePath,
                                    onOpen = onOpenFile,
                                )
                            }
                        }
                    }
                }
            }

            if (state.selectedPaths.isNotEmpty()) {
                Surface(tonalElevation = 3.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${state.selectedPaths.size} berkas dipilih",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                "Membebaskan ${formatBytes(state.selectedBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Button(
                            onClick = { confirmDelete = true },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                            ),
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Hapus")
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Hapus ${state.selectedPaths.size} salinan?",
            message = "Berkas yang dicentang akan dihapus permanen. " +
                "Pastikan setiap kelompok masih menyisakan satu salinan.",
            confirmLabel = "Hapus",
            destructive = true,
            onConfirm = viewModel::deleteSelected,
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun ScanControls(
    state: DedupeUiState,
    onToggleRoot: (String) -> Unit,
    onToggleKind: (FileKind) -> Unit,
    onStart: () -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("Folder yang dipindai", style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.roots.forEach { root ->
                FilterChip(
                    selected = root in state.selectedRoots,
                    onClick = { onToggleRoot(root) },
                    label = {
                        Text(
                            root.substringAfterLast('/').ifBlank { root },
                            maxLines = 1,
                        )
                    },
                )
            }
        }

        Text("Tipe berkas", style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                FileKind.IMAGE,
                FileKind.VIDEO,
                FileKind.AUDIO,
                FileKind.DOCUMENT,
                FileKind.ARCHIVE,
            ).forEach { kind ->
                FilterChip(
                    selected = kind in state.criteria.kinds,
                    onClick = { onToggleKind(kind) },
                    label = { Text(kind.label) },
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        Button(
            onClick = onStart,
            enabled = !state.scanning && state.selectedRoots.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (state.scanning) "Memindai…" else "Mulai pindai") }
    }
}

@Composable
private fun SummaryBar(
    state: DedupeUiState,
    showStrategyMenu: Boolean,
    onShowStrategyMenu: (Boolean) -> Unit,
    onApplyStrategy: (KeepStrategy) -> Unit,
    onClearSelection: () -> Unit,
) {
    Surface(tonalElevation = 2.dp) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(
                "${state.groups.size} kelompok • ${state.duplicateCount} salinan berlebih • " +
                    "bisa dibebaskan ${formatBytes(state.reclaimableBytes)}",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box {
                    OutlinedButton(onClick = { onShowStrategyMenu(true) }) {
                        Text("Pilih otomatis")
                    }
                    DropdownMenu(
                        expanded = showStrategyMenu,
                        onDismissRequest = { onShowStrategyMenu(false) },
                    ) {
                        KeepStrategy.entries.forEach { strategy ->
                            DropdownMenuItem(
                                text = { Text(strategy.label) },
                                onClick = {
                                    onApplyStrategy(strategy)
                                    onShowStrategyMenu(false)
                                },
                            )
                        }
                    }
                }
                if (state.selectedPaths.isNotEmpty()) {
                    TextButton(onClick = onClearSelection) { Text("Kosongkan") }
                }
            }
        }
    }
}

@Composable
private fun GroupCard(
    group: DuplicateGroup,
    selectedPaths: Set<String>,
    onToggle: (String) -> Unit,
    onOpen: (String) -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                "${group.entries.size} salinan • ${formatBytes(group.size)} per berkas • " +
                    "sia-sia ${formatBytes(group.wastedBytes)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(8.dp))
            group.entries.forEach { entry ->
                DuplicateRow(
                    entry = entry,
                    selected = entry.path in selectedPaths,
                    onToggle = { onToggle(entry.path) },
                    onOpen = { onOpen(entry.path) },
                )
            }
        }
    }
}

@Composable
private fun DuplicateRow(
    entry: ExplorerEntry,
    selected: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = selected, onCheckedChange = { onToggle() })

        Box(
            Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onOpen)
        ) {
            if (entry.kind == FileKind.IMAGE || entry.kind == FileKind.VIDEO) {
                AsyncImage(
                    model = entry.path,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                FileKindAvatar(kind = entry.kind, size = 44)
            }
        }

        Spacer(Modifier.width(10.dp))
        Column(
            Modifier
                .weight(1f)
                .clickable(onClick = onOpen)
        ) {
            Text(
                entry.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = entry.path.substringBeforeLast('/'),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = formatDateMillis(entry.lastModified),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
