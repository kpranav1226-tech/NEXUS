package com.novapad.android.model

/**
 * Represents a PC discovered via UDP broadcast.
 */
data class DiscoveredPc(
    val name: String,
    val ipAddress: String,
    val tcpPort: Int,
    val sessionAvailable: Boolean,
    val lastSeen: Long = System.currentTimeMillis()
)
