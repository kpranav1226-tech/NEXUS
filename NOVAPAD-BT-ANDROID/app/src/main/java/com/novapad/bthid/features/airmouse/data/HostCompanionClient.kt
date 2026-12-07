package com.novapad.bthid.features.airmouse.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket

sealed class CompanionStatus {
    data object Unconfigured : CompanionStatus()
    data class Connected(val hostName: String, val width: Int, val height: Int) : CompanionStatus()
    data class Unavailable(val reason: String) : CompanionStatus()
}

sealed class RecenterResult {
    data class Success(val x: Int, val y: Int, val width: Int, val height: Int, val host: String) : RecenterResult()
    data class Failure(val reason: String) : RecenterResult()
}

/**
 * Authenticated TCP JSON client for the optional NEXUS Host Companion running on the PC.
 * Never fakes success: reports exact host confirmation or failure reason.
 */
class HostCompanionClient {

    suspend fun checkStatus(host: String, port: Int, token: String): CompanionStatus {
        val cleanHost = host.trim()
        if (cleanHost.isEmpty()) return CompanionStatus.Unconfigured
        val resp = sendCommand(cleanHost, port, token, "STATUS")
            ?: return CompanionStatus.Unavailable("Companion unreachable at $cleanHost:$port")

        return if (resp.optBoolean("ok", false)) {
            CompanionStatus.Connected(
                hostName = resp.optString("host", cleanHost),
                width = resp.optInt("width", 0),
                height = resp.optInt("height", 0)
            )
        } else {
            CompanionStatus.Unavailable(resp.optString("error", "Rejected by companion"))
        }
    }

    suspend fun recenterCursor(host: String, port: Int, token: String): RecenterResult {
        val cleanHost = host.trim()
        if (cleanHost.isEmpty()) {
            return RecenterResult.Failure(
                "Host Companion IP not configured. Set PC IP & Token in Air Mouse Settings for exact screen-center recenter."
            )
        }
        val resp = sendCommand(cleanHost, port, token, "RECENTER_CURSOR")
            ?: return RecenterResult.Failure("Host Companion unavailable at $cleanHost:$port. Start nexus_companion.py on PC.")

        return if (resp.optBoolean("ok", false)) {
            RecenterResult.Success(
                x = resp.optInt("x", 0),
                y = resp.optInt("y", 0),
                width = resp.optInt("width", 0),
                height = resp.optInt("height", 0),
                host = resp.optString("host", cleanHost)
            )
        } else {
            RecenterResult.Failure(resp.optString("error", "Recenter failed on host"))
        }
    }

    private suspend fun sendCommand(host: String, port: Int, token: String, cmd: String): JSONObject? =
        withContext(Dispatchers.IO) {
            var socket: Socket? = null
            try {
                socket = Socket()
                socket.connect(InetSocketAddress(host, port), 1500)
                socket.soTimeout = 1500
                val payload = JSONObject().apply {
                    put("cmd", cmd)
                    put("token", token.trim())
                }.toString() + "\n"
                socket.getOutputStream().write(payload.toByteArray(Charsets.UTF_8))
                socket.getOutputStream().flush()

                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                val line = reader.readLine() ?: return@withContext null
                JSONObject(line)
            } catch (_: Exception) {
                null
            } finally {
                try {
                    socket?.close()
                } catch (_: Exception) {
                }
            }
        }
}
