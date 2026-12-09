package com.novapad.bthid.features.pcmonitor

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class PcMonitorTab(val label: String) {
    OVERVIEW("Overview"),
    CPU("CPU"),
    GPU("GPU"),
    RAM("RAM"),
    STORAGE("Storage"),
    NETWORK("Network"),
    BATTERY("Battery"),
    PROCESSES("Processes"),
    HARDWARE("Hardware"),
    SETTINGS("Settings")
}

enum class SensorAvailability(val displayLabel: String) {
    AVAILABLE("Available"),
    PARTIAL("Partial"),
    UNAVAILABLE("Unavailable"),
    UNSUPPORTED("Unsupported"),
    ACCESS_DENIED("Access Denied"),
    READ_ERROR("Read Error");

    companion object {
        fun fromWire(raw: String?): SensorAvailability = when (raw?.uppercase()) {
            "AVAILABLE" -> AVAILABLE
            "PARTIAL" -> PARTIAL
            "UNSUPPORTED" -> UNSUPPORTED
            "ACCESS_DENIED" -> ACCESS_DENIED
            "READ_ERROR" -> READ_ERROR
            else -> UNAVAILABLE
        }
    }
}

enum class RefreshIntervalOption(val label: String, val millis: Long) {
    ONE_SEC("1s", 1000L),
    TWO_SEC("2s", 2000L),
    FIVE_SEC("5s", 5000L),
    TEN_SEC("10s", 10_000L)
}

enum class GraphTimeRange(val label: String, val durationSeconds: Int) {
    ONE_MIN("1m", 60),
    FIVE_MIN("5m", 300),
    THIRTY_MIN("30m", 1800),
    ONE_HOUR("1h", 3600)
}

enum class ProcessSortField(val label: String) {
    CPU("CPU %"),
    MEMORY("RAM MB"),
    NAME("Name")
}

enum class MonitorConnectionState(val label: String) {
    DISCONNECTED("Disconnected"),
    CONNECTING("Connecting"),
    CONNECTED("Connected"),
    AUTH_FAILED("Auth Failed"),
    TLS_ERROR("TLS Pin Mismatch"),
    ERROR("Connection Error")
}

data class PairedPcProfile(
    val id: String = UUID.randomUUID().toString(),
    val companionId: String = "",
    val hostname: String,
    val os: String = "Windows",
    val host: String,
    val port: Int = 47725,
    val token: String,
    val certSha256: String
)

enum class DiscoveryScanState(val label: String) {
    IDLE("Idle"),
    SEARCHING("Searching"),
    FOUND("Device found"),
    NO_DEVICES("Companion unavailable"),
    NETWORK_UNAVAILABLE("Local Wi-Fi required"),
    BLOCKED_OR_ERROR("Discovery blocked")
}

data class DiscoveredPc(
    val companionId: String,
    val serviceName: String,
    val hostname: String,
    val os: String,
    val host: String,
    val port: Int,
    val certFingerprintHint: String,
    val certSha256Full: String = "",
    val isPaired: Boolean = false,
    val discoverySource: String = "mDNS"
)

data class QrPairingUriPayload(
    val version: Int,
    val host: String,
    val port: Int,
    val sessionId: String,
    val token: String,
    val expiresAtUnix: Long,
    val certFingerprintPrefix: String
)

data class PairingChallenge(
    val challengeId: String,
    val companionId: String,
    val hostname: String,
    val os: String,
    val host: String,
    val port: Int,
    val certSha256: String,
    val expiresInSeconds: Int
)

data class AlertThresholds(
    val cpuHighPercent: Float = 90f,
    val ramHighPercent: Float = 85f,
    val tempHighC: Float = 85f,
    val diskHighPercent: Float = 90f,
    val batteryLowPercent: Float = 20f
)

data class ActiveAlert(
    val id: String,
    val title: String,
    val detail: String,
    val isCritical: Boolean
)

