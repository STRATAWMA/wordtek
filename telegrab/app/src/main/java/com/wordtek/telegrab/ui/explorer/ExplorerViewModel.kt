package com.wordtek.telegrab.ui.explorer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wordtek.telegrab.AppContainer
import com.wordtek.telegrab.core.FileKind
import com.wordtek.telegrab.explorer.AccessRequirement
import com.wordtek.telegrab.explorer.ExplorerEntry
import com.wordtek.telegrab.explorer.ExplorerOptions
import com.wordtek.telegrab.explorer.FileOps
import com.wordtek.telegrab.explorer.SortBy
import com.wordtek.telegrab.explorer.StorageRoot
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Files waiting to be pasted, and whether the paste should move them. */
data class Clipboard(val paths: List<String>, val move: Boolean)

data class ExplorerUiState(
    /** null means the roots screen is showing. */
    val currentPath: String? = null,
    val roots: List<StorageRoot> = emptyList(),
    val entries: List<ExplorerEntry> = emptyList(),
    val options: ExplorerOptions = ExplorerOptions(),
    val selectedPaths: Set<String> = emptySet(),
    val clipboard: Clipboard? = null,
    val loading: Boolean = false,
    val searching: Boolean = false,
    val hasFullAccess: Boolean = true,
    /** Android 11+ refuses to list this folder, whatever permission was granted. */
    val currentPathBlocked: Boolean = false,
    /** The folder exists but this app may not read it. */
    val currentPathUnreadable: Boolean = false,
    /** Why it is refused, and therefore what would actually fix it. */
    val accessRequirement: AccessRequirement = AccessRequirement.READABLE,
    /** A superuser binary is present, so root mode can be offered. */
    val rootAvailable: Boolean = false,
    val message: String? = null,
) {
    val inSelectionMode: Boolean get() = selectedPaths.isNotEmpty()
    val selectedEntries: List<ExplorerEntry> get() = entries.filter { it.path in selectedPaths }
}

