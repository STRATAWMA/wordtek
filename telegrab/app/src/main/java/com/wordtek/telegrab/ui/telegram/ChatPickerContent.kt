package com.wordtek.telegrab.ui.telegram

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wordtek.telegrab.core.formatRelative
import com.wordtek.telegrab.data.ChatCategory
import com.wordtek.telegrab.data.ChatSummary
import com.wordtek.telegrab.data.MediaFilter
import com.wordtek.telegrab.data.ScanCriteria
import com.wordtek.telegrab.ui.common.EmptyState

/** Chat list with filters, plus the controls that start a scan. */
@Composable
fun ChatPickerContent(
    state: TelegramUiState,
    onQueryChange: (String) -> Unit,
    onCategoryChange: (ChatCategory?) -> Unit,
    onToggleChat: (Long) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onToggleFilter: (MediaFilter) -> Unit,
    onCriteriaChange: (ScanCriteria) -> Unit,
    onStartScan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.chatQuery,
            onValueChange = onQueryChange,
            label = { Text("Cari chat") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )

        // Which kinds of chat to show.
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = state.categoryFilter == null,
                onClick = { onCategoryChange(null) },
                label = { Text("Semua") },
            )
            ChatCategory.entries.forEach { category ->
                FilterChip(
                    selected = state.categoryFilter == category,
                    onClick = { onCategoryChange(category) },
                    label = { Text(category.label) },
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            "Tipe berkas yang dicari",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MediaFilter.entries.forEach { filter ->
                FilterChip(
                    selected = filter in state.criteria.filters,
                    onClick = { onToggleFilter(filter) },
                    label = { Text(filter.label) },
                )
            }
        }

        SizeLimitRow(criteria = state.criteria, onCriteriaChange = onCriteriaChange)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onSelectAll) {
                Text(if (allVisibleSelected(state)) "Batal pilih semua" else "Pilih semua")
            }
            if (state.selectedChatIds.isNotEmpty()) {
                TextButton(onClick = onClearSelection) { Text("Kosongkan") }
            }
            Spacer(Modifier.weight(1f))
            Text(
                "${state.visibleChats.size} chat",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 12.dp),
            )
        }

        if (state.loadingChats) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            if (state.scanStatus.isNotBlank()) {
                Text(
                    state.scanStatus,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }

        HorizontalDivider()

        Box(Modifier.weight(1f)) {
            if (state.visibleChats.isEmpty() && !state.loadingChats) {
                EmptyState(
                    icon = Icons.Default.Forum,
                    title = "Belum ada chat",
                    description = "Tarik tombol muat ulang di atas, atau ubah kata kunci pencarian.",
                )
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(state.visibleChats, key = { it.id }) { chat ->
                        ChatRow(
                            chat = chat,
                            selected = chat.id in state.selectedChatIds,
                            onToggle = { onToggleChat(chat.id) },
                        )
                    }
                }
            }
        }

        // Sticky action bar.
        Surface(tonalElevation = 3.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${state.selectedChatIds.size} chat dipilih",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "${state.criteria.filters.size} tipe berkas",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = onStartScan,
                    enabled = state.selectedChatIds.isNotEmpty() &&
                        state.criteria.filters.isNotEmpty() &&
                        !state.scanning,
                ) { Text(if (state.scanning) "Memindai…" else "Pindai media") }
            }
        }
    }
}

@Composable
private fun SizeLimitRow(criteria: ScanCriteria, onCriteriaChange: (ScanCriteria) -> Unit) {
    val presets = listOf(
        "Semua ukuran" to 0L,
        "> 1 MB" to 1L * 1024 * 1024,
        "> 10 MB" to 10L * 1024 * 1024,
        "> 50 MB" to 50L * 1024 * 1024,
    )
    Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        presets.forEach { (label, bytes) ->
            FilterChip(
                selected = criteria.minSizeBytes == bytes,
                onClick = { onCriteriaChange(criteria.copy(minSizeBytes = bytes)) },
                label = { Text(label) },
            )
        }
    }
}

@Composable
private fun ChatRow(chat: ChatSummary, selected: Boolean, onToggle: () -> Unit) {
    val blocked = !chat.canSaveContent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !blocked, onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = selected, onCheckedChange = { onToggle() }, enabled = !blocked)
        Spacer(Modifier.width(8.dp))

        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (blocked) {
                Icon(
                    Icons.Default.Block,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                Text(
                    chat.initials,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }

        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                chat.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append(chat.category.label)
                    if (chat.memberCount > 0) append(" • ${chat.memberCount} anggota")
                    if (chat.lastActivity > 0) append(" • ${formatRelative(chat.lastActivity)}")
                    if (blocked) append(" • simpan dibatasi")
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (blocked) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun allVisibleSelected(state: TelegramUiState): Boolean {
    val visible = state.visibleChats.map { it.id }
    return visible.isNotEmpty() && state.selectedChatIds.containsAll(visible)
}