data class PcMonitorPreferences(
    val refreshInterval: RefreshIntervalOption = RefreshIntervalOption.TWO_SEC,
    val graphRange: GraphTimeRange = GraphTimeRange.FIVE_MIN,
    val thresholds: AlertThresholds = AlertThresholds(),
    val autoReconnect: Boolean = true,
    val pairedPcs: List<PairedPcProfile> = emptyList(),
    val activePcId: String? = null
) {
    val activePc: PairedPcProfile?
        get() = pairedPcs.firstOrNull { it.id == activePcId } ?: pairedPcs.firstOrNull()
}

data class CpuTelemetry(
    val model: String = "Unknown CPU",
    val utilizationPercent: Float = 0f,
    val perCorePercent: List<Float> = emptyList(),
    val temperatureC: Float? = null,
    val temperatureStatus: SensorAvailability = SensorAvailability.UNAVAILABLE,
    val clockMhz: Float? = null,
    val maxClockMhz: Float? = null,
    val physicalCores: Int = 0,
    val logicalThreads: Int = 0
)

data class GpuTelemetry(
    val model: String = "Unavailable",
    val utilizationPercent: Float? = null,
    val utilizationStatus: SensorAvailability = SensorAvailability.UNAVAILABLE,
    val temperatureC: Float? = null,
    val temperatureStatus: SensorAvailability = SensorAvailability.UNAVAILABLE,
    val memoryUsedMb: Float? = null,
    val memoryTotalMb: Float? = null,
    val memoryStatus: SensorAvailability = SensorAvailability.UNAVAILABLE,
    val clockMhz: Float? = null,
    val clockStatus: SensorAvailability = SensorAvailability.UNAVAILABLE,
    val driverVersion: String? = null,
    val source: String = "NONE"
)

data class RamTelemetry(
    val totalBytes: Long = 0L,
    val usedBytes: Long = 0L,
    val availableBytes: Long = 0L,
    val usagePercent: Float = 0f,
    val swapTotalBytes: Long = 0L,
    val swapUsedBytes: Long = 0L,
    val spec: String = "Unavailable"
)

data class DriveTelemetry(
    val mount: String,
    val fsType: String,
    val totalBytes: Long,
    val usedBytes: Long,
    val freeBytes: Long,
    val usagePercent: Float
)

data class StorageTelemetry(
    val readMbps: Float = 0f,
    val writeMbps: Float = 0f,
    val drives: List<DriveTelemetry> = emptyList()
)

data class NetInterfaceTelemetry(
    val name: String,
    val ipv4: String,
    val speedMbps: Int
)

data class NetworkTelemetry(
    val downloadKbps: Float = 0f,
    val uploadKbps: Float = 0f,
    val totalReceivedBytes: Long = 0L,
    val totalSentBytes: Long = 0L,
    val wifiSsid: String? = null,
    val wifiSignalPercent: Int? = null,
    val interfaces: List<NetInterfaceTelemetry> = emptyList()
)

data class BatteryTelemetry(
    val present: Boolean = false,
    val percent: Float? = null,
    val powerPlugged: Boolean? = null,
    val state: String = "UNAVAILABLE",
    val secondsRemaining: Int? = null
)

data class ProcessEntry(
    val pid: Int,
    val name: String,
    val cpuPercent: Float,
    val memoryMb: Float,
    val memoryPercent: Float,
    val status: String
)

data class FanTelemetry(
    val name: String,
    val rpm: Int
)

data class GpuAdapterInfo(
    val name: String,
    val driverVersion: String,
    val adapterRamMb: Float?
)

data class HardwareInfo(
    val hostname: String = "Unknown",
    val os: String = "Windows",
    val osVersion: String = "",
    val architecture: String = "",
    val uptimeSeconds: Long = 0L,
    val motherboard: String = "Unavailable",
    val bios: String = "Unavailable",
    val gpuAdapters: List<GpuAdapterInfo> = emptyList()
)

