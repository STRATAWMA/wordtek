package com.wordtek.telegrab.ui.telegram

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wordtek.telegrab.AppContainer
import com.wordtek.telegrab.data.ChatCategory
import com.wordtek.telegrab.data.ChatSummary
import com.wordtek.telegrab.data.MediaFilter
import com.wordtek.telegrab.data.MediaItem
import com.wordtek.telegrab.data.ScanCriteria
import com.wordtek.telegrab.data.ScanEvent
import com.wordtek.telegrab.tdlib.TdAuthState
import com.wordtek.telegrab.tdlib.TdConnectionState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything the Telegram tab renders. */
data class TelegramUiState(
    val auth: TdAuthState = TdAuthState.Idle,
    val connection: TdConnectionState = TdConnectionState.UNKNOWN,
    val chats: List<ChatSummary> = emptyList(),
    val loadingChats: Boolean = false,
    val chatQuery: String = "",
    val categoryFilter: ChatCategory? = null,
    val selectedChatIds: Set<Long> = emptySet(),
    val criteria: ScanCriteria = ScanCriteria(),
    val scanning: Boolean = false,
    val scanStatus: String = "",
    val scannedChats: Int = 0,
    val totalChatsToScan: Int = 0,
    val items: List<MediaItem> = emptyList(),
    val selectedItemKeys: Set<String> = emptySet(),
    val notice: String? = null,
) {
    /** Chat list after the search box and the category chips. */
    val visibleChats: List<ChatSummary>
        get() = chats.filter { chat ->
            (categoryFilter == null || chat.category == categoryFilter) &&
                (chatQuery.isBlank() || chat.title.contains(chatQuery.trim(), ignoreCase = true))
        }

    val selectedItems: List<MediaItem>
        get() = items.filter { it.key in selectedItemKeys }

    val selectedBytes: Long get() = selectedItems.sumOf { it.size }

    val isLoggedIn: Boolean get() = auth is TdAuthState.Ready
}

/**
 * Drives login, chat discovery and the media scan.
 *
 * The scan is deliberately a cancellable [Job] held here rather than in the
 * composition: a sweep over a large group can take minutes, and it has to
 * survive the user switching tabs.
 */
class TelegramViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(TelegramUiState())
    val state: StateFlow<TelegramUiState> = _state.asStateFlow()

    private var scanJob: Job? = null

    init {
        viewModelScope.launch {
            combine(
                container.telegramClient.authState,
                container.telegramClient.connectionState,
            ) { auth, connection -> auth to connection }
                .collect { (auth, connection) ->
                    val wasLoggedIn = _state.value.isLoggedIn
                    _state.update { it.copy(auth = auth, connection = connection) }
                    // Load the chat list the moment the session becomes usable.
                    if (!wasLoggedIn && auth is TdAuthState.Ready) loadChats()
                }
        }
        start()
    }

    /** Boot TDLib with whatever credentials are configured. */
    fun start() {
        viewModelScope.launch {
            val settings = container.settings.current()
            container.telegramClient.start(settings.apiId, settings.apiHash)
        }
    }

    // ------------------------------------------------------------------ auth

    fun submitPhone(phone: String) = viewModelScope.launch {
        container.telegramClient.setPhoneNumber(phone)
    }

    fun submitCode(code: String) = viewModelScope.launch {
        container.telegramClient.checkCode(code)
    }

    fun submitPassword(password: String) = viewModelScope.launch {
        container.telegramClient.checkPassword(password)
    }

    fun submitEmail(email: String) = viewModelScope.launch {
        container.telegramClient.setEmailAddress(email)
    }

    fun submitEmailCode(code: String) = viewModelScope.launch {
        container.telegramClient.checkEmailCode(code)
    }

    fun resendCode() = viewModelScope.launch { container.telegramClient.resendCode() }

    fun useQrLogin() = viewModelScope.launch { container.telegramClient.requestQrCodeLogin() }

    fun logOut() = viewModelScope.launch {
        stopScan()
        _state.update {
            it.copy(chats = emptyList(), items = emptyList(), selectedChatIds = emptySet(), selectedItemKeys = emptySet())
        }
        container.telegramClient.logOut()
    }

    // ------------------------------------------------------------------ chats

    fun loadChats() {
        if (_state.value.loadingChats) return
        viewModelScope.launch {
            _state.update { it.copy(loadingChats = true, notice = null) }
            runCatching {
                container.chatRepository.loadAllChats { found ->
                    _state.update { it.copy(scanStatus = "Memuat chat… ($found)") }
                }
            }.onSuccess { chats ->
                _state.update { it.copy(chats = chats, loadingChats = false, scanStatus = "") }
            }.onFailure { e ->
                _state.update {
                    it.copy(
                        loadingChats = false,
                        scanStatus = "",
                        notice = e.message ?: "Gagal memuat daftar chat",
                    )
                }
            }
        }
    }

    fun setChatQuery(query: String) = _state.update { it.copy(chatQuery = query) }

    fun setCategoryFilter(category: ChatCategory?) = _state.update { it.copy(categoryFilter = category) }

    fun toggleChat(chatId: Long) = _state.update { current ->
        val selected = current.selectedChatIds.toMutableSet()
        if (!selected.add(chatId)) selected.remove(chatId)
        current.copy(selectedChatIds = selected)
    }

    fun selectAllVisibleChats() = _state.update { current ->
        val visible = current.visibleChats.map { it.id }.toSet()
        val allSelected = visible.isNotEmpty() && current.selectedChatIds.containsAll(visible)
        current.copy(
            selectedChatIds = if (allSelected) {
                current.selectedChatIds - visible
            } else {
                current.selectedChatIds + visible
            }
        )
    }

    fun clearChatSelection() = _state.update { it.copy(selectedChatIds = emptySet()) }

    // ------------------------------------------------------------------- scan

    fun setCriteria(criteria: ScanCriteria) = _state.update { it.copy(criteria = criteria) }

    fun toggleFilter(filter: MediaFilter) = _state.update { current ->
        val filters = current.criteria.filters.toMutableSet()
        if (!filters.add(filter)) filters.remove(filter)
        current.copy(criteria = current.criteria.copy(filters = filters))
    }

    fun startScan() {
        val current = _state.value
        val chats = current.chats.filter { it.id in current.selectedChatIds }
        if (chats.isEmpty() || current.criteria.filters.isEmpty()) return

        scanJob?.cancel()
        _state.update {
            it.copy(
                items = emptyList(),
                selectedItemKeys = emptySet(),
                scanning = true,
                scannedChats = 0,
                totalChatsToScan = chats.size,
                scanStatus = "Menyiapkan…",
                notice = null,
            )
        }

        scanJob = viewModelScope.launch {
            container.mediaRepository.scan(chats, current.criteria).collect { event ->
                when (event) {
                    is ScanEvent.Started ->
                        _state.update { it.copy(totalChatsToScan = event.chatCount) }

                    is ScanEvent.ChatStarted -> _state.update {
                        it.copy(
                            scannedChats = event.index,
                            scanStatus = "Memindai ${event.chat.title} (${event.index}/${event.total})",
                        )
                    }

                    is ScanEvent.Found -> _state.update { state ->
                        // Keep selection stable while results stream in.
                        state.copy(items = state.items + event.items)
                    }

                    is ScanEvent.ChatSkipped -> _state.update {
                        it.copy(notice = "${event.chat.title}: ${event.reason}")
                    }

                    is ScanEvent.Throttled -> _state.update {
                        it.copy(scanStatus = "Dibatasi Telegram, menunggu ${event.seconds} detik…")
                    }

                    is ScanEvent.Failed -> _state.update {
                        it.copy(notice = buildString {
                            event.chat?.let { chat -> append(chat.title).append(": ") }
                            append(event.message)
                        })
                    }

                    is ScanEvent.Completed -> _state.update {
                        it.copy(
                            scanning = false,
                            scanStatus = if (event.found == 0) {
                                "Tidak ada media yang cocok"
                            } else {
                                "Selesai — ${event.found} berkas ditemukan"
                            },
                        )
                    }
                }
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        _state.update { it.copy(scanning = false, scanStatus = "Pemindaian dihentikan") }
    }

    // -------------------------------------------------------------- selection

    fun toggleItem(key: String) = _state.update { current ->
        val selected = current.selectedItemKeys.toMutableSet()
        if (!selected.add(key)) selected.remove(key)
        current.copy(selectedItemKeys = selected)
    }

    fun selectAllItems() = _state.update { current ->
        val all = current.items.map { it.key }.toSet()
        current.copy(
            selectedItemKeys = if (current.selectedItemKeys.containsAll(all) && all.isNotEmpty()) {
                emptySet()
            } else {
                all
            }
        )
    }

    fun selectByKind(filter: MediaFilter) = _state.update { current ->
        val keys = current.items.filter { it.filter == filter }.map { it.key }.toSet()
        current.copy(selectedItemKeys = current.selectedItemKeys + keys)
    }

    fun clearItemSelection() = _state.update { it.copy(selectedItemKeys = emptySet()) }

    /** Hand the current selection to the download queue. */
    fun enqueueSelected(): Int {
        val items = _state.value.selectedItems
        if (items.isEmpty()) return 0
        container.downloadEngine.enqueue(items)
        _state.update { it.copy(selectedItemKeys = emptySet()) }
        return items.size
    }

    fun enqueueAll(): Int {
        val items = _state.value.items
        if (items.isEmpty()) return 0
        container.downloadEngine.enqueue(items)
        return items.size
    }

    fun dismissNotice() = _state.update { it.copy(notice = null) }

    override fun onCleared() {
        scanJob?.cancel()
        super.onCleared()
    }
}
