package com.novapad.android.model

/**
 * Sealed class representing the connection state machine.
 * DISCONNECTED → DISCOVERING → PAIRING → PAIRED → SESSION_ACTIVE → DISCONNECTED
 */
sealed class ConnectionState {
    /** No connection. Initial state. */
    data object Disconnected : ConnectionState()

    /** Broadcasting discovery pings, searching for PCs. */
    data object Discovering : ConnectionState()

    /** TCP connected to a PC, performing PIN-based pairing. */
    data class Pairing(val pcName: String, val pcAddress: String) : ConnectionState()

    /** Successfully paired; session token stored. Ready to start a session. */
    data class Paired(val pcName: String, val pcAddress: String) : ConnectionState()

    /** Active input session — streaming controller data. */
    data class SessionActive(
        val pcName: String,
        val pcAddress: String,
        val latencyMs: Float = 0f
    ) : ConnectionState()

    /** Connection lost or error. */
    data class Error(val message: String) : ConnectionState()

    val displayName: String
        get() = when (this) {
            is Disconnected -> "Disconnected"
            is Discovering -> "Discovering..."
            is Pairing -> "Pairing with $pcName"
            is Paired -> "Paired with $pcName"
            is SessionActive -> "Connected to $pcName"
            is Error -> "Error: $message"
        }

    val isConnected: Boolean
        get() = this is SessionActive
}
