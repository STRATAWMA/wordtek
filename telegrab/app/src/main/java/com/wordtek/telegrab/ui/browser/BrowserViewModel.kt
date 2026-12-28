package com.wordtek.telegrab.ui.browser

import android.os.Bundle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wordtek.telegrab.AppContainer
import com.wordtek.telegrab.browser.Bookmark
import com.wordtek.telegrab.browser.HistoryEntry
import com.wordtek.telegrab.browser.UrlUtils
import com.wordtek.telegrab.data.SearchEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One browser tab. The WebView itself is not held here — only its state. */
data class BrowserTab(
    val id: Long,
    val url: String,
    val title: String = "",
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
)

data class BrowserUiState(
    val tabs: List<BrowserTab> = emptyList(),
    val activeTabId: Long = 0,
    val addressText: String = "",
    val showTabSwitcher: Boolean = false,
    val suggestions: List<HistoryEntry> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val desktopMode: Boolean = false,
    val javaScriptEnabled: Boolean = true,
    val darkMode: Boolean = true,
    val safeSearch: Boolean = false,
    val message: String? = null,
) {
    val activeTab: BrowserTab? get() = tabs.firstOrNull { it.id == activeTabId }
    val isCurrentBookmarked: Boolean
        get() = activeTab?.url?.let { url -> bookmarks.any { it.url == url } } == true
}

/**
 * Tab, bookmark and history bookkeeping for the browser.
 *
 * Only one `WebView` is ever alive; switching tabs saves the outgoing tab's
 * state into [savedStates] and restores the incoming one. That keeps memory flat
 * no matter how many tabs are open, and keeps `WebView` out of the ViewModel, so
 * no Activity context is retained across rotation.
 */
class BrowserViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(BrowserUiState())
    val state: StateFlow<BrowserUiState> = _state.asStateFlow()

    /** Per-tab `WebView.saveState` bundles, keyed by tab id. */
    val savedStates = mutableMapOf<Long, Bundle>()

    private var nextId = 1L

    init {
        viewModelScope.launch {
            val settings = container.settings.current()
            val first = BrowserTab(id = nextId++, url = settings.browserHomepage)
            _state.update {
                it.copy(
                    tabs = listOf(first),
                    activeTabId = first.id,
                    addressText = first.url,
                    searchEngine = settings.browserSearchEngine,
                    desktopMode = settings.browserDesktopMode,
                    javaScriptEnabled = settings.browserJavaScript,
                    darkMode = settings.browserDarkMode,
                    safeSearch = settings.browserSafeSearch,
                )
            }
        }
        viewModelScope.launch {
            container.browserStore.bookmarks.collect { list -> _state.update { it.copy(bookmarks = list) } }
        }
        viewModelScope.launch {
            container.browserStore.history.collect { list -> _state.update { it.copy(history = list) } }
        }
    }

    // ------------------------------------------------------------------ tabs

    fun newTab(url: String? = null) {
        viewModelScope.launch {
            val home = url ?: container.settings.current().browserHomepage
            val tab = BrowserTab(id = nextId++, url = home)
            _state.update {
                it.copy(
                    tabs = it.tabs + tab,
                    activeTabId = tab.id,
                    addressText = tab.url,
                    showTabSwitcher = false,
                )
            }
        }
    }

    fun selectTab(id: Long) = _state.update { current ->
        val tab = current.tabs.firstOrNull { it.id == id } ?: return@update current
        current.copy(activeTabId = id, addressText = tab.url, showTabSwitcher = false)
    }

    fun closeTab(id: Long) {
        savedStates.remove(id)
        _state.update { current ->
            val remaining = current.tabs.filterNot { it.id == id }
            when {
                remaining.isEmpty() -> current.copy(tabs = emptyList(), activeTabId = 0, addressText = "")
                current.activeTabId == id -> {
                    val next = remaining.last()
                    current.copy(tabs = remaining, activeTabId = next.id, addressText = next.url)
                }
                else -> current.copy(tabs = remaining)
            }
        }
        if (_state.value.tabs.isEmpty()) newTab()
    }

    fun closeAllTabs() {
        savedStates.clear()
        _state.update { it.copy(tabs = emptyList(), activeTabId = 0, showTabSwitcher = false) }
        newTab()
    }

    fun toggleTabSwitcher() = _state.update { it.copy(showTabSwitcher = !it.showTabSwitcher) }

    // ------------------------------------------------------------ navigation

    fun setAddressText(text: String) {
        _state.update {
            it.copy(
                addressText = text,
                suggestions = container.browserStore.suggestions(text),
            )
        }
    }

    fun setSafeSearch(enabled: Boolean) {
        _state.update { it.copy(safeSearch = enabled) }
        viewModelScope.launch { container.settings.setBrowserSafeSearch(enabled) }
    }

    /** Resolve what the user typed and point the active tab at it. */
    fun submitAddress(input: String = _state.value.addressText): String {
        val target = UrlUtils.toUrlOrSearch(
            input = input,
            engine = _state.value.searchEngine,
            safeSearch = _state.value.safeSearch,
        )
        updateActiveTab { it.copy(url = target, isLoading = true, progress = 0) }
        _state.update { it.copy(addressText = target, suggestions = emptyList()) }
        return target
    }

    fun onPageStarted(url: String) {
        updateActiveTab { it.copy(url = url, isLoading = true, progress = 0) }
        _state.update { it.copy(addressText = url) }
    }

    fun onProgress(progress: Int) = updateActiveTab { it.copy(progress = progress) }

    fun onPageFinished(url: String, title: String, canGoBack: Boolean, canGoForward: Boolean) {
        updateActiveTab {
            it.copy(
                url = url,
                title = title,
                isLoading = false,
                progress = 100,
                canGoBack = canGoBack,
                canGoForward = canGoForward,
            )
        }
        _state.update { it.copy(addressText = url) }
        viewModelScope.launch {
            if (container.settings.current().browserSaveHistory) {
                container.browserStore.recordVisit(title, url)
            }
        }
    }

    fun toggleBookmark() {
        val tab = _state.value.activeTab ?: return
        container.browserStore.toggleBookmark(tab.title.ifBlank { tab.url }, tab.url)
    }

    fun removeBookmark(url: String) = container.browserStore.removeBookmark(url)

    fun clearHistory() {
        container.browserStore.clearHistory()
        _state.update { it.copy(message = "Riwayat dihapus") }
    }

    fun removeHistory(url: String) = container.browserStore.removeHistory(url)

    fun setDesktopMode(enabled: Boolean) {
        _state.update { it.copy(desktopMode = enabled) }
        viewModelScope.launch { container.settings.setBrowserDesktopMode(enabled) }
    }

    fun setJavaScript(enabled: Boolean) {
        _state.update { it.copy(javaScriptEnabled = enabled) }
        viewModelScope.launch { container.settings.setBrowserJavaScript(enabled) }
    }

    fun setDarkMode(enabled: Boolean) {
        _state.update { it.copy(darkMode = enabled) }
        viewModelScope.launch { container.settings.setBrowserDarkMode(enabled) }
    }

    fun notify(message: String) = _state.update { it.copy(message = message) }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    private fun updateActiveTab(transform: (BrowserTab) -> BrowserTab) = _state.update { current ->
        current.copy(
            tabs = current.tabs.map { if (it.id == current.activeTabId) transform(it) else it }
        )
    }
}
