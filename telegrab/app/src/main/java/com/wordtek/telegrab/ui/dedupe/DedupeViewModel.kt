package com.wordtek.telegrab.ui.dedupe

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wordtek.telegrab.AppContainer
import com.wordtek.telegrab.core.FileKind
import com.wordtek.telegrab.explorer.DedupeCriteria
import com.wordtek.telegrab.explorer.DedupeEvent
import com.wordtek.telegrab.explorer.DuplicateFinder
import com.wordtek.telegrab.explorer.DuplicateGroup
import com.wordtek.telegrab.explorer.FileOps
import com.wordtek.telegrab.explorer.KeepStrategy
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DedupeUiState(
    val roots: List<String> = emptyList(),
    val selectedRoots: Set<String> = emptySet(),
    val criteria: DedupeCriteria = DedupeCriteria(),
    val scanning: Boolean = false,
    val phase: String = "",
    val filesSeen: Int = 0,
    val hashedDone: Int = 0,
    val hashedTotal: Int = 0,
    val groups: List<DuplicateGroup> = emptyList(),
    val selectedPaths: Set<String> = emptySet(),
    val finished: Boolean = false,
    val message: String? = null,
) {
    val reclaimableBytes: Long get() = DuplicateFinder.reclaimableBytes(groups)
    val duplicateCount: Int get() = groups.sumOf { it.entries.size - 1 }
    val selectedBytes: Long
        get() = groups.flatMap { group -> group.entries.filter { it.path in selectedPaths } }
            .sumOf { it.size }

    val hashProgress: Float
        get() = if (hashedTotal <= 0) 0f else (hashedDone.toFloat() / hashedTotal).coerceIn(0f, 1f)
}

/**
 * Finds and removes byte-identical files.
 *
 * Deletion is never automatic: the scan produces groups, a strategy proposes
 * which copies to drop, and the user confirms the exact list.
 */
class DedupeViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(DedupeUiState())
    val state: StateFlow<DedupeUiState> = _state.asStateFlow()

    private var scanJob: Job? = null

    init {
        viewModelScope.launch {
            val settings = container.settings.current()
            val kinds = buildSet {
                add(FileKind.IMAGE)
                if (settings.dedupeIncludeVideos) add(FileKind.VIDEO)
                if (settings.dedupeIncludeDocuments) add(FileKind.DOCUMENT)
            }
            val roots = container.fileExplorer.roots()
                .filter { it.isShortcut || !it.isRemovable }
                .map { it.path }
                .distinct()
            _state.update {
                it.copy(
                    roots = roots,
                    // Default to the download folder: that is where repeats pile up.
                    selectedRoots = roots.take(1).toSet(),
                    criteria = it.criteria.copy(
                        kinds = kinds,
                        minSizeBytes = settings.dedupeMinSizeKb * 1024L,
                    ),
                )
            }
        }
    }

    fun toggleRoot(path: String) = _state.update { current ->
        val roots = current.selectedRoots.toMutableSet()
        if (!roots.add(path)) roots.remove(path)
        current.copy(selectedRoots = roots)
    }

    fun toggleKind(kind: FileKind) = _state.update { current ->
        val kinds = current.criteria.kinds.toMutableSet()
        if (!kinds.add(kind)) kinds.remove(kind)
        current.copy(criteria = current.criteria.copy(kinds = kinds))
    }

    fun setMinSizeKb(kb: Int) = _state.update {
        it.copy(criteria = it.criteria.copy(minSizeBytes = kb.coerceAtLeast(0) * 1024L))
    }

    fun start() {
        val current = _state.value
        if (current.selectedRoots.isEmpty()) {
            _state.update { it.copy(message = "Pilih minimal satu folder untuk dipindai") }
            return
        }
        scanJob?.cancel()
        _state.update {
            it.copy(
                scanning = true,
                finished = false,
                groups = emptyList(),
                selectedPaths = emptySet(),
                filesSeen = 0,
                hashedDone = 0,
                hashedTotal = 0,
                phase = "Mengumpulkan berkas…",
                message = null,
            )
        }

        scanJob = viewModelScope.launch {
            container.duplicateFinder
                .scan(current.selectedRoots.toList(), current.criteria)
                .collect { event ->
                    when (event) {
                        is DedupeEvent.Collecting -> _state.update {
                            it.copy(filesSeen = event.filesSeen, phase = "Mengumpulkan berkas…")
                        }

                        is DedupeEvent.Comparing -> _state.update {
                            it.copy(phase = "Membandingkan ${event.candidates} kandidat…")
                        }

                        is DedupeEvent.Hashing -> _state.update {
                            it.copy(
                                phase = "Menghitung sidik jari isi…",
                                hashedDone = event.done,
                                hashedTotal = event.total,
                            )
                        }

                        is DedupeEvent.Finished -> _state.update {
                            it.copy(
                                scanning = false,
                                finished = true,
                                groups = event.groups,
                                phase = if (event.groups.isEmpty()) {
                                    "Tidak ada duplikat"
                                } else {
                                    "${event.groups.size} kelompok duplikat ditemukan"
                                },
                            )
                        }

                        is DedupeEvent.Failed -> _state.update {
                            it.copy(scanning = false, phase = "", message = event.message)
                        }
                    }
                }
        }
    }

    fun stop() {
        scanJob?.cancel()
        scanJob = null
        _state.update { it.copy(scanning = false, phase = "Pemindaian dihentikan") }
    }

    fun togglePath(path: String) = _state.update { current ->
        val selected = current.selectedPaths.toMutableSet()
        if (!selected.add(path)) selected.remove(path)
        current.copy(selectedPaths = selected)
    }

    /** Select every copy but one in each group, per [strategy]. */
    fun applyStrategy(strategy: KeepStrategy) = _state.update { current ->
        val proposed = DuplicateFinder.suggestDeletions(current.groups, strategy)
        current.copy(selectedPaths = proposed.map { it.path }.toSet())
    }

    fun clearSelection() = _state.update { it.copy(selectedPaths = emptySet()) }

    fun deleteSelected() = viewModelScope.launch {
        val paths = _state.value.selectedPaths.toList()
        if (paths.isEmpty()) return@launch
        val result = FileOps.delete(paths)
        paths.forEach(container.ledger::forget)
        container.ledger.flush()

        // Drop the removed files from the groups, and groups that are no longer
        // duplicates at all, so the list stays truthful without a full rescan.
        _state.update { current ->
            val remaining = current.groups.mapNotNull { group ->
                val kept = group.entries.filterNot { it.path in paths }
                if (kept.size > 1) group.copy(entries = kept) else null
            }
            current.copy(
                groups = remaining,
                selectedPaths = emptySet(),
                message = result.message,
            )
        }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    override fun onCleared() {
        scanJob?.cancel()
        super.onCleared()
    }
}
