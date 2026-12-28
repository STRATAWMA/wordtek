package com.wordtek.telegrab.ui.network

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wordtek.telegrab.AppContainer
import com.wordtek.telegrab.network.ProxyConfig
import com.wordtek.telegrab.network.ProxyKind
import com.wordtek.telegrab.network.ProxyLinkParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProxyUiState(
    val proxies: List<ProxyConfig> = emptyList(),
    val activeId: Int = 0,
    val testing: Boolean = false,
    val message: String? = null,
) {
    val active: ProxyConfig? get() = proxies.firstOrNull { it.tdProxyId == activeId }
    /** The HTTP proxy in use, which is the only kind WebView can be pointed at. */
    val activeHttpProxy: ProxyConfig?
        get() = active?.takeIf { it.kind == ProxyKind.HTTP }
}

/** Add, measure and switch proxies. Nothing here ships with a server list. */
class ProxyViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(ProxyUiState())
    val state: StateFlow<ProxyUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { container.proxyRepository.refresh() }
        viewModelScope.launch {
            container.proxyRepository.proxies.collect { list ->
                _state.update { it.copy(proxies = list) }
            }
        }
        viewModelScope.launch {
            container.proxyRepository.activeId.collect { id ->
                _state.update { it.copy(activeId = id) }
            }
        }
    }

    /** Add from a pasted link; the parser decides which protocol it is. */
    fun addFromLink(link: String) = viewModelScope.launch {
        val parsed = ProxyLinkParser.parse(link)
        if (parsed == null) {
            _state.update {
                it.copy(
                    message = "Tautan tidak dikenali. Contoh yang didukung: " +
                        "tg://proxy?server=…&port=…&secret=…, socks5://host:1080, " +
                        "http://host:3128, atau host:port.",
                )
            }
            return@launch
        }
        container.proxyRepository.add(parsed)
            .onSuccess { added ->
                _state.update { it.copy(message = "Proxy ${added.displayName} ditambahkan") }
            }
            .onFailure { error ->
                _state.update { it.copy(message = error.message ?: "Gagal menambah proxy") }
            }
    }

    fun enable(proxyId: Int) = viewModelScope.launch {
        container.proxyRepository.enable(proxyId)
    }

    fun disable() = viewModelScope.launch {
        container.proxyRepository.disable()
        _state.update { it.copy(message = "Kembali ke koneksi langsung") }
    }

    fun remove(proxyId: Int) = viewModelScope.launch {
        container.proxyRepository.remove(proxyId)
    }

    /** Measure everything, then switch to whichever answered quickest. */
    fun testAndUseFastest() = viewModelScope.launch {
        if (_state.value.proxies.isEmpty()) {
            _state.update { it.copy(message = "Belum ada proxy. Tambahkan dulu lewat tautan.") }
            return@launch
        }
        _state.update { it.copy(testing = true, message = null) }
        val best = container.proxyRepository.enableFastest()
        _state.update {
            it.copy(
                testing = false,
                message = best?.let { proxy ->
                    "Tercepat: ${proxy.displayName} (${proxy.pingLabel})"
                } ?: "Tidak ada proxy yang menjawab",
            )
        }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }
}
