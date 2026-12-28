package com.wordtek.telegrab.ui.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wordtek.telegrab.MainActivity
import com.wordtek.telegrab.data.FolderLayout
import com.wordtek.telegrab.data.SearchEngine
import com.wordtek.telegrab.data.ThemeMode
import com.wordtek.telegrab.ui.common.ConfirmDialog
import com.wordtek.telegrab.ui.common.SectionHeader
import com.wordtek.telegrab.ui.network.ProxySection
import kotlinx.coroutines.launch

/** Every user-facing preference, grouped by the module it affects. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    factory: androidx.lifecycle.ViewModelProvider.Factory,
    modifier: Modifier = Modifier,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    var apiId by remember(settings.apiId) {
        mutableStateOf(if (settings.apiId == 0) "" else settings.apiId.toString())
    }
    var apiHash by remember(settings.apiHash) { mutableStateOf(settings.apiHash) }
    var homepage by remember(settings.browserHomepage) { mutableStateOf(settings.browserHomepage) }
    var confirmClearLedger by remember { mutableStateOf(false) }

    val context = androidx.compose.ui.platform.LocalContext.current
    val treePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            // Without a persistable grant the folder stops working after a reboot.
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            viewModel.setDownloadTree(uri.toString())
        }
    }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.dismissMessage()
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = { TopAppBar(title = { Text("Pengaturan") }) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            // ------------------------------------------------------- Telegram
            SectionHeader("Telegram")

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (viewModel.tdlibAvailable) {
                        Icons.Default.CheckCircle
                    } else {
                        Icons.Default.ErrorOutline
                    },
                    contentDescription = null,
                    tint = if (viewModel.tdlibAvailable) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
                Spacer(Modifier.padding(4.dp))
                Column {
                    Text(
                        if (viewModel.tdlibAvailable) "TDLib terpasang" else "TDLib belum terpasang",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = viewModel.tdlibError
                            ?: "Pustaka native untuk menyambung ke Telegram.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlinedTextField(
                value = apiId,
                onValueChange = { apiId = it.filter(Char::isDigit) },
                label = { Text("api_id") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )
            OutlinedTextField(
                value = apiHash,
                onValueChange = { apiHash = it.trim() },
                label = { Text("api_hash") },
                singleLine = true,
                supportingText = { Text("Ambil dari my.telegram.org → API development tools") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = { viewModel.saveApiCredentials(apiId, apiHash) }) {
                    Text("Simpan kredensial")
                }
                OutlinedButton(onClick = { viewModel.logOutTelegram() }) { Text("Keluar akun") }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            // ------------------------------------------------------- Unduhan
            SectionHeader("Unduhan")

            SettingRow(
                title = "Folder tujuan",
                subtitle = settings.downloadTreeUri.ifBlank {
                    "Download/TeleGrab (bawaan)"
                },
                onClick = { treePicker.launch(null) },
            )
            if (settings.downloadTreeUri.isNotBlank()) {
                OutlinedButton(
                    onClick = { viewModel.setDownloadTree("") },
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) { Text("Kembalikan ke folder bawaan") }
            }

            Text(
                "Susunan folder",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Column(Modifier.padding(horizontal = 16.dp)) {
                FolderLayout.entries.forEach { layout ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.setFolderLayout(layout) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.RadioButton(
                            selected = settings.folderLayout == layout,
                            onClick = { viewModel.setFolderLayout(layout) },
                        )
                        Text(layout.label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            SliderRow(
                title = "Unduhan paralel",
                value = settings.concurrency.toFloat(),
                valueRange = 1f..6f,
                steps = 4,
                valueLabel = "${settings.concurrency} berkas sekaligus",
                onChange = { viewModel.setConcurrency(it.toInt()) },
            )

            SliderRow(
                title = "Batas ukuran berkas",
                value = settings.maxFileSizeMb.toFloat(),
                valueRange = 0f..2048f,
                steps = 0,
                valueLabel = if (settings.maxFileSizeMb == 0) {
                    "Tanpa batas"
                } else {
                    "Lewati di atas ${settings.maxFileSizeMb} MB"
                },
                onChange = { viewModel.setMaxFileSizeMb(it.toInt()) },
            )

            SwitchRow(
                title = "Lewati berkas yang isinya sudah ada",
                subtitle = "Bandingkan hash isi, bukan nama berkas",
                checked = settings.skipDuplicates,
                onChange = viewModel::setSkipDuplicates,
            )

            SwitchRow(
                title = "Sembunyikan dari galeri",
                subtitle = "Foto dan video hasil unduhan tidak muncul di aplikasi galeri. " +
                    "Berkasnya tetap ada dan bisa dibuka lewat tab Berkas.",
                checked = settings.hideFromGallery,
                onChange = viewModel::setHideFromGallery,
            )

            SwitchRow(
                title = "Hormati batasan simpan konten",
                subtitle = "Jangan unduh dari chat yang melarang penyimpanan",
                checked = settings.respectSaveRestrictions,
                onChange = viewModel::setRespectRestrictions,
            )

            SettingRow(
                title = "Kosongkan catatan unduhan",
                subtitle = "${viewModel.ledgerSize} berkas tercatat pernah diunduh",
                onClick = { confirmClearLedger = true },
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            // ------------------------------------------------------ Tampilan
            SectionHeader("Tampilan")

            Text(
                "Tema",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            SingleChoiceSegmentedButtonRow(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                ThemeMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = settings.themeMode == mode,
                        onClick = { viewModel.setThemeMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                    ) { Text(mode.label) }
                }
            }

            SwitchRow(
                title = "Warna dinamis",
                subtitle = "Ikuti palet wallpaper (Android 12+)",
                checked = settings.dynamicColor,
                onChange = viewModel::setDynamicColor,
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            // ------------------------------------------------------- Browser
            SectionHeader("Browser")

            OutlinedTextField(
                value = homepage,
                onValueChange = { homepage = it },
                label = { Text("Beranda") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )
            OutlinedButton(
                onClick = { viewModel.setBrowserHomepage(homepage) },
                modifier = Modifier.padding(horizontal = 16.dp),
            ) { Text("Simpan beranda") }

            Text(
                "Mesin pencari",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Column(Modifier.padding(horizontal = 16.dp)) {
                SearchEngine.entries.forEach { engine ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.setSearchEngine(engine) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.RadioButton(
                            selected = settings.browserSearchEngine == engine,
                            onClick = { viewModel.setSearchEngine(engine) },
                        )
                        Text(engine.label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            SwitchRow(
                title = "SafeSearch",
                subtitle = "Mati secara bawaan. Ini permintaan ke mesin pencari — " +
                    "jaringan, DNS, atau akun yang sedang login masih bisa memaksanya aktif.",
                checked = settings.browserSafeSearch,
                onChange = viewModel::setBrowserSafeSearch,
            )

            SwitchRow(
                title = "Simpan riwayat",
                subtitle = "Catat halaman yang dikunjungi",
                checked = settings.browserSaveHistory,
                onChange = viewModel::setBrowserSaveHistory,
            )

            SwitchRow(
                title = "Blokir pop-up",
                subtitle = "Cegah jendela yang terbuka sendiri",
                checked = settings.browserBlockPopups,
                onChange = viewModel::setBrowserBlockPopups,
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            // ------------------------------------------------------ Duplikat
            SectionHeader("Pemindai duplikat")

            SliderRow(
                title = "Ukuran minimum",
                value = settings.dedupeMinSizeKb.toFloat(),
                valueRange = 0f..1024f,
                steps = 0,
                valueLabel = if (settings.dedupeMinSizeKb == 0) {
                    "Semua ukuran"
                } else {
                    "Abaikan di bawah ${settings.dedupeMinSizeKb} KB"
                },
                onChange = { viewModel.setDedupeMinSizeKb(it.toInt()) },
            )

            SwitchRow(
                title = "Sertakan video",
                subtitle = "Video besar butuh waktu pemindaian lebih lama",
                checked = settings.dedupeIncludeVideos,
                onChange = viewModel::setDedupeIncludeVideos,
            )

            SwitchRow(
                title = "Sertakan dokumen",
                subtitle = null,
                checked = settings.dedupeIncludeDocuments,
                onChange = viewModel::setDedupeIncludeDocuments,
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            // -------------------------------------------------------- Proxy
            ProxySection(
                viewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = factory),
                onMessage = { text -> scope.launch { snackbar.showSnackbar(text) } },
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            // ---------------------------------------------------- Akses root
            SectionHeader("Akses sistem")

            // A plain status readout, because "needs root" and "needs a
            // permission" look identical from the outside and only one of them
            // is worth acting on.
            AccessStatusRow(
                label = "Akses semua file",
                granted = viewModel.hasAllFilesAccess,
                grantedText = "Diberikan — seluruh penyimpanan bisa dibaca",
                missingText = "Belum diberikan — folder penyimpanan tampak kosong tanpa ini",
                onGrant = if (viewModel.hasAllFilesAccess) {
                    null
                } else {
                    { (context as? MainActivity)?.requestAllFilesAccess(); Unit }
                },
            )

            AccessStatusRow(
                label = "Root (su)",
                granted = viewModel.rootAvailable,
                grantedText = "Terdeteksi — folder sistem privat bisa dibuka",
                missingText = "Tidak terdeteksi — /data dan sejenisnya tetap tertutup",
                onGrant = null,
            )

            Text(
                text = "Tanpa root, yang tetap bisa dibaca: seluruh penyimpanan internal dan " +
                    "kartu SD, /system, /vendor, /proc, /sys, serta Android/media. " +
                    "Yang tidak akan pernah bisa: /data dan Android/data milik aplikasi lain — " +
                    "itu batasan Android, bukan aplikasi ini.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )

            SwitchRow(
                title = "Akses root",
                subtitle = if (viewModel.rootAvailable) {
                    "HP ini terdeteksi sudah di-root. Folder sistem yang biasanya " +
                        "ditolak akan dibaca lewat su; aplikasi superuser Anda akan " +
                        "meminta izin sekali."
                } else {
                    "HP ini tidak terdeteksi di-root, jadi pilihan ini tidak berpengaruh. " +
                        "Folder sistem tetap tidak bisa dibaca."
                },
                checked = settings.useRootAccess,
                onChange = viewModel::setUseRootAccess,
            )

            Spacer(Modifier.height(32.dp))
        }
    }

    if (confirmClearLedger) {
        ConfirmDialog(
            title = "Kosongkan catatan unduhan?",
            message = "Berkas yang sudah pernah diunduh akan dianggap baru lagi, " +
                "jadi bisa terunduh dua kali. Berkas di penyimpanan tidak dihapus.",
            confirmLabel = "Kosongkan",
            destructive = true,
            onConfirm = viewModel::clearLedger,
            onDismiss = { confirmClearLedger = false },
        )
    }
}

/** Shows whether one kind of access is held, and offers to request it. */
@Composable
private fun AccessStatusRow(
    label: String,
    granted: Boolean,
    grantedText: String,
    missingText: String,
    onGrant: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
            contentDescription = null,
            tint = if (granted) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.error
            },
        )
        Spacer(Modifier.padding(horizontal = 6.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = if (granted) grantedText else missingText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onGrant != null) {
            Button(onClick = onGrant) { Text("Izinkan") }
        }
    }
}

@Composable
private fun SettingRow(title: String, subtitle: String?, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SliderRow(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    valueLabel: String,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(
            valueLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = valueRange,
            steps = steps,
        )
    }
}
