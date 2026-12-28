package com.wordtek.telegrab

import android.content.Context
import com.wordtek.telegrab.browser.BrowserStore
import com.wordtek.telegrab.data.ChatRepository
import com.wordtek.telegrab.data.MediaRepository
import com.wordtek.telegrab.data.SettingsRepository
import com.wordtek.telegrab.download.DownloadEngine
import com.wordtek.telegrab.download.DownloadLedger
import com.wordtek.telegrab.download.FileSaver
import com.wordtek.telegrab.explorer.DuplicateFinder
import com.wordtek.telegrab.explorer.FileExplorer
import com.wordtek.telegrab.network.ProxyRepository
import com.wordtek.telegrab.tdlib.TelegramClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/**
 * Hand-rolled dependency container.
 *
 * The graph is small and entirely process-scoped, so a plain lazy container is
 * clearer here than a DI framework and keeps the build free of annotation
 * processors.
 */
class AppContainer(private val context: Context) {

    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settings: SettingsRepository by lazy { SettingsRepository(context) }

    val fileSaver: FileSaver by lazy { FileSaver(context) }

    val ledger: DownloadLedger by lazy {
        DownloadLedger(File(context.filesDir, "download-ledger.json"))
    }

    val telegramClient: TelegramClient by lazy {
        TelegramClient(
            dataDir = context.filesDir,
            downloadDir = fileSaver.legacyRoot(),
        )
    }

    val chatRepository: ChatRepository by lazy { ChatRepository(telegramClient) }

    val mediaRepository: MediaRepository by lazy { MediaRepository(telegramClient) }

    val proxyRepository: ProxyRepository by lazy { ProxyRepository(telegramClient) }

    val downloadEngine: DownloadEngine by lazy {
        DownloadEngine(
            context = context,
            client = telegramClient,
            saver = fileSaver,
            ledger = ledger,
            settings = settings,
            scope = applicationScope,
        )
    }

    val fileExplorer: FileExplorer by lazy { FileExplorer(context) }

    val duplicateFinder: DuplicateFinder by lazy { DuplicateFinder() }

    val browserStore: BrowserStore by lazy {
        BrowserStore(File(context.filesDir, "browser-store.json"))
    }
}
