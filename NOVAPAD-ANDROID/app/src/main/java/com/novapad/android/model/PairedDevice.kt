package com.novapad.android.model

data class PairedDevice(
    val deviceId: String,
    val name: String,
    val ipAddress: String,
    val tcpPort: Int = 19750,
    val sessionToken: ByteArray = ByteArray(0),
    val tokenExpiry: Long = 0L,
    val lastConnected: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PairedDevice) return false
        return deviceId == other.deviceId
    }

    override fun hashCode() = deviceId.hashCode()
}
