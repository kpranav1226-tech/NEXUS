package com.novapad.bthid.core.connections

import com.novapad.bthid.features.pcmonitor.PairedPcProfile
import com.novapad.bthid.features.pcmonitor.PairingChallenge
import com.novapad.bthid.features.pcmonitor.PcMonitorClient
import com.novapad.bthid.features.pcmonitor.PcMonitorRepository

/**
 * Coordinates authenticated TLS pairing across Wi-Fi Direct, Same-Wi-Fi, and USB.
 * Persists encrypted credentials in ConnectionStateRepository and active monitor profile
 * in PcMonitorRepository.
 */
class DevicePairingManager(
    private val client: PcMonitorClient,
    private val connectionRepo: ConnectionStateRepository,
    private val monitorRepo: PcMonitorRepository
) {
    suspend fun requestOneTimeCode(
        host: String,
        port: Int,
        expectedCertSha256: String = ""
    ): Result<PairingChallenge> {
        return client.initiatePairing(host, port, expectedCertSha256)
    }

    suspend fun completeOneTimeCode(
        challenge: PairingChallenge,
        code: String,
        transport: TransportType
    ): Result<SavedComputerProfile> {
        val res = client.completePairing(challenge, code)
        return res.map { paired ->
            savePairedIdentity(paired, transport)
        }
    }

    suspend fun verifyAndSaveManualOrQr(
        paired: PairedPcProfile,
        transport: TransportType
    ): Pair<Boolean, String> {
        val (ok, msg) = client.testConnection(paired)
        if (ok) {
            savePairedIdentity(paired, transport)
        }
        return ok to msg
    }

    suspend fun savePairedIdentity(
        paired: PairedPcProfile,
        transport: TransportType
    ): SavedComputerProfile {
        monitorRepo.upsertPairedPc(paired)
        val profile = SavedComputerProfile(
            id = paired.companionId.ifBlank { paired.id },
            companionId = paired.companionId,
            hostname = paired.hostname,
            os = paired.os,
            lastLanHost = if (transport == TransportType.SAME_WIFI) paired.host else null,
            lastWifiDirectHost = if (transport == TransportType.WIFI_DIRECT) paired.host else null,
            lastUsbHost = if (transport == TransportType.USB) paired.host else null,
            port = paired.port,
            certSha256 = paired.certSha256,
            preferredTransport = transport,
            trusted = true,
            lastConnectedMs = System.currentTimeMillis(),
            availableTransports = setOf(transport)
        )
        connectionRepo.upsertSavedComputer(profile, rawToken = paired.token)
        return profile
    }
}
