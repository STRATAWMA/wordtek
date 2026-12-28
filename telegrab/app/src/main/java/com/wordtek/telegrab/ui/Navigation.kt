package com.wordtek.telegrab.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

/** The five tabs in the bottom bar. */
enum class Destination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    TELEGRAM("telegram", "Telegram", Icons.Default.CloudDownload),
    FILES("files", "Berkas", Icons.Default.Folder),
    DEDUPE("dedupe", "Duplikat", Icons.Default.ContentCopy),
    BROWSER("browser", "Browser", Icons.Default.Public),
    SETTINGS("settings", "Pengaturan", Icons.Default.Settings),
}

/** Routes reachable from a tab but not shown in the bottom bar. */
object Routes {
    const val QUEUE = "queue"
    const val VIEWER = "viewer/{path}"

    fun viewer(path: String): String = "viewer/" + android.net.Uri.encode(path)
}
