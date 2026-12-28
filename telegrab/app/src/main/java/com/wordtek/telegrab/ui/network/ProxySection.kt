package com.wordtek.telegrab.ui.network

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wordtek.telegrab.network.ProxyConfig
import com.wordtek.telegrab.ui.common.SectionHeader

/**
 * Proxy list for the Settings screen.
 *
 * There is no built-in server list on purpose: a proxy sees everything that
 * passes through it, so which one to trust is the user's call. The app's job is
 * to make adding, measuring and switching easy.
 */
@Composable
fun ProxySection(
    viewModel: ProxyViewModel,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var link by remember { mutableStateOf("") }

    androidx.compose.runtime.LaunchedEffect(state.message) {
        state.message?.let {
            onMessage(it)
            viewModel.dismissMessage()
        }
    }

    Column(modifier) {
        SectionHeader("Proxy & jaringan")

        Text(
            text = state.active?.let { "Aktif: ${it.displayName} • ${it.kind.label}" }
                ?: "Koneksi langsung (tanpa proxy)",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Text(
            text = "Proxy dipakai untuk koneksi Telegram. Untuk tab Browser hanya proxy " +
                "tipe HTTP yang bisa dipakai — batasan WebView Android, bukan aplikasi ini.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )

        OutlinedTextField(
            value = link,
            onValueChange = { link = it },
            label = { Text("Tempel tautan proxy") },
            placeholder = { Text("tg://proxy?server=…  atau  socks5://host:1080") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        )

        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = {
                    viewModel.addFromLink(link)
                    link = ""
                },
                enabled = link.isNotBlank(),
            ) { Text("Tambah") }

            OutlinedButton(
                onClick = viewModel::testAndUseFastest,
                enabled = !state.testing && state.proxies.isNotEmpty(),
            ) {
                if (state.testing) {
                    CircularProgressIndicator(
                        modifier = Modifier.width(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Menguji…")
                } else {
                    Icon(Icons.Default.Bolt, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Uji & pakai tercepat")
                }
            }
        }

        if (state.proxies.isEmpty()) {
            Text(
                text = "Belum ada proxy. Aplikasi ini sengaja tidak membawa daftar server " +
                    "bawaan: yang menjalankan proxy bisa melihat lalu lintas yang lewat, " +
                    "jadi pemilihannya ada di tangan Anda.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        } else {
            Spacer(Modifier.height(4.dp))
            state.proxies.forEach { proxy ->
                ProxyRow(
                    proxy = proxy,
                    selected = proxy.tdProxyId == state.activeId,
                    onSelect = { viewModel.enable(proxy.tdProxyId) },
                    onRemove = { viewModel.remove(proxy.tdProxyId) },
                )
            }
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = state.activeId == 0, onClick = viewModel::disable)
                Text("Koneksi langsung", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun ProxyRow(
    proxy: ProxyConfig,
    selected: Boolean,
    onSelect: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Column(Modifier.weight(1f)) {
            Text(
                proxy.displayName,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${proxy.kind.label} • ${proxy.pingLabel}",
                style = MaterialTheme.typography.labelSmall,
                color = if (proxy.pingMillis >= ProxyConfig.UNREACHABLE) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Default.Close, contentDescription = "Hapus proxy")
        }
    }
}
