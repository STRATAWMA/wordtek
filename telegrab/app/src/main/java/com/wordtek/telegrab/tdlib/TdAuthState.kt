package com.wordtek.telegrab.tdlib

/** Where the Telegram login flow currently stands. */
sealed interface TdAuthState {

    /** TDLib has not been started yet. */
    data object Idle : TdAuthState

    /** Starting up, or waiting for TDLib to answer. */
    data object Connecting : TdAuthState

    /** api_id / api_hash have not been configured; nothing can start. */
    data object MissingCredentials : TdAuthState

    /** libtdjson.so is not bundled in this build. */
    data class LibraryMissing(val reason: String?) : TdAuthState

    /** Waiting for a phone number. */
    data class WaitPhoneNumber(val error: String? = null) : TdAuthState

    /**
     * Waiting for the login code.
     *
     * @param sentVia where Telegram put the code ("aplikasi Telegram", "SMS", …)
     * @param pattern partially masked destination, when TDLib provides one
     * @param length expected number of digits, 0 when unknown
     * @param canResendIn seconds until a resend is allowed, 0 when immediate
     */
    data class WaitCode(
        val sentVia: String,
        val pattern: String?,
        val length: Int,
        val canResendIn: Int,
        val error: String? = null,
    ) : TdAuthState

    /** Waiting for the two-step verification password. */
    data class WaitPassword(
        val hint: String?,
        val hasRecoveryEmail: Boolean,
        val recoveryEmailPattern: String?,
        val error: String? = null,
    ) : TdAuthState

    /** Telegram wants an email address before the code step. */
    data class WaitEmailAddress(val error: String? = null) : TdAuthState

    /** Waiting for the code sent to the email address. */
    data class WaitEmailCode(val pattern: String?, val error: String? = null) : TdAuthState

    /** Sign-in by scanning a QR code from another, already logged-in device. */
    data class WaitQrScan(val link: String) : TdAuthState

    /** Signed in and ready to use. */
    data object Ready : TdAuthState

    /** Logging out or shutting down. */
    data object Closing : TdAuthState

    /** Session finished; a restart is needed to use it again. */
    data object Closed : TdAuthState

    /** Something went wrong outside the normal flow. */
    data class Failed(val message: String) : TdAuthState
}

/** Coarse connectivity, surfaced as a banner in the UI. */
enum class TdConnectionState(val label: String) {
    UNKNOWN("—"),
    WAITING_FOR_NETWORK("Menunggu jaringan"),
    CONNECTING_TO_PROXY("Menyambung ke proxy"),
    CONNECTING("Menyambung"),
    UPDATING("Memperbarui"),
    READY("Tersambung"),
}