/** Browsing, sorting, searching and the file operations behind the explorer tab. */
class ExplorerViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(ExplorerUiState())
    val state: StateFlow<ExplorerUiState> = _state.asStateFlow()

    private var listJob: Job? = null

    init {
        refreshRoots()
        viewModelScope.launch {
            val settings = container.settings.current()
            _state.update {
                it.copy(
                    options = it.options.copy(useRoot = settings.useRootAccess),
                    rootAvailable = container.fileExplorer.isRootAvailable(),
                )
            }
        }
    }

    fun setUseRoot(enabled: Boolean) {
        _state.update { it.copy(options = it.options.copy(useRoot = enabled)) }
        viewModelScope.launch { container.settings.setUseRootAccess(enabled) }
        reload()
    }

    fun refreshRoots() {
        _state.update {
            it.copy(
                roots = container.fileExplorer.roots(),
                hasFullAccess = container.fileExplorer.hasFullAccess(),
            )
        }
    }

    fun open(path: String) {
        _state.update { it.copy(currentPath = path, selectedPaths = emptySet()) }
        reload()
    }

    /** Go one level up, or back to the roots screen at the top. */
    fun navigateUp(): Boolean {
        val path = _state.value.currentPath ?: return false
        val parent = java.io.File(path).parentFile
        val isRoot = _state.value.roots.any { it.path == path } || parent == null
        if (isRoot) {
            _state.update { it.copy(currentPath = null, entries = emptyList(), selectedPaths = emptySet()) }
            refreshRoots()
        } else {
            open(parent.absolutePath)
        }
        return true
    }

    fun reload() {
        val path = _state.value.currentPath ?: return
        listJob?.cancel()
        listJob = viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val options = _state.value.options
            val entries = if (_state.value.searching && options.query.isNotBlank()) {
                container.fileExplorer.search(path, options)
            } else {
                container.fileExplorer.list(path, options)
            }
            _state.update {
                it.copy(
                    entries = entries,
                    loading = false,
                    currentPathBlocked = entries.isEmpty() &&
                        container.fileExplorer.isBlockedByPlatform(path),
                    currentPathUnreadable = entries.isEmpty() &&
                        container.fileExplorer.isUnreadable(path),
                    accessRequirement = container.fileExplorer.accessRequirement(path),
                )
            }
        }
    }

    fun setSort(sortBy: SortBy) {
        _state.update { current ->
            val ascending = if (current.options.sortBy == sortBy) !current.options.ascending else true
            current.copy(options = current.options.copy(sortBy = sortBy, ascending = ascending))
        }
        reload()
    }

    fun toggleHidden() {
        _state.update { it.copy(options = it.options.copy(showHidden = !it.options.showHidden)) }
        reload()
    }

    fun toggleGrid() {
        _state.update { it.copy(options = it.options.copy(gridView = !it.options.gridView)) }
    }

    fun setKindFilter(kinds: Set<FileKind>) {
        _state.update { it.copy(options = it.options.copy(kinds = kinds)) }
        reload()
    }

    fun setQuery(query: String, recursive: Boolean = false) {
        _state.update { it.copy(options = it.options.copy(query = query), searching = recursive) }
        reload()
    }

    fun stopSearch() {
        _state.update { it.copy(options = it.options.copy(query = ""), searching = false) }
        reload()
    }

    // -------------------------------------------------------------- selection

    fun toggleSelection(path: String) = _state.update { current ->
        val selected = current.selectedPaths.toMutableSet()
        if (!selected.add(path)) selected.remove(path)
        current.copy(selectedPaths = selected)
    }

    fun selectAll() = _state.update { current ->
        val all = current.entries.map { it.path }.toSet()
        current.copy(
            selectedPaths = if (current.selectedPaths.containsAll(all) && all.isNotEmpty()) {
                emptySet()
            } else {
                all
            }
        )
    }

    fun clearSelection() = _state.update { it.copy(selectedPaths = emptySet()) }

    // ------------------------------------------------------------- operations

    fun deleteSelected() = runOperation { paths ->
        container.ledger.let { ledger -> paths.forEach(ledger::forget) }
        FileOps.delete(paths)
    }

    fun rename(path: String, newName: String) = viewModelScope.launch {
        val result = FileOps.rename(path, newName)
        _state.update { it.copy(message = result.message, selectedPaths = emptySet()) }
        reload()
    }

    fun createFolder(name: String) = viewModelScope.launch {
        val parent = _state.value.currentPath ?: return@launch
        val result = FileOps.createDirectory(parent, name)
        _state.update { it.copy(message = result.message) }
        reload()
    }

    fun copySelected() = _state.update {
        it.copy(
            clipboard = Clipboard(it.selectedPaths.toList(), move = false),
            selectedPaths = emptySet(),
            message = "${it.selectedPaths.size} item siap disalin",
        )
    }

    fun cutSelected() = _state.update {
        it.copy(
            clipboard = Clipboard(it.selectedPaths.toList(), move = true),
            selectedPaths = emptySet(),
            message = "${it.selectedPaths.size} item siap dipindahkan",
        )
    }

    fun paste() = viewModelScope.launch {
        val clipboard = _state.value.clipboard ?: return@launch
        val destination = _state.value.currentPath ?: return@launch
        _state.update { it.copy(loading = true) }
        val result = FileOps.transfer(clipboard.paths, destination, clipboard.move)
        _state.update {
            it.copy(
                loading = false,
                clipboard = if (result.isSuccess) null else it.clipboard,
                message = result.message,
            )
        }
        reload()
    }

    fun clearClipboard() = _state.update { it.copy(clipboard = null) }

    private fun runOperation(block: suspend (List<String>) -> com.wordtek.telegrab.explorer.OperationResult) {
        val paths = _state.value.selectedPaths.toList()
        if (paths.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val result = block(paths)
            _state.update {
                it.copy(loading = false, selectedPaths = emptySet(), message = result.message)
            }
            reload()
            refreshRoots()
        }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }
}