data class PcTelemetrySnapshot(
    val timestampMs: Long,
    val companionVersion: String,
    val cpu: CpuTelemetry,
    val gpu: GpuTelemetry,
    val ram: RamTelemetry,
    val storage: StorageTelemetry,
    val network: NetworkTelemetry,
    val battery: BatteryTelemetry,
    val processes: List<ProcessEntry>,
    val fans: List<FanTelemetry>,
    val fanStatus: SensorAvailability,
    val sensorSource: String,
    val hardware: HardwareInfo
)

data class TelemetrySample(
    val timestampMs: Long,
    val cpuPercent: Float,
    val gpuPercent: Float?,
    val ramPercent: Float,
    val netDownKbps: Float,
    val netUpKbps: Float,
    val diskReadMbps: Float,
    val diskWriteMbps: Float
)

class TelemetryHistoryBuffer(private val maxSamples: Int = 3600) {
    private val samples = ArrayDeque<TelemetrySample>()

    @Synchronized
    fun add(snapshot: PcTelemetrySnapshot) {
        if (samples.size >= maxSamples) {
            samples.removeFirst()
        }
        samples.addLast(
            TelemetrySample(
                timestampMs = snapshot.timestampMs,
                cpuPercent = snapshot.cpu.utilizationPercent,
                gpuPercent = snapshot.gpu.utilizationPercent,
                ramPercent = snapshot.ram.usagePercent,
                netDownKbps = snapshot.network.downloadKbps,
                netUpKbps = snapshot.network.uploadKbps,
                diskReadMbps = snapshot.storage.readMbps,
                diskWriteMbps = snapshot.storage.writeMbps
            )
        )
    }

    @Synchronized
    fun addSample(sample: TelemetrySample) {
        if (samples.size >= maxSamples) {
            samples.removeFirst()
        }
        samples.addLast(sample)
    }

    @Synchronized
    fun samplesForRange(range: GraphTimeRange, nowMs: Long = System.currentTimeMillis()): List<TelemetrySample> {
        val cutoff = nowMs - range.durationSeconds * 1000L
        return samples.filter { it.timestampMs >= cutoff }
    }

    @Synchronized
    fun clear() {
        samples.clear()
    }

    @Synchronized
    fun size(): Int = samples.size
}

object AlertEvaluator {
    fun evaluate(snapshot: PcTelemetrySnapshot, thresholds: AlertThresholds): List<ActiveAlert> {
        val alerts = mutableListOf<ActiveAlert>()
        if (snapshot.cpu.utilizationPercent >= thresholds.cpuHighPercent) {
            alerts.add(
                ActiveAlert(
                    id = "cpu_high",
                    title = "High CPU Usage",
                    detail = "${snapshot.cpu.utilizationPercent.toInt()}% (threshold ${thresholds.cpuHighPercent.toInt()}%)",
                    isCritical = snapshot.cpu.utilizationPercent >= 96f
                )
            )
        }
        if (snapshot.ram.usagePercent >= thresholds.ramHighPercent) {
            alerts.add(
                ActiveAlert(
                    id = "ram_high",
                    title = "High Memory Usage",
                    detail = "${snapshot.ram.usagePercent.toInt()}% used",
                    isCritical = snapshot.ram.usagePercent >= 95f
                )
            )
        }
        val cpuTemp = snapshot.cpu.temperatureC
        if (cpuTemp != null && cpuTemp >= thresholds.tempHighC) {
            alerts.add(
                ActiveAlert(
                    id = "cpu_temp",
                    title = "High CPU Temperature",
                    detail = "${cpuTemp.toInt()} °C",
                    isCritical = cpuTemp >= thresholds.tempHighC + 8f
                )
            )
        }
        val gpuTemp = snapshot.gpu.temperatureC
        if (gpuTemp != null && gpuTemp >= thresholds.tempHighC) {
            alerts.add(
                ActiveAlert(
                    id = "gpu_temp",
                    title = "High GPU Temperature",
                    detail = "${gpuTemp.toInt()} °C",
                    isCritical = gpuTemp >= thresholds.tempHighC + 8f
                )
            )
        }
        snapshot.storage.drives.forEach { drive ->
            if (drive.usagePercent >= thresholds.diskHighPercent) {
                alerts.add(
                    ActiveAlert(
                        id = "disk_${drive.mount}",
                        title = "Low Space on ${drive.mount}",
                        detail = "${drive.usagePercent.toInt()}% full",
                        isCritical = drive.usagePercent >= 96f
                    )
                )
            }
        }
        val batPct = snapshot.battery.percent
        if (snapshot.battery.present && snapshot.battery.powerPlugged == false &&
            batPct != null && batPct <= thresholds.batteryLowPercent
        ) {
            alerts.add(
                ActiveAlert(
                    id = "battery_low",
                    title = "Laptop Battery Low",
                    detail = "${batPct.toInt()}% remaining",
                    isCritical = batPct <= 10f
                )
            )
        }
        return alerts
    }
}

