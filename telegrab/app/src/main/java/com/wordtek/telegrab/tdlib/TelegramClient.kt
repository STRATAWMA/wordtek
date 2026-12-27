package com.wordtek.telegrab.tdlib

import android.os.Build
import android.util.Log
import com.wordtek.telegrab.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Coroutine-friendly wrapper around one TDLib client.
 *
 * TDLib is a request/response engine with a single global receive queue: every
 * answer and every push update arrives on one stream, and answers are matched to
 * their request by an `@extra` field that the caller puts on the way out. That
 * bookkeeping lives here, so repositories can just `send { }` and await.
 */
class TelegramClient(
    private val dataDir: File,
    private val downloadDir: File,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        isLenient = true
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pending = ConcurrentHashMap<String, CompletableDeferred<JsonObject>>()
    private val extraSeq = AtomicLong()
    private val running = AtomicBoolean(false)

    /**
     * TDLib accepts `setTdlibParameters` only once, and
     * `authorizationStateWaitTdlibParameters` arrives twice: once as the answer
     * to `getAuthorizationState` and once as a spontaneous update. Without this
     * guard the second send fails with "Unexpected setTdlibParameters".
     */
    private val parametersSent = AtomicBoolean(false)

    @Volatile
    private var clientId: Int = -1

    @Volatile
    private var receiverThread: Thread? = null

    @Volatile
    private var apiId: Int = 0

    @Volatile
    private var apiHash: String = ""

    private val _authState = MutableStateFlow<TdAuthState>(TdAuthState.Idle)
    val authState: StateFlow<TdAuthState> = _authState.asStateFlow()

    private val _connectionState = MutableStateFlow(TdConnectionState.UNKNOWN)
    val connectionState: StateFlow<TdConnectionState> = _connectionState.asStateFlow()

    /** `updateFile` payloads, used to drive download progress bars. */
    private val _fileUpdates = MutableSharedFlow<JsonObject>(
        extraBufferCapacity = 512,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val fileUpdates: SharedFlow<JsonObject> = _fileUpdates.asSharedFlow()

    /** Every other update, for repositories that keep caches warm. */
    private val _updates = MutableSharedFlow<JsonObject>(
        extraBufferCapacity = 512,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val updates: SharedFlow<JsonObject> = _updates.asSharedFlow()

    val isReady: Boolean get() = _authState.value is TdAuthState.Ready

    /**
     * Boot TDLib with the given application credentials.
     *
     * Safe to call repeatedly; only the first call per process creates a client.
     */
    fun start(apiId: Int, apiHash: String) {
        if (!TdJsonBridge.available) {
            _authState.value = TdAuthState.LibraryMissing(TdJsonBridge.loadError)
            return
        }
        if (apiId == 0 || apiHash.isBlank()) {
            _authState.value = TdAuthState.MissingCredentials
            return
        }
        this.apiId = apiId
        this.apiHash = apiHash

        if (!running.compareAndSet(false, true)) {
            // Already up. Re-read the state so the retry button does something
            // useful after a closed session or a failed start.
            val current = _authState.value
            if (current is TdAuthState.Closed || current is TdAuthState.Failed) {
                scope.launch { refreshAuthorizationState() }
            }
            return
        }

        _authState.value = TdAuthState.Connecting
        // Keep TDLib's own logging out of logcat; errors still come back as responses.
        execute {
            put("@type", "setLogVerbosityLevel")
            put("new_verbosity_level", if (BuildConfig.DEBUG) 2 else 0)
        }
        clientId = TdJsonBridge.nativeCreateClientId()

        receiverThread = Thread({ receiveLoop() }, "tdlib-receive").apply {
            isDaemon = true
            start()
        }
        // The first request is what makes TDLib emit its authorization state.
        scope.launch { refreshAuthorizationState() }
    }

    /**
     * Ask TDLib where the login flow stands.
     *
     * The answer carries an `@extra`, so it is routed to the caller rather than
     * through the update stream; it has to be handed to the state machine by hand.
     */
    private suspend fun refreshAuthorizationState() {
        runCatching { send { put("@type", "getAuthorizationState") } }
            .onSuccess(::onAuthorizationState)
    }

    /** Close the session without logging out; local data is kept. */
    fun stop() {
        if (!running.get()) return
        _authState.value = TdAuthState.Closing
        scope.launch { runCatching { send(timeoutMs = 10_000) { put("@type", "close") } } }
    }

    /** Log out and wipe TDLib's local database for this account. */
    suspend fun logOut() {
        _authState.value = TdAuthState.Closing
        runCatching { send(timeoutMs = 30_000) { put("@type", "logOut") } }
    }

    // ---------------------------------------------------------------- requests

    /**
     * Send a request and await its answer.
     *
     * @param timeoutMs how long to wait; null waits indefinitely, which is what
     *   synchronous file downloads need.
     * @throws TdException when TDLib answers with an `error` object.
     */
    suspend fun send(timeoutMs: Long? = DEFAULT_TIMEOUT_MS, build: JsonObjectBuilderScope): JsonObject {
        val request = buildJsonObject(build)
        return sendRaw(request, timeoutMs)
    }

    suspend fun sendRaw(request: JsonObject, timeoutMs: Long? = DEFAULT_TIMEOUT_MS): JsonObject {
        if (!TdJsonBridge.available) throw TdLibMissingException(TdJsonBridge.loadError)
        check(running.get() && clientId >= 0) { "TelegramClient belum dijalankan" }

        val extra = "r" + extraSeq.incrementAndGet()
        val deferred = CompletableDeferred<JsonObject>()
        pending[extra] = deferred

        val withExtra = JsonObject(request + ("@extra" to kotlinx.serialization.json.JsonPrimitive(extra)))
        TdJsonBridge.nativeSend(clientId, json.encodeToString(JsonObject.serializer(), withExtra).toByteArray(Charsets.UTF_8))

        val answer = try {
            if (timeoutMs == null) deferred.await() else withTimeout(timeoutMs) { deferred.await() }
        } catch (e: TimeoutCancellationException) {
            pending.remove(extra)
            throw TdException(-1, "Waktu tunggu habis", request.tdType)
        } catch (e: Throwable) {
            pending.remove(extra)
            throw e
        }

        if (answer.tdType == "error") {
            throw TdException(
                code = answer.int("code", -1),
                message = answer.strOr("message", "Kesalahan tidak diketahui"),
                request = request.tdType,
            )
        }
        return answer
    }

    /** Same as [send] but returns null instead of throwing. */
    suspend fun sendOrNull(timeoutMs: Long? = DEFAULT_TIMEOUT_MS, build: JsonObjectBuilderScope): JsonObject? =
        runCatching { send(timeoutMs, build) }.getOrNull()

    /** Synchronous TDLib request (only valid for the few `execute`-able types). */
    fun execute(build: JsonObjectBuilderScope): JsonObject? {
        if (!TdJsonBridge.available) return null
        val request = buildJsonObject(build)
        val bytes = TdJsonBridge.nativeExecute(
            json.encodeToString(JsonObject.serializer(), request).toByteArray(Charsets.UTF_8)
        ) ?: return null
        return runCatching { json.parseToJsonElement(String(bytes, Charsets.UTF_8)).asObject() }.getOrNull()
    }

    // ------------------------------------------------------------ auth actions

    suspend fun setPhoneNumber(phone: String) = authStep {
        send {
            put("@type", "setAuthenticationPhoneNumber")
            put("phone_number", phone.filter { it.isDigit() || it == '+' })
        }
    }

    suspend fun checkCode(code: String) = authStep {
        send {
            put("@type", "checkAuthenticationCode")
            put("code", code.trim())
        }
    }

    suspend fun checkPassword(password: String) = authStep {
        send {
            put("@type", "checkAuthenticationPassword")
            put("password", password)
        }
    }

    suspend fun resendCode() = authStep { send { put("@type", "resendAuthenticationCode") } }

    suspend fun setEmailAddress(email: String) = authStep {
        send {
            put("@type", "setAuthenticationEmailAddress")
            put("email_address", email.trim())
        }
    }

    suspend fun checkEmailCode(code: String) = authStep {
        send {
            put("@type", "checkAuthenticationEmailCode")
            putJsonObject("code") {
                put("@type", "emailAddressAuthenticationCode")
                put("code", code.trim())
            }
        }
    }

    /** Switch the login flow to "scan a QR code from another device". */
    suspend fun requestQrCodeLogin() = authStep {
        send {
            put("@type", "requestQrCodeAuthentication")
            put("other_user_ids", kotlinx.serialization.json.JsonArray(emptyList()))
        }
    }

    /**
     * Run an auth request, turning a TDLib error into an `error` field on the
     * current state instead of an exception, since every one of these is driven
     * by a text field the user can simply correct.
     */
    private suspend fun authStep(block: suspend () -> JsonObject): String? {
        return try {
            block()
            null
        } catch (e: TdException) {
            val message = friendlyAuthError(e)
            _authState.value = when (val current = _authState.value) {
                is TdAuthState.WaitPhoneNumber -> current.copy(error = message)
                is TdAuthState.WaitCode -> current.copy(error = message)
                is TdAuthState.WaitPassword -> current.copy(error = message)
                is TdAuthState.WaitEmailAddress -> current.copy(error = message)
                is TdAuthState.WaitEmailCode -> current.copy(error = message)
                else -> current
            }
            message
        }
    }

    private fun friendlyAuthError(e: TdException): String = when {
        e.message.contains("PHONE_NUMBER_INVALID") -> "Nomor telepon tidak valid."
        e.message.contains("PHONE_NUMBER_BANNED") -> "Nomor ini diblokir oleh Telegram."
        e.message.contains("PHONE_CODE_INVALID") -> "Kode verifikasi salah."
        e.message.contains("PHONE_CODE_EXPIRED") -> "Kode sudah kedaluwarsa, minta kode baru."
        e.message.contains("PASSWORD_HASH_INVALID") -> "Password verifikasi dua langkah salah."
        e.message.contains("FLOOD_WAIT") || e.retryAfterSeconds != null ->
            "Terlalu sering mencoba. Tunggu ${e.retryAfterSeconds ?: 60} detik."
        e.message.contains("API_ID_INVALID") -> "api_id / api_hash tidak valid."
        else -> e.message
    }

    // ------------------------------------------------------------ receive loop

    private fun receiveLoop() {
        while (running.get()) {
            val raw = try {
                TdJsonBridge.nativeReceive(RECEIVE_TIMEOUT_SECONDS)
            } catch (t: Throwable) {
                Log.e(TAG, "receive gagal", t)
                null
            } ?: continue

            val obj = runCatching {
                json.parseToJsonElement(String(raw, Charsets.UTF_8)).asObject()
            }.getOrNull() ?: continue

            try {
                dispatch(obj)
            } catch (t: Throwable) {
                Log.e(TAG, "dispatch gagal", t)
            }
        }
    }

    private fun dispatch(obj: JsonObject) {
        obj.str("@extra")?.let { extra ->
            pending.remove(extra)?.complete(obj)
            return
        }
        when (obj.tdType) {
            "updateAuthorizationState" -> obj.obj("authorization_state")?.let(::onAuthorizationState)
            "updateFile" -> obj.obj("file")?.let { _fileUpdates.tryEmit(it) }
            "updateConnectionState" -> {
                _connectionState.value = when (obj.obj("state")?.tdType) {
                    "connectionStateWaitingForNetwork" -> TdConnectionState.WAITING_FOR_NETWORK
                    "connectionStateConnectingToProxy" -> TdConnectionState.CONNECTING_TO_PROXY
                    "connectionStateConnecting" -> TdConnectionState.CONNECTING
                    "connectionStateUpdating" -> TdConnectionState.UPDATING
                    "connectionStateReady" -> TdConnectionState.READY
                    else -> TdConnectionState.UNKNOWN
                }
            }
            else -> _updates.tryEmit(obj)
        }
    }

    private fun onAuthorizationState(state: JsonObject) {
        when (state.tdType) {
            "authorizationStateWaitTdlibParameters" ->
                if (parametersSent.compareAndSet(false, true)) {
                    scope.launch { sendTdlibParameters() }
                }

            // Only emitted by TDLib older than 1.8; harmless to answer.
            "authorizationStateWaitEncryptionKey" -> scope.launch {
                runCatching {
                    send {
                        put("@type", "checkDatabaseEncryptionKey")
                        put("encryption_key", "")
                    }
                }
            }

            "authorizationStateWaitPhoneNumber" ->
                _authState.value = TdAuthState.WaitPhoneNumber()

            "authorizationStateWaitCode" -> {
                val info = state.obj("code_info")
                val type = info?.obj("type")
                _authState.value = TdAuthState.WaitCode(
                    sentVia = when (type?.tdType) {
                        "authenticationCodeTypeTelegramMessage" -> "aplikasi Telegram"
                        "authenticationCodeTypeSms", "authenticationCodeTypeSmsWord",
                        "authenticationCodeTypeSmsPhrase",
                        -> "SMS"
                        "authenticationCodeTypeCall" -> "panggilan telepon"
                        "authenticationCodeTypeFlashCall", "authenticationCodeTypeMissedCall" ->
                            "panggilan tak terjawab"
                        "authenticationCodeTypeFragment" -> "Fragment"
                        "authenticationCodeTypeFirebaseAndroid" -> "Firebase"
                        else -> "Telegram"
                    },
                    pattern = info?.str("phone_number"),
                    length = type?.int("length") ?: 0,
                    canResendIn = info?.int("timeout") ?: 0,
                )
            }

            "authorizationStateWaitEmailAddress" ->
                _authState.value = TdAuthState.WaitEmailAddress()

            "authorizationStateWaitEmailCode" ->
                _authState.value = TdAuthState.WaitEmailCode(
                    pattern = state.obj("code_info")?.str("email_address_pattern")
                )

            "authorizationStateWaitOtherDeviceConfirmation" ->
                _authState.value = TdAuthState.WaitQrScan(state.strOr("link"))

            "authorizationStateWaitPassword" ->
                _authState.value = TdAuthState.WaitPassword(
                    hint = state.str("password_hint")?.takeIf { it.isNotBlank() },
                    hasRecoveryEmail = state.bool("has_recovery_email_address"),
                    recoveryEmailPattern = state.str("recovery_email_address_pattern"),
                )

            "authorizationStateReady" -> {
                _authState.value = TdAuthState.Ready
                scope.launch { applyRuntimeOptions() }
            }

            "authorizationStateLoggingOut", "authorizationStateClosing" ->
                _authState.value = TdAuthState.Closing

            "authorizationStateClosed" -> {
                _authState.value = TdAuthState.Closed
                running.set(false)
                parametersSent.set(false)
                clientId = -1
                pending.values.forEach { it.complete(buildJsonObject {
                    put("@type", "error")
                    put("code", 500)
                    put("message", "Sesi TDLib ditutup")
                }) }
                pending.clear()
            }
        }
    }

    private suspend fun sendTdlibParameters() {
        val database = File(dataDir, "tdlib").apply { mkdirs() }
        val files = File(dataDir, "tdlib-files").apply { mkdirs() }
        runCatching {
            send(timeoutMs = 30_000) {
                put("@type", "setTdlibParameters")
                put("database_directory", database.absolutePath)
                put("files_directory", files.absolutePath)
                put("use_file_database", true)
                put("use_chat_info_database", true)
                put("use_message_database", true)
                put("use_secret_chats", false)
                put("api_id", apiId)
                put("api_hash", apiHash)
                put("system_language_code", "id")
                put("device_model", "${Build.MANUFACTURER} ${Build.MODEL}".take(64))
                put("system_version", "Android ${Build.VERSION.RELEASE}")
                put("application_version", BuildConfig.VERSION_NAME)
            }
        }.onFailure { e ->
            if (e is TdException && e.isAlreadyApplied) {
                // Someone got there first; ask TDLib where the flow actually is.
                refreshAuthorizationState()
            } else {
                _authState.value = TdAuthState.Failed(
                    (e as? TdException)?.let(::friendlyAuthError)
                        ?: (e.message ?: "Gagal menyiapkan TDLib")
                )
            }
        }
    }

    /** Options worth setting once the session is live. */
    private suspend fun applyRuntimeOptions() {
        // Keep TDLib from auto-fetching media we are about to download ourselves.
        setOption("ignore_inline_thumbnails", false)
        setOption("ignore_platform_restrictions", false)
        setOption("prefer_ipv6", false)
        downloadDir.mkdirs()
    }

    private suspend fun setOption(name: String, value: Boolean) {
        runCatching {
            send(timeoutMs = 10_000) {
                put("@type", "setOption")
                put("name", name)
                putJsonObject("value") {
                    put("@type", "optionValueBoolean")
                    put("value", value)
                }
            }
        }
    }

    fun dispose() {
        running.set(false)
        receiverThread?.interrupt()
        scope.cancel()
    }

    private companion object {
        const val TAG = "TelegramClient"
        const val DEFAULT_TIMEOUT_MS = 60_000L
        const val RECEIVE_TIMEOUT_SECONDS = 1.0
    }
}
