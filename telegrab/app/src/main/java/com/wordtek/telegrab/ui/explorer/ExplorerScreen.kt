package com.wordtek.telegrab.ui.explorer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.wordtek.telegrab.MainActivity
import com.wordtek.telegrab.core.FileKind
import com.wordtek.telegrab.explorer.AccessRequirement
import com.wordtek.telegrab.core.formatBytes
import com.wordtek.telegrab.core.formatDateMillis
import com.wordtek.telegrab.explorer.ExplorerEntry
import com.wordtek.telegrab.explorer.FileOps
import com.wordtek.telegrab.explorer.SortBy
import com.wordtek.telegrab.explorer.StorageRoot
import com.wordtek.telegrab.ui.common.ConfirmDialog
import com.wordtek.telegrab.ui.common.EmptyState
import com.wordtek.telegrab.ui.common.FileKindAvatar
import com.wordtek.telegrab.ui.common.SectionHeader
import com.wordtek.telegrab.ui.common.TextInputDialog

/** Browse, select and act on files on the device. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ExplorerScreen(
    viewModel: ExplorerViewModel,
    onOpenFile: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    var showSearch by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ExplorerEntry?>(null) }
    var showNewFolder by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.dismissMessage()
        }
    }

    // Back goes up a directory before it leaves the tab.
    BackHandler(enabled = state.currentPath != null || state.inSelectionMode) {
        if (state.inSelectionMode) viewModel.clearSelection() else viewModel.navigateUp()
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (state.inSelectionMode) {
                SelectionTopBar(
                    count = state.selectedPaths.size,
                    onClear = viewModel::clearSelection,
                    onSelectAll = viewModel::selectAll,
                    onDelete = { confirmDelete = true },
                    onRename = { renameTarget = state.selectedEntries.firstOrNull() },
                    onCopy = viewModel::copySelected,
                    onCut = viewModel::cutSelected,
                    onShare = {
                        val files = state.selectedEntries.filterNot { it.isDirectory }.map { it.path }
                        FileOps.shareIntent(context, files)?.let { intent ->
                            context.startActivity(
                                android.content.Intent.createChooser(intent, "Bagikan lewat")
                            )
                        }
                    },
                )
            } else {
                TopAppBar(
                    title = {
                        if (showSearch) {
                            OutlinedTextField(
                                value = state.options.query,
                                onValueChange = { viewModel.setQuery(it, recursive = true) },
                                placeholder = { Text("Cari di folder ini…") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Text(
                                text = state.currentPath?.substringAfterLast('/')
                                    ?: "Penyimpanan",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    navigationIcon = {
                        if (state.currentPath != null) {
                            IconButton(onClick = { viewModel.navigateUp() }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Naik satu folder",
                                )
                            }
                        }
                    },
                    actions = {
                        if (state.currentPath != null) {
                            IconButton(
                                onClick = {
                                    showSearch = !showSearch
                                    if (!showSearch) viewModel.stopSearch()
                                }
                            ) { Icon(Icons.Default.Search, contentDescription = "Cari") }

                            IconButton(onClick = { viewModel.toggleGrid() }) {
                                Icon(
                                    imageVector = if (state.options.gridView) {
                                        Icons.AutoMirrored.Filled.ViewList
                                    } else {
                                        Icons.Default.GridView
                                    },
                                    contentDescription = "Ganti tampilan",
                                )
                            }

                            Box {
                                IconButton(onClick = { showSortMenu = true }) {
                                    Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Urutkan")
                                }
                                DropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false },
                                ) {
                                    SortBy.entries.forEach { sort ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    buildString {
                                                        append(sort.label)
                                                        if (state.options.sortBy == sort) {
                                                            append(if (state.options.ascending) " ↑" else " ↓")
                                                        }
                                                    }
                                                )
                                            },
                                            onClick = {
                                                viewModel.setSort(sort)
                                                showSortMenu = false
                                            },
                                        )
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (state.options.showHidden) {
                                                    "Sembunyikan berkas tersembunyi"
                                                } else {
                                                    "Tampilkan berkas tersembunyi"
                                                }
                                            )
                                        },
                                        onClick = {
                                            viewModel.toggleHidden()
                                            showSortMenu = false
                                        },
                                    )
                                }
                            }
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            if (state.currentPath != null && !state.inSelectionMode) {
                if (state.clipboard != null) {
                    ExtendedFloatingActionButton(
                        onClick = { viewModel.paste() },
                        icon = { Icon(Icons.Default.ContentPaste, contentDescription = null) },
                        text = { Text("Tempel ${state.clipboard?.paths?.size ?: 0}") },
                    )
                } else {
                    ExtendedFloatingActionButton(
                        onClick = { showNewFolder = true },
                        icon = { Icon(Icons.Default.CreateNewFolder, contentDescription = null) },
                        text = { Text("Folder baru") },
                    )
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            if (!state.hasFullAccess) {
                FullAccessBanner(
                    onGrant = { (context as? MainActivity)?.requestAllFilesAccess() },
                    onRefresh = viewModel::refreshRoots,
                )
            }

            state.currentPath?.let { path ->
                Breadcrumbs(path = path, onNavigate = viewModel::open)
            }

            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())

            KindFilterRow(
                selected = state.options.kinds,
                onToggle = { kind ->
                    val kinds = state.options.kinds.toMutableSet()
                    if (!kinds.add(kind)) kinds.remove(kind)
                    viewModel.setKindFilter(kinds)
                },
                visible = state.currentPath != null,
            )

            Box(Modifier.weight(1f)) {
                when {
                    state.currentPath == null -> RootsList(
                        roots = state.roots,
                        onOpen = viewModel::open,
                    )

                    state.entries.isEmpty() && !state.loading && state.currentPathBlocked ->
                        EmptyState(
                            icon = Icons.Default.Lock,
                            title = "Dikunci oleh Android",
                            description = "Sejak Android 11, isi Android/data dan Android/obb " +
                                "milik aplikasi lain tidak bisa dibaca aplikasi mana pun — izin " +
                                "\"Akses semua file\" pun tidak membukanya, dan ini berlaku untuk " +
                                "semua file manager.\n\nFoto dan video aplikasi seperti WhatsApp " +
                                "biasanya ada di pintasan \"Media aplikasi\" (Android/media), yang " +
                                "tidak ikut dikunci.",
                        )

                    state.entries.isEmpty() && !state.loading && state.currentPathUnreadable ->
                        when (state.accessRequirement) {
                            AccessRequirement.NEEDS_ALL_FILES -> EmptyState(
                                icon = Icons.Default.Lock,
                                title = "Butuh izin, bukan root",
                                description = "Folder ini ada di penyimpanan biasa. Cukup " +
                                    "berikan izin \"Akses semua file\" dan langsung terbaca — " +
                                    "HP tidak perlu di-root.",
                                action = {
                                    Button(onClick = {
                                        (context as? MainActivity)?.requestAllFilesAccess()
                                    }) { Text("Berikan izin") }
                                },
                            )

                            AccessRequirement.PLATFORM_BLOCKED -> EmptyState(
                                icon = Icons.Default.Lock,
                                title = "Dikunci oleh Android",
                                description = "Android/data dan Android/obb milik aplikasi lain " +
                                    "tidak bisa dibaca aplikasi mana pun sejak Android 11, " +
                                    "sebanyak apa pun izin yang diberikan.\n\nFoto dan video " +
                                    "aplikasi seperti WhatsApp ada di pintasan \"Media " +
                                    "aplikasi\" (Android/media), yang tidak dikunci.",
                            )

                            else -> EmptyState(
                                icon = Icons.Default.Lock,
                                title = "Folder sistem",
                                description = when {
                                    state.options.useRoot ->
                                        "Mode root aktif tapi folder ini tetap ditolak. " +
                                            "Pastikan TeleGrab sudah diizinkan di aplikasi " +
                                            "superuser (Magisk)."
                                    state.rootAvailable ->
                                        "HP ini terdeteksi sudah di-root. Nyalakan " +
                                            "\"Akses root\" di tab Pengaturan untuk membacanya."
                                    else ->
                                        "Ini folder privat milik sistem (seperti /data). " +
                                            "Tidak ada cara membacanya tanpa root — bukan " +
                                            "batasan aplikasi ini, melainkan Android.\n\n" +
                                            "Folder lain seperti /system, /proc, dan /sdcard " +
                                            "tetap bisa dibuka tanpa root."
                                },
                            )
                        }

                    state.entries.isEmpty() && !state.loading -> EmptyState(
                        icon = Icons.Default.FolderOff,
                        title = if (state.options.query.isNotBlank()) {
                            "Tidak ada yang cocok"
                        } else {
                            "Folder kosong"
                        },
                        description = if (state.options.query.isNotBlank()) {
                            "Coba kata kunci lain."
                        } else {
                            null
                        },
                    )

                    state.options.gridView -> EntryGrid(
                        entries = state.entries,
                        selectedPaths = state.selectedPaths,
                        selectionMode = state.inSelectionMode,
                        onOpen = { entry ->
                            if (entry.isDirectory) viewModel.open(entry.path) else onOpenFile(entry.path)
                        },
                        onToggle = viewModel::toggleSelection,
                    )

                    else -> EntryList(
                        entries = state.entries,
                        selectedPaths = state.selectedPaths,
                        selectionMode = state.inSelectionMode,
                        onOpen = { entry ->
                            if (entry.isDirectory) viewModel.open(entry.path) else onOpenFile(entry.path)
                        },
                        onToggle = viewModel::toggleSelection,
                    )
                }
            }
        }
    }

    renameTarget?.let { entry ->
        TextInputDialog(
            title = "Ubah nama",
            label = "Nama baru",
            initialValue = entry.name,
            onConfirm = { viewModel.rename(entry.path, it) },
            onDismiss = { renameTarget = null },
        )
    }

    if (showNewFolder) {
        TextInputDialog(
            title = "Folder baru",
            label = "Nama folder",
            confirmLabel = "Buat",
            onConfirm = viewModel::createFolder,
            onDismiss = { showNewFolder = false },
        )
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Hapus ${state.selectedPaths.size} item?",
            message = "Berkas dan folder yang dipilih akan dihapus permanen dari perangkat.",
            confirmLabel = "Hapus",
            destructive = true,
            onConfirm = viewModel::deleteSelected,
            onDismiss = { confirmDelete = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionTopBar(
    count: Int,
    onClear: () -> Unit,
    onSelectAll: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onShare: () -> Unit,
) {
    TopAppBar(
        title = { Text("$count dipilih") },
        navigationIcon = {
            IconButton(onClick = onClear) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Batal pilih")
            }
        },
        actions = {
            if (count == 1) {
                IconButton(onClick = onRename) {
                    Icon(Icons.Default.DriveFileRenameOutline, contentDescription = "Ubah nama")
                }
            }
            IconButton(onClick = onShare) {
                Icon(Icons.Default.Share, contentDescription = "Bagikan")
            }
            IconButton(onClick = onCopy) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Salin")
            }
            IconButton(onClick = onCut) {
                Icon(Icons.Default.ContentCut, contentDescription = "Potong")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Hapus")
            }
            TextButton(onClick = onSelectAll) { Text("Semua") }
        },
    )
}

@Composable
private fun FullAccessBanner(onGrant: () -> Unit, onRefresh: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Akses semua berkas belum diberikan",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    "Tanpa izin ini explorer hanya bisa membaca folder milik aplikasi.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            Column {
                Button(onClick = onGrant) { Text("Izinkan") }
                TextButton(onClick = onRefresh) { Text("Cek ulang") }
            }
        }
    }
}

@Composable
private fun Breadcrumbs(path: String, onNavigate: (String) -> Unit) {
    val segments = remember(path) {
        val parts = path.trim('/').split('/').filter { it.isNotBlank() }
        var acc = ""
        parts.map { segment ->
            acc += "/$segment"
            segment to acc
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        segments.forEachIndexed { index, (name, target) ->
            if (index > 0) {
                Text(" / ", style = MaterialTheme.typography.labelMedium)
            }
            Text(
                text = name,
                style = MaterialTheme.typography.labelMedium,
                color = if (index == segments.lastIndex) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.clickable { onNavigate(target) },
            )
        }
    }
}

@Composable
private fun KindFilterRow(
    selected: Set<FileKind>,
    onToggle: (FileKind) -> Unit,
    visible: Boolean,
) {
    if (!visible) return
    Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        listOf(
            FileKind.IMAGE,
            FileKind.VIDEO,
            FileKind.AUDIO,
            FileKind.DOCUMENT,
            FileKind.ARCHIVE,
            FileKind.APP,
        ).forEach { kind ->
            androidx.compose.material3.FilterChip(
                selected = kind in selected,
                onClick = { onToggle(kind) },
                label = { Text(kind.label) },
            )
        }
    }
}

@Composable
private fun RootsList(roots: List<StorageRoot>, onOpen: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize()) {
        val volumes = roots.filterNot { it.isShortcut }
        val shortcuts = roots.filter { it.isShortcut }

        if (volumes.isNotEmpty()) {
            item { SectionHeader("Penyimpanan") }
            items(volumes, key = { it.path }) { root ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(root.path) }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(root.label, style = MaterialTheme.typography.bodyLarge)
                    if (root.totalBytes > 0) {
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { root.usedFraction },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${formatBytes(root.usedBytes)} terpakai dari ${formatBytes(root.totalBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (shortcuts.isNotEmpty()) {
            item { SectionHeader("Pintasan") }
            items(shortcuts, key = { it.path }) { root ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(root.path) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FileKindAvatar(kind = FileKind.OTHER, isDirectory = true, size = 38)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(root.label, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            root.path,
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntryList(
    entries: List<ExplorerEntry>,
    selectedPaths: Set<String>,
    selectionMode: Boolean,
    onOpen: (ExplorerEntry) -> Unit,
    onToggle: (String) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize()) {
        items(entries, key = { it.path }) { entry ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { if (selectionMode) onToggle(entry.path) else onOpen(entry) },
                        onLongClick = { onToggle(entry.path) },
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selectionMode) {
                    Checkbox(
                        checked = entry.path in selectedPaths,
                        onCheckedChange = { onToggle(entry.path) },
                    )
                    Spacer(Modifier.width(4.dp))
                }
                EntryThumbnail(entry = entry, size = 44)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        entry.name,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            if (entry.isDirectory) {
                                append("Folder")
                                if (entry.childCount >= 0) append(" • ${entry.childCount} item")
                            } else {
                                append(formatBytes(entry.size))
                            }
                            append(" • ").append(formatDateMillis(entry.lastModified))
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntryGrid(
    entries: List<ExplorerEntry>,
    selectedPaths: Set<String>,
    selectionMode: Boolean,
    onOpen: (ExplorerEntry) -> Unit,
    onToggle: (String) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 104.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(entries, key = { it.path }) { entry ->
            Column(
                modifier = Modifier
                    .combinedClickable(
                        onClick = { if (selectionMode) onToggle(entry.path) else onOpen(entry) },
                        onLongClick = { onToggle(entry.path) },
                    )
                    .padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    EntryThumbnail(entry = entry, size = 96)
                    if (selectionMode && entry.path in selectedPaths) {
                        Box(
                            Modifier
                                .size(96.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .padding(4.dp),
                            contentAlignment = Alignment.TopEnd,
                        ) {
                            Checkbox(checked = true, onCheckedChange = { onToggle(entry.path) })
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    entry.name,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Thumbnail for images and videos; a kind icon for everything else. */
@Composable
private fun EntryThumbnail(entry: ExplorerEntry, size: Int) {
    val showsPreview = !entry.isDirectory &&
        (entry.kind == FileKind.IMAGE || entry.kind == FileKind.VIDEO)

    if (showsPreview) {
        AsyncImage(
            model = entry.path,
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier
                .size(size.dp)
                .clip(RoundedCornerShape(8.dp)),
        )
    } else {
        FileKindAvatar(kind = entry.kind, isDirectory = entry.isDirectory, size = size)
    }
}
