package com.wordtek.telegrab.ui.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.content.Context
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.webkit.ProxyController
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.wordtek.telegrab.TeleGrabApp
import com.wordtek.telegrab.browser.UrlUtils
import com.wordtek.telegrab.network.ProxyKind
import com.wordtek.telegrab.download.FileSaver
import com.wordtek.telegrab.ui.common.EmptyState

/**
 * Hosts the view a page hands over when its video goes full screen.
 *
 * HTML5 players ask for full screen through `WebChromeClient.onShowCustomView`;
 * with no implementation the button simply does nothing, which is what happened
 * before. The view is attached to the Activity's own content frame rather than
 * to the composition, so it covers the bottom bar and the address bar without
 * the Compose layout having to know about it.
 */
private class FullscreenHost(private val activity: Activity?) {

    private var customView: View? = null
    private var callback: WebChromeClient.CustomViewCallback? = null
    private var previousOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

    val isShowing: Boolean get() = customView != null

    fun show(view: View, cb: WebChromeClient.CustomViewCallback) {
        val host = activity ?: run { cb.onCustomViewHidden(); return }
        if (customView != null) {
            // Only one video can own the screen; refuse the second politely.
            cb.onCustomViewHidden()
            return
        }
        customView = view
        callback = cb
        previousOrientation = host.requestedOrientation

        (host.window.decorView as? ViewGroup)?.addView(
            view,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        host.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        WindowInsetsControllerCompat(host.window, view).apply {
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    fun hide() {
        val host = activity ?: return
        val view = customView ?: return
        (host.window.decorView as? ViewGroup)?.removeView(view)
        customView = null
        callback?.onCustomViewHidden()
        callback = null
        host.requestedOrientation = previousOrientation
        WindowInsetsControllerCompat(host.window, host.window.decorView)
            .show(WindowInsetsCompat.Type.systemBars())
    }
}

/** Walk the context wrappers Compose may be hosted in to reach the Activity. */
private fun android.content.Context.findActivity(): Activity? {
    var current: android.content.Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

private const val DESKTOP_UA =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/120.0.0.0 Safari/537.36"

/**
 * A tabbed browser on top of the system WebView.
 *
 * Only one `WebView` exists; switching tabs saves and restores its state, which
 * keeps memory flat however many tabs are open. Page downloads are handed to the
 * platform [DownloadManager] — it already does resumable HTTP with system
 * notifications — and land in the same `Download/TeleGrab` folder the Telegram
 * queue writes to.
 */
@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(viewModel: BrowserViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var webView by remember { mutableStateOf<WebView?>(null) }
    val fullscreen = remember(context) { FullscreenHost(context.findActivity()) }
    val proxies = remember(context) {
        (context.applicationContext as TeleGrabApp).container.proxyRepository
    }
    val activeProxy by proxies.proxies.collectAsStateWithLifecycle()
    val activeProxyId by proxies.activeId.collectAsStateWithLifecycle()
    var fullscreenActive by remember { mutableStateOf(false) }
    var showBookmarks by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var addressFocused by remember { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.dismissMessage()
        }
    }

    // WebView can only be pointed at an HTTP proxy; SOCKS and MTProto are not
    // supported by the platform, so those stay Telegram-only.
    LaunchedEffect(activeProxyId, activeProxy) {
        val http = activeProxy
            .firstOrNull { it.tdProxyId == activeProxyId && it.kind == ProxyKind.HTTP }
        applyWebViewProxy(http?.let { "${it.server}:${it.port}" })
    }

    // Switching tabs: stash the outgoing page, restore the incoming one.
    LaunchedEffect(state.activeTabId) {
        val view = webView ?: return@LaunchedEffect
        val tab = state.activeTab ?: return@LaunchedEffect
        val saved = viewModel.savedStates[tab.id]
        if (saved != null) {
            view.restoreState(saved)
        } else {
            view.loadUrl(tab.url)
        }
    }

    // Leaving full screen takes priority over page history.
    BackHandler(enabled = fullscreenActive || webView?.canGoBack() == true) {
        if (fullscreenActive) {
            fullscreen.hide()
            fullscreenActive = false
        } else {
            webView?.goBack()
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            // Address bar.
            Surface(tonalElevation = 2.dp) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = state.addressText,
                            onValueChange = viewModel::setAddressText,
                            placeholder = { Text("Cari atau ketik alamat") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { addressFocused = it.isFocused },
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                imeAction = androidx.compose.ui.text.input.ImeAction.Go,
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri,
                            ),
                            keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                                onGo = {
                                    val target = viewModel.submitAddress()
                                    webView?.loadUrl(target)
                                    addressFocused = false
                                }
                            ),
                        )
                        IconButton(onClick = { viewModel.toggleBookmark() }) {
                            Icon(
                                imageVector = if (state.isCurrentBookmarked) {
                                    Icons.Default.Bookmark
                                } else {
                                    Icons.Default.BookmarkBorder
                                },
                                contentDescription = "Markah",
                            )
                        }
                    }

                    val progress = state.activeTab?.progress ?: 0
                    if (state.activeTab?.isLoading == true && progress in 1..99) {
                        LinearProgressIndicator(
                            progress = { progress / 100f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (addressFocused && state.suggestions.isNotEmpty()) {
                        state.suggestions.take(5).forEach { suggestion ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                TextButton(
                                    onClick = {
                                        val target = viewModel.submitAddress(suggestion.url)
                                        webView?.loadUrl(target)
                                        addressFocused = false
                                    }
                                ) {
                                    Text(
                                        suggestion.title.ifBlank { suggestion.url },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }

            Box(Modifier.weight(1f)) {
                if (state.tabs.isEmpty()) {
                    EmptyState(
                        icon = Icons.Default.Tab,
                        title = "Tidak ada tab terbuka",
                        description = "Tekan + di bawah untuk membuka tab baru.",
                    )
                } else {
                    AndroidView(
                        factory = { ctx ->
                            createWebView(
                                context = ctx,
                                onPageStarted = viewModel::onPageStarted,
                                onProgress = viewModel::onProgress,
                                onPageFinished = viewModel::onPageFinished,
                                onEnterFullscreen = { view, cb ->
                                    fullscreen.show(view, cb)
                                    fullscreenActive = fullscreen.isShowing
                                },
                                onExitFullscreen = {
                                    fullscreen.hide()
                                    fullscreenActive = false
                                },
                                onDownload = { url, userAgent, mimeType, contentDisposition ->
                                    enqueueSystemDownload(
                                        context = ctx,
                                        url = url,
                                        userAgent = userAgent,
                                        mimeType = mimeType,
                                        contentDisposition = contentDisposition,
                                        onResult = viewModel::notify,
                                    )
                                },
                            ).also { created ->
                                webView = created
                                state.activeTab?.let { created.loadUrl(it.url) }
                            }
                        },
                        update = { view ->
                            view.settings.javaScriptEnabled = state.javaScriptEnabled
                            view.settings.userAgentString =
                                if (state.desktopMode) DESKTOP_UA else null
                            view.settings.useWideViewPort = state.desktopMode
                            view.settings.loadWithOverviewMode = state.desktopMode
                            applyDarkMode(view, state.darkMode)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Bottom controls.
            Surface(tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { webView?.goBack() },
                        enabled = state.activeTab?.canGoBack == true,
                    ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Mundur") }

                    IconButton(
                        onClick = { webView?.goForward() },
                        enabled = state.activeTab?.canGoForward == true,
                    ) { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Maju") }

                    IconButton(onClick = { webView?.reload() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Muat ulang")
                    }

                    IconButton(
                        onClick = {
                            val target = viewModel.submitAddress(
                                state.activeTab?.url.orEmpty().ifBlank { "about:blank" }
                            )
                            webView?.loadUrl(target)
                        }
                    ) { Icon(Icons.Default.Home, contentDescription = "Beranda") }

                    IconButton(onClick = { viewModel.toggleTabSwitcher() }) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Tab, contentDescription = "Tab")
                            Text(
                                "${state.tabs.size}",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }

                    IconButton(onClick = { showBookmarks = true }) {
                        Icon(Icons.Default.Bookmark, contentDescription = "Daftar markah")
                    }

                    IconButton(onClick = { showHistory = true }) {
                        Icon(Icons.Default.History, contentDescription = "Riwayat")
                    }
                }
            }
        }
    }

    if (state.showTabSwitcher) {
        ModalBottomSheet(onDismissRequest = { viewModel.toggleTabSwitcher() }) {
            Column(Modifier.padding(bottom = 24.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Tab terbuka", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { viewModel.closeAllTabs() }) { Text("Tutup semua") }
                    IconButton(
                        onClick = {
                            // Save the current page before a new tab takes the WebView.
                            webView?.let { view ->
                                state.activeTab?.let { tab ->
                                    val bundle = android.os.Bundle()
                                    view.saveState(bundle)
                                    viewModel.savedStates[tab.id] = bundle
                                }
                            }
                            viewModel.newTab()
                        }
                    ) { Icon(Icons.Default.Add, contentDescription = "Tab baru") }
                }
                HorizontalDivider()
                LazyColumn {
                    items(state.tabs, key = { it.id }) { tab ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                TextButton(
                                    onClick = {
                                        webView?.let { view ->
                                            state.activeTab?.let { current ->
                                                val bundle = android.os.Bundle()
                                                view.saveState(bundle)
                                                viewModel.savedStates[current.id] = bundle
                                            }
                                        }
                                        viewModel.selectTab(tab.id)
                                    }
                                ) {
                                    Text(
                                        tab.title.ifBlank { UrlUtils.displayHost(tab.url) },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            IconButton(onClick = { viewModel.closeTab(tab.id) }) {
                                Icon(Icons.Default.Close, contentDescription = "Tutup tab")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBookmarks) {
        ModalBottomSheet(onDismissRequest = { showBookmarks = false }) {
            Column(Modifier.padding(bottom = 24.dp)) {
                Text(
                    "Markah",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(16.dp),
                )
                HorizontalDivider()
                if (state.bookmarks.isEmpty()) {
                    Text(
                        "Belum ada markah.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                } else {
                    LazyColumn {
                        items(state.bookmarks, key = { it.url }) { bookmark ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(
                                    onClick = {
                                        val target = viewModel.submitAddress(bookmark.url)
                                        webView?.loadUrl(target)
                                        showBookmarks = false
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        bookmark.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(onClick = { viewModel.removeBookmark(bookmark.url) }) {
                                    Icon(Icons.Default.Close, contentDescription = "Hapus markah")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showHistory) {
        ModalBottomSheet(onDismissRequest = { showHistory = false }) {
            Column(Modifier.padding(bottom = 24.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Riwayat", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { viewModel.clearHistory() }) { Text("Hapus semua") }
                }
                HorizontalDivider()
                if (state.history.isEmpty()) {
                    Text(
                        "Riwayat kosong.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                } else {
                    LazyColumn {
                        items(state.history, key = { it.url + it.visitedAt }) { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(
                                    onClick = {
                                        val target = viewModel.submitAddress(entry.url)
                                        webView?.loadUrl(target)
                                        showHistory = false
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Column {
                                        Text(
                                            entry.title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            UrlUtils.displayHost(entry.url),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                IconButton(onClick = { viewModel.removeHistory(entry.url) }) {
                                    Icon(Icons.Default.Close, contentDescription = "Hapus")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webView?.let { view ->
                view.stopLoading()
                view.destroy()
            }
            webView = null
            scope.coroutineContext
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createWebView(
    context: Context,
    onPageStarted: (String) -> Unit,
    onProgress: (Int) -> Unit,
    onPageFinished: (String, String, Boolean, Boolean) -> Unit,
    onEnterFullscreen: (View, WebChromeClient.CustomViewCallback) -> Unit,
    onExitFullscreen: () -> Unit,
    onDownload: (String, String, String, String) -> Unit,
): WebView = WebView(context).apply {
    settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        loadsImagesAutomatically = true
        mediaPlaybackRequiresUserGesture = true
        setSupportZoom(true)
        builtInZoomControls = true
        displayZoomControls = false
        cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
        // Local file access stays off: a page should not be able to read the card.
        allowFileAccess = false
        allowContentAccess = false
    }
    CookieManager.getInstance().setAcceptCookie(true)
    CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)

    webViewClient = object : WebViewClient() {
        override fun onPageStarted(
            view: WebView?,
            url: String?,
            favicon: android.graphics.Bitmap?,
        ) {
            url?.let(onPageStarted)
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            onPageFinished(
                url.orEmpty(),
                view?.title.orEmpty(),
                view?.canGoBack() == true,
                view?.canGoForward() == true,
            )
        }

        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest?,
        ): Boolean {
            val url = request?.url?.toString() ?: return false
            // Keep http(s) inside the app; hand intent:, mailto:, tel: to the system.
            return if (url.startsWith("http://") || url.startsWith("https://")) {
                false
            } else {
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW, request.url)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
                true
            }
        }
    }

    webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            onProgress(newProgress)
        }

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            onEnterFullscreen(view, callback)
        }

        override fun onHideCustomView() {
            onExitFullscreen()
        }
    }

    setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
        onDownload(url, userAgent, mimeType, contentDisposition)
    }
}

/**
 * Point WebView at [hostAndPort], or back to a direct connection when null.
 *
 * Only HTTP proxies: the platform's proxy override understands nothing else, so
 * a SOCKS or MTProto proxy keeps working for Telegram while the browser goes
 * direct, rather than silently appearing to be proxied when it is not.
 */
private fun applyWebViewProxy(hostAndPort: String?) {
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) return
    val controller = ProxyController.getInstance()
    val executor = java.util.concurrent.Executor { it.run() }
    runCatching {
        if (hostAndPort == null) {
            controller.clearProxyOverride(executor) {}
        } else {
            val config = androidx.webkit.ProxyConfig.Builder()
                .addProxyRule(hostAndPort)
                .addDirect()
                .build()
            controller.setProxyOverride(config, executor) {}
        }
    }
}

/** Honour the app's dark setting inside web content where the WebView supports it. */
private fun applyDarkMode(view: WebView, enabled: Boolean) {
    runCatching {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(view.settings, enabled)
        }
    }
}

/**
 * Hand a page download to the platform download manager.
 *
 * It already does resumable HTTP with cookies and a system notification, so
 * reimplementing it on top of the Telegram queue would be strictly worse; the
 * files still land in the same folder.
 */
private fun enqueueSystemDownload(
    context: Context,
    url: String,
    userAgent: String,
    mimeType: String,
    contentDisposition: String,
    onResult: (String) -> Unit,
) {
    runCatching {
        val fileName = android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType)
        val request = DownloadManager.Request(android.net.Uri.parse(url)).apply {
            setMimeType(mimeType)
            addRequestHeader("User-Agent", userAgent)
            addRequestHeader("Cookie", CookieManager.getInstance().getCookie(url).orEmpty())
            setTitle(fileName)
            setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
            )
            setDestinationInExternalPublicDir(
                Environment.DIRECTORY_DOWNLOADS,
                "${FileSaver.APP_FOLDER}/$fileName",
            )
        }
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        manager.enqueue(request)
        onResult("Mengunduh $fileName ke Download/${FileSaver.APP_FOLDER}")
    }.onFailure {
        onResult("Gagal mengunduh: ${it.message}")
    }
}
