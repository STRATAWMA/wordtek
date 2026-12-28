package com.wordtek.telegrab.ui.telegram

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import android.os.Build
import com.wordtek.telegrab.BuildConfig
import com.wordtek.telegrab.tdlib.TdAuthState
import com.wordtek.telegrab.ui.common.EmptyState

/**
 * The login flow.
 *
 * Which field is shown is decided entirely by TDLib's authorization state rather
 * than by local step tracking, so the screen stays correct when Telegram inserts
 * a step (email verification, 2FA) or when another device completes the login.
 */
@Composable
fun AuthContent(
    state: TdAuthState,
    onPhone: (String) -> Unit,
    onCode: (String) -> Unit,
    onPassword: (String) -> Unit,
    onEmail: (String) -> Unit,
    onEmailCode: (String) -> Unit,
    onResend: () -> Unit,
    onUseQr: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (state) {
            is TdAuthState.LibraryMissing -> EmptyState(
                icon = Icons.Default.ErrorOutline,
                title = "TDLib belum terpasang",
                description = buildString {
                    if (BuildConfig.TDLIB_BUNDLED) {
                        append("Build ini SUDAH memuat TDLib, tetapi pustakanya gagal dimuat. ")
                        append("Kemungkinan arsitektur HP tidak cocok.")
                    } else {
                        append("Build ini TIDAK memuat TDLib — kemungkinan besar APK lama ")
                        append("masih terpasang. Copot aplikasi, lalu pasang APK terbaru.")
                    }
                    append("\n\nModul Berkas, Duplikat, dan Browser tetap bisa dipakai.")
                    append("\n\nVersi aplikasi: ")
                    append(BuildConfig.VERSION_NAME).append(" (")
                    append(BuildConfig.VERSION_CODE).append(")")
                    append("\nTDLib dibundel: ").append(if (BuildConfig.TDLIB_BUNDLED) "ya" else "tidak")
                    append("\nArsitektur HP: ")
                    append(Build.SUPPORTED_ABIS.joinToString(", "))
                    state.reason?.let { append("\n\nDetail: ").append(it) }
                },
            )

            TdAuthState.MissingCredentials -> EmptyState(
                icon = Icons.Default.Key,
                title = "api_id dan api_hash belum diisi",
                description = "Buka tab Pengaturan, lalu masukkan kredensial dari " +
                    "my.telegram.org → API development tools.",
            )

            TdAuthState.Idle, TdAuthState.Connecting -> {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text("Menyambung ke Telegram…", style = MaterialTheme.typography.bodyMedium)
            }

            is TdAuthState.WaitPhoneNumber -> StepCard(
                title = "Masuk ke Telegram",
                description = "Masukkan nomor telepon beserta kode negara, misalnya +6281234567890.",
                error = state.error,
                fieldLabel = "Nomor telepon",
                keyboardType = KeyboardType.Phone,
                actionLabel = "Kirim kode",
                onSubmit = onPhone,
                secondary = {
                    TextButton(onClick = onUseQr) {
                        Icon(Icons.Default.QrCode2, contentDescription = null)
                        Spacer(Modifier.height(0.dp))
                        Text("  Masuk lewat QR dari perangkat lain")
                    }
                },
            )

            is TdAuthState.WaitCode -> StepCard(
                title = "Kode verifikasi",
                description = buildString {
                    append("Kode dikirim lewat ").append(state.sentVia)
                    state.pattern?.takeIf { it.isNotBlank() }?.let { append(" ke ").append(it) }
                    append('.')
                    if (state.length > 0) append(" Panjangnya ${state.length} digit.")
                },
                error = state.error,
                fieldLabel = "Kode",
                keyboardType = KeyboardType.NumberPassword,
                actionLabel = "Verifikasi",
                onSubmit = onCode,
                secondary = {
                    TextButton(onClick = onResend) { Text("Kirim ulang kode") }
                },
            )

            is TdAuthState.WaitPassword -> StepCard(
                title = "Verifikasi dua langkah",
                description = buildString {
                    append("Akun ini dilindungi password.")
                    state.hint?.let { append(" Petunjuk: ").append(it).append('.') }
                },
                error = state.error,
                fieldLabel = "Password",
                keyboardType = KeyboardType.Password,
                isPassword = true,
                actionLabel = "Masuk",
                onSubmit = onPassword,
            )

            is TdAuthState.WaitEmailAddress -> StepCard(
                title = "Alamat email",
                description = "Telegram meminta alamat email untuk akun ini.",
                error = state.error,
                fieldLabel = "Email",
                keyboardType = KeyboardType.Email,
                actionLabel = "Kirim",
                onSubmit = onEmail,
            )

            is TdAuthState.WaitEmailCode -> StepCard(
                title = "Kode dari email",
                description = "Masukkan kode yang dikirim ke ${state.pattern ?: "email Anda"}.",
                error = state.error,
                fieldLabel = "Kode email",
                keyboardType = KeyboardType.NumberPassword,
                actionLabel = "Verifikasi",
                onSubmit = onEmailCode,
            )

            is TdAuthState.WaitQrScan -> Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("Pindai dari perangkat lain", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Buka Telegram di HP yang sudah login → Pengaturan → Perangkat → " +
                            "Tautkan Perangkat Desktop, lalu pindai tautan ini:",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = state.link,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }

            TdAuthState.Closing -> {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text("Menutup sesi…")
            }

            TdAuthState.Closed -> EmptyState(
                icon = Icons.Default.ErrorOutline,
                title = "Sesi ditutup",
                description = "Tekan tombol di bawah untuk menyambung ulang.",
                action = { Button(onClick = onRetry) { Text("Sambungkan ulang") } },
            )

            is TdAuthState.Failed -> EmptyState(
                icon = Icons.Default.ErrorOutline,
                title = "Gagal menyambung",
                description = state.message,
                action = { Button(onClick = onRetry) { Text("Coba lagi") } },
            )

            TdAuthState.Ready -> Unit
        }
    }
}

/** One text field plus a primary action, shared by every login step. */
@Composable
private fun StepCard(
    title: String,
    description: String,
    error: String?,
    fieldLabel: String,
    keyboardType: KeyboardType,
    actionLabel: String,
    onSubmit: (String) -> Unit,
    isPassword: Boolean = false,
    secondary: (@Composable () -> Unit)? = null,
) {
    // Keyed by title so moving to the next step starts with an empty field.
    var value by rememberSaveable(title) { mutableStateOf("") }
    val submitting = remember { mutableStateOf(false) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = value,
                onValueChange = {
                    value = it
                    submitting.value = false
                },
                label = { Text(fieldLabel) },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                visualTransformation = if (isPassword) {
                    PasswordVisualTransformation()
                } else {
                    androidx.compose.ui.text.input.VisualTransformation.None
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = {
                        submitting.value = true
                        onSubmit(value)
                    },
                    enabled = value.isNotBlank(),
                ) { Text(actionLabel) }
            }
            if (secondary != null) {
                Spacer(Modifier.height(4.dp))
                secondary()
            }
        }
    }
}