object TelemetryJsonParser {
    fun parsePairingUri(raw: String, nowUnixSeconds: Long = System.currentTimeMillis() / 1000L): Result<QrPairingUriPayload> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > 2048) {
            return Result.failure(IllegalArgumentException("Malformed or oversized QR payload"))
        }
        if (!trimmed.startsWith("NEXUS://PAIR?", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Invalid pairing scheme (expected NEXUS://PAIR)"))
        }
        val query = trimmed.substringAfter("?", "")
        val params = mutableMapOf<String, String>()
        for (pair in query.split("&")) {
            val idx = pair.indexOf('=')
            if (idx <= 0) continue
            val k = java.net.URLDecoder.decode(pair.substring(0, idx), "UTF-8").lowercase()
            val v = java.net.URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
            params[k] = v
        }
        val version = params["version"]?.toIntOrNull()
            ?: return Result.failure(IllegalArgumentException("Missing protocol version"))
        if (version != 1) {
            return Result.failure(IllegalArgumentException("Unsupported protocol version: $version"))
        }
        val host = params["host"]?.trim().orEmpty()
        val port = params["port"]?.toIntOrNull() ?: -1
        val sessionId = params["session"]?.trim().orEmpty()
        val token = params["token"]?.trim().orEmpty()
        val exp = params["exp"]?.toLongOrNull() ?: 0L
        val fp = params["fp"]?.trim()?.uppercase().orEmpty()

        if (host.isEmpty() || port !in 1..65535 || sessionId.isEmpty() || token.isEmpty()) {
            return Result.failure(IllegalArgumentException("Incomplete pairing URI parameters"))
        }
        if (exp > 0L && exp <= nowUnixSeconds) {
            return Result.failure(IllegalArgumentException("QR session has expired"))
        }
        return Result.success(
            QrPairingUriPayload(
                version = version,
                host = host,
                port = port,
                sessionId = sessionId,
                token = token,
                expiresAtUnix = exp,
                certFingerprintPrefix = fp
            )
        )
    }

    fun parsePairingPayload(rawJson: String): PairedPcProfile? {
        return try {
            val obj = JSONObject(rawJson.trim())
            val host = obj.optString("host", "").trim()
            val token = obj.optString("token", "").trim()
            val cert = obj.optString("certSha256", "").trim().uppercase()
            val port = obj.optInt("port", 47725)
            val hostname = obj.optString("hostname", host).ifBlank { host }
            val companionId = obj.optString("companionId", "")
            if (host.isEmpty() || token.isEmpty() || port !in 1..65535) {
                null
            } else {
                PairedPcProfile(
                    companionId = companionId,
                    hostname = hostname,
                    host = host,
                    port = port,
                    token = token,
                    certSha256 = cert
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    fun parseTelemetry(obj: JSONObject): PcTelemetrySnapshot {
        val cpuObj = obj.optJSONObject("cpu") ?: JSONObject()
        val perCoreArr = cpuObj.optJSONArray("perCorePercent") ?: JSONArray()
        val perCore = buildList {
            for (i in 0 until perCoreArr.length()) {
                add(perCoreArr.optDouble(i, 0.0).toFloat())
            }
        }
        val cpu = CpuTelemetry(
            model = cpuObj.optString("model", "Unknown CPU"),
            utilizationPercent = cpuObj.optDouble("utilizationPercent", 0.0).toFloat(),
            perCorePercent = perCore,
            temperatureC = optNullableFloat(cpuObj, "temperatureC"),
            temperatureStatus = SensorAvailability.fromWire(cpuObj.optString("temperatureStatus")),
            clockMhz = optNullableFloat(cpuObj, "clockMhz"),
            maxClockMhz = optNullableFloat(cpuObj, "maxClockMhz"),
            physicalCores = cpuObj.optInt("physicalCores", 0),
            logicalThreads = cpuObj.optInt("logicalThreads", 0)
        )

        val gpuObj = obj.optJSONObject("gpu") ?: JSONObject()
        val gpu = GpuTelemetry(
            model = gpuObj.optString("model", "Unavailable"),
            utilizationPercent = optNullableFloat(gpuObj, "utilizationPercent"),
            utilizationStatus = SensorAvailability.fromWire(gpuObj.optString("utilizationStatus")),
            temperatureC = optNullableFloat(gpuObj, "temperatureC"),
            temperatureStatus = SensorAvailability.fromWire(gpuObj.optString("temperatureStatus")),
            memoryUsedMb = optNullableFloat(gpuObj, "memoryUsedMb"),
            memoryTotalMb = optNullableFloat(gpuObj, "memoryTotalMb"),
            memoryStatus = SensorAvailability.fromWire(gpuObj.optString("memoryStatus")),
            clockMhz = optNullableFloat(gpuObj, "clockMhz"),
            clockStatus = SensorAvailability.fromWire(gpuObj.optString("clockStatus")),
            driverVersion = gpuObj.optString("driverVersion", "").ifBlank { null },
            source = gpuObj.optString("source", "NONE")
        )

        val ramObj = obj.optJSONObject("ram") ?: JSONObject()
        val ram = RamTelemetry(
            totalBytes = ramObj.optLong("totalBytes", 0L),
            usedBytes = ramObj.optLong("usedBytes", 0L),
            availableBytes = ramObj.optLong("availableBytes", 0L),
            usagePercent = ramObj.optDouble("usagePercent", 0.0).toFloat(),
            swapTotalBytes = ramObj.optLong("swapTotalBytes", 0L),
            swapUsedBytes = ramObj.optLong("swapUsedBytes", 0L),
            spec = ramObj.optString("spec", "Unavailable")
        )

        val storObj = obj.optJSONObject("storage") ?: JSONObject()
        val drivesArr = storObj.optJSONArray("drives") ?: JSONArray()
        val drives = buildList {
            for (i in 0 until drivesArr.length()) {
                val d = drivesArr.optJSONObject(i) ?: continue
                add(
                    DriveTelemetry(
                        mount = d.optString("mount", ""),
                        fsType = d.optString("fsType", ""),
                        totalBytes = d.optLong("totalBytes", 0L),
                        usedBytes = d.optLong("usedBytes", 0L),
                        freeBytes = d.optLong("freeBytes", 0L),
                        usagePercent = d.optDouble("usagePercent", 0.0).toFloat()
                    )
                )
            }
        }
        val storage = StorageTelemetry(
            readMbps = storObj.optDouble("readMbps", 0.0).toFloat(),
            writeMbps = storObj.optDouble("writeMbps", 0.0).toFloat(),
            drives = drives
        )

        val netObj = obj.optJSONObject("network") ?: JSONObject()
        val ifArr = netObj.optJSONArray("interfaces") ?: JSONArray()
        val interfaces = buildList {
            for (i in 0 until ifArr.length()) {
                val iface = ifArr.optJSONObject(i) ?: continue
                add(
                    NetInterfaceTelemetry(
                        name = iface.optString("name", ""),
                        ipv4 = iface.optString("ipv4", ""),
                        speedMbps = iface.optInt("speedMbps", 0)
                    )
                )
            }
        }
        val network = NetworkTelemetry(
            downloadKbps = netObj.optDouble("downloadKbps", 0.0).toFloat(),
            uploadKbps = netObj.optDouble("uploadKbps", 0.0).toFloat(),
            totalReceivedBytes = netObj.optLong("totalReceivedBytes", 0L),
            totalSentBytes = netObj.optLong("totalSentBytes", 0L),
            wifiSsid = if (netObj.isNull("wifiSsid")) null else netObj.optString("wifiSsid", "").ifBlank { null },
            wifiSignalPercent = if (netObj.isNull("wifiSignalPercent")) null else netObj.optInt("wifiSignalPercent"),
            interfaces = interfaces
        )

        val batObj = obj.optJSONObject("battery") ?: JSONObject()
        val battery = BatteryTelemetry(
            present = batObj.optBoolean("present", false),
            percent = optNullableFloat(batObj, "percent"),
            powerPlugged = if (batObj.isNull("powerPlugged")) null else batObj.optBoolean("powerPlugged"),
            state = batObj.optString("state", "UNAVAILABLE"),
            secondsRemaining = if (batObj.isNull("secondsRemaining")) null else batObj.optInt("secondsRemaining")
        )

        val procArr = obj.optJSONArray("processes") ?: JSONArray()
        val processes = buildList {
            for (i in 0 until procArr.length()) {
                val p = procArr.optJSONObject(i) ?: continue
                add(
                    ProcessEntry(
                        pid = p.optInt("pid", 0),
                        name = p.optString("name", "Unknown"),
                        cpuPercent = p.optDouble("cpuPercent", 0.0).toFloat(),
                        memoryMb = p.optDouble("memoryMb", 0.0).toFloat(),
                        memoryPercent = p.optDouble("memoryPercent", 0.0).toFloat(),
                        status = p.optString("status", "running")
                    )
                )
            }
        }

        val fanArr = obj.optJSONArray("fans") ?: JSONArray()
        val fans = buildList {
            for (i in 0 until fanArr.length()) {
                val f = fanArr.optJSONObject(i) ?: continue
                add(FanTelemetry(name = f.optString("name", "Fan"), rpm = f.optInt("rpm", 0)))
            }
        }

        val hwObj = obj.optJSONObject("hardware") ?: JSONObject()
        val gpuAdaptersArr = hwObj.optJSONArray("gpuAdapters") ?: JSONArray()
        val gpuAdapters = buildList {
            for (i in 0 until gpuAdaptersArr.length()) {
                val g = gpuAdaptersArr.optJSONObject(i) ?: continue
                add(
                    GpuAdapterInfo(
                        name = g.optString("name", "Unknown"),
                        driverVersion = g.optString("driverVersion", "Unknown"),
                        adapterRamMb = optNullableFloat(g, "adapterRamMb")
                    )
                )
            }
        }
        val hardware = HardwareInfo(
            hostname = hwObj.optString("hostname", "Unknown"),
            os = hwObj.optString("os", "Windows"),
            osVersion = hwObj.optString("osVersion", ""),
            architecture = hwObj.optString("architecture", ""),
            uptimeSeconds = hwObj.optLong("uptimeSeconds", 0L),
            motherboard = hwObj.optString("motherboard", "Unavailable"),
            bios = hwObj.optString("bios", "Unavailable"),
            gpuAdapters = gpuAdapters
        )

        return PcTelemetrySnapshot(
            timestampMs = obj.optLong("timestamp", System.currentTimeMillis()),
            companionVersion = obj.optString("companionVersion", "1.0.0"),
            cpu = cpu,
            gpu = gpu,
            ram = ram,
            storage = storage,
            network = network,
            battery = battery,
            processes = processes,
            fans = fans,
            fanStatus = SensorAvailability.fromWire(obj.optString("fanStatus")),
            sensorSource = obj.optString("sensorSource", "NONE"),
            hardware = hardware
        )
    }

    private fun optNullableFloat(obj: JSONObject, key: String): Float? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val d = obj.optDouble(key, Double.NaN)
        return if (d.isNaN()) null else d.toFloat()
    }
}
