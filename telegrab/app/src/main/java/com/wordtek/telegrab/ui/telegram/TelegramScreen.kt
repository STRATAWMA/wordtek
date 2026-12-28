package com.wordtek.telegrab.ui.telegram

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wordtek.telegrab.TeleGrabApp
import com.wordtek.telegrab.download.DownloadService
import com.wordtek.telegrab.tdlib.TdAuthState
import com.wordtek.telegrab.tdlib.TdConnectionState

/**
 * Host for the Telegram tab: the login flow until the session is ready, then the
 * two-step "pick chats -> pick files" flow.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelegramScreen(
    viewModel: TelegramViewModel,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val container = remember(context) { (context.applicationContext as TeleGrabApp).container }
    val queueStats by container.downloadEngine.stats.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    var tab by rememberSaveable { mutableIntStateOf(0) }

    // Jump to the results tab as soon as a scan starts producing something.
    LaunchedEffect(state.scanning) {
        if (state.scanning) tab = 1
    }

    LaunchedEffect(state.notice) {
        state.notice?.let { message ->
            snackbar.showSnackbar(message)
            viewModel.dismissNotice()
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Telegram")
                        if (state.isLoggedIn) {
                            Text(
                                text = connectionLabel(state.connection),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    if (state.isLoggedIn) {
                        IconButton(
                            onClick = { viewModel.loadChats() },
                            enabled = !state.loadingChats,
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Muat ulang chat")
                        }
                        IconButton(onClick = onOpenQueue) {
                            BadgedBox(
                                badge = {
                                    if (queueStats.total > 0) {
                                        Badge { Text("${queueStats.remaining}") }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Download, contentDescription = "Antrean unduhan")
                            }
                        }
                        IconButton(onClick = { viewModel.logOut() }) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Keluar")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            if (state.auth !is TdAuthState.Ready) {
                AuthContent(
                    state = state.auth,
                    onPhone = viewModel::submitPhone,
                    onCode = viewModel::submitCode,
                    onPassword = viewModel::submitPassword,
                    onEmail = viewModel::submitEmail,
                    onEmailCode = viewModel::submitEmailCode,
                    onResend = viewModel::resendCode,
                    onUseQr = viewModel::useQrLogin,
                    onRetry = viewModel::start,
                )
            } else {
                Column(Modifier.fillMaxSize()) {
                    TabRow(selectedTabIndex = tab) {
                        Tab(
                            selected = tab == 0,
                            onClick = { tab = 0 },
                            text = {
                                Text(
                                    if (state.selectedChatIds.isEmpty()) {
                                        "Pilih chat"
                                    } else {
                                        "Chat (${state.selectedChatIds.size})"
                                    }
                                )
                            },
                        )
                        Tab(
                            selected = tab == 1,
                            onClick = { tab = 1 },
                            text = {
                                Text(
                                    if (state.items.isEmpty()) {
                                        "Hasil"
                                    } else {
                                        "Hasil (${state.items.size})"
                                    }
                                )
                            },
                        )
                    }

                    when (tab) {
                        0 -> ChatPickerContent(
                            state = state,
                            onQueryChange = viewModel::setChatQuery,
                            onCategoryChange = viewModel::setCategoryFilter,
                            onToggleChat = viewModel::toggleChat,
                            onSelectAll = viewModel::selectAllVisibleChats,
                            onClearSelection = viewModel::clearChatSelection,
                            onToggleFilter = viewModel::toggleFilter,
                            onCriteriaChange = viewModel::setCriteria,
                            onStartScan = viewModel::startScan,
                        )

                        else -> MediaListContent(
                            state = state,
                            onToggleItem = viewModel::toggleItem,
                            onSelectAll = viewModel::selectAllItems,
                            onSelectKind = viewModel::selectByKind,
                            onClearSelection = viewModel::clearItemSelection,
                            onStopScan = viewModel::stopScan,
                            onDownloadSelected = {
                                val count = viewModel.enqueueSelected()
                                if (count > 0) {
                                    DownloadService.ensureRunning(context)
                                    onOpenQueue()
                                }
                            },
                            onDownloadAll = {
                                val count = viewModel.enqueueAll()
                                if (count > 0) {
                                    DownloadService.ensureRunning(context)
                                    onOpenQueue()
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun connectionLabel(state: TdConnectionState): String = state.label
