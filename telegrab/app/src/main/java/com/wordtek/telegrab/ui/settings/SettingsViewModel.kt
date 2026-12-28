package com.wordtek.telegrab.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wordtek.telegrab.AppContainer
import com.wordtek.telegrab.data.AppSettings
import com.wordtek.telegrab.data.FolderLayout
import com.wordtek.telegrab.data.SearchEngine
import com.wordtek.telegrab.data.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Thin binding between the settings screen and [com.wordtek.telegrab.data.SettingsRepository]. */
class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settings.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val ledgerSize: Int get() = container.ledger.size

    /** True when MANAGE_EXTERNAL_STORAGE is held. */
    val hasAllFilesAccess: Boolean
        get() = container.fileExplorer.hasFullAccess()

    /** True when a superuser binary exists, so root mode is worth offering. */
    val rootAvailable: Boolean
        get() = container.fileExplorer.isRootAvailable()

    val tdlibAvailable: Boolean
        get() = com.wordtek.telegrab.tdlib.TdJsonBridge.available

    val tdlibError: String?
        get() = com.wordtek.telegrab.tdlib.TdJsonBridge.loadError

    fun saveApiCredentials(apiId: String, apiHash: String) = viewModelScope.launch {
        val id = apiId.trim().toIntOrNull()
        if (id == null || id <= 0 || apiHash.isBlank()) {
            _message.value = "api_id harus angka dan api_hash tidak boleh kosong"
            return@launch
        }
        container.settings.setApiCredentials(id, apiHash)
        _message.value = "Kredensial disimpan. Mulai ulang tab Telegram untuk memakainya."
    }

    fun setDownloadTree(uri: String) = viewModelScope.launch {
        container.settings.setDownloadTreeUri(uri)
        _message.value = if (uri.isBlank()) {
            "Kembali ke folder Download bawaan"
        } else {
            "Folder tujuan diperbarui"
        }
    }

    fun setFolderLayout(value: FolderLayout) = viewModelScope.launch {
        container.settings.setFolderLayout(value)
    }

    fun setConcurrency(value: Int) = viewModelScope.launch { container.settings.setConcurrency(value) }
    fun setWifiOnly(value: Boolean) = viewModelScope.launch { container.settings.setWifiOnly(value) }
    fun setSkipDuplicates(value: Boolean) = viewModelScope.launch { container.settings.setSkipDuplicates(value) }
    fun setRespectRestrictions(value: Boolean) = viewModelScope.launch {
        container.settings.setRespectRestrictions(value)
    }
    fun setMaxFileSizeMb(value: Int) = viewModelScope.launch { container.settings.setMaxFileSizeMb(value) }
    fun setHideFromGallery(value: Boolean) = viewModelScope.launch {
        container.settings.setHideFromGallery(value)
    }
    fun setUseRootAccess(value: Boolean) = viewModelScope.launch {
        container.settings.setUseRootAccess(value)
    }
    fun setThemeMode(value: ThemeMode) = viewModelScope.launch { container.settings.setThemeMode(value) }
    fun setDynamicColor(value: Boolean) = viewModelScope.launch { container.settings.setDynamicColor(value) }

    fun setBrowserHomepage(value: String) = viewModelScope.launch {
        container.settings.setBrowserHomepage(value)
    }
    fun setSearchEngine(value: SearchEngine) = viewModelScope.launch {
        container.settings.setBrowserSearchEngine(value)
    }
    fun setBrowserSaveHistory(value: Boolean) = viewModelScope.launch {
        container.settings.setBrowserSaveHistory(value)
    }
    fun setBrowserSafeSearch(value: Boolean) = viewModelScope.launch {
        container.settings.setBrowserSafeSearch(value)
    }
    fun setBrowserBlockPopups(value: Boolean) = viewModelScope.launch {
        container.settings.setBrowserBlockPopups(value)
    }

    fun setDedupeMinSizeKb(value: Int) = viewModelScope.launch {
        container.settings.setDedupeMinSizeKb(value)
    }
    fun setDedupeIncludeVideos(value: Boolean) = viewModelScope.launch {
        container.settings.setDedupeIncludeVideos(value)
    }
    fun setDedupeIncludeDocuments(value: Boolean) = viewModelScope.launch {
        container.settings.setDedupeIncludeDocuments(value)
    }

    /** Forget which files were already downloaded, so the next run fetches them again. */
    fun clearLedger() {
        container.ledger.clear()
        _message.value = "Catatan unduhan dikosongkan"
    }

    fun logOutTelegram() = viewModelScope.launch {
        container.telegramClient.logOut()
        _message.value = "Keluar dari Telegram"
    }

    fun dismissMessage() { _message.value = null }
}
