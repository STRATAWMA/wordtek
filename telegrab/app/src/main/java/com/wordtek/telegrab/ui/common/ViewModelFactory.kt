package com.wordtek.telegrab.ui.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.wordtek.telegrab.AppContainer
import com.wordtek.telegrab.ui.browser.BrowserViewModel
import com.wordtek.telegrab.ui.dedupe.DedupeViewModel
import com.wordtek.telegrab.ui.explorer.ExplorerViewModel
import com.wordtek.telegrab.ui.network.ProxyViewModel
import com.wordtek.telegrab.ui.settings.SettingsViewModel
import com.wordtek.telegrab.ui.telegram.TelegramViewModel

/** Supplies view models with the app's [AppContainer]. */
class AppViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val instance: ViewModel = when {
            modelClass.isAssignableFrom(TelegramViewModel::class.java) -> TelegramViewModel(container)
            modelClass.isAssignableFrom(ExplorerViewModel::class.java) -> ExplorerViewModel(container)
            modelClass.isAssignableFrom(DedupeViewModel::class.java) -> DedupeViewModel(container)
            modelClass.isAssignableFrom(BrowserViewModel::class.java) -> BrowserViewModel(container)
            modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(container)
            modelClass.isAssignableFrom(ProxyViewModel::class.java) -> ProxyViewModel(container)
            else -> throw IllegalArgumentException("ViewModel tidak dikenal: ${modelClass.name}")
        }
        return instance as T
    }
}
