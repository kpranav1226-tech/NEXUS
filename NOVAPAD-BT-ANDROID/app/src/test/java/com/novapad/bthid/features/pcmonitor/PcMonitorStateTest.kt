package com.novapad.bthid.features.pcmonitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PcMonitorStateTest {

    @Test
    fun `history buffer bounds samples to max capacity`() {
        val buf = TelemetryHistoryBuffer(maxSamples = 5)
        for (i in 1..8) {
            buf.addSample(
                TelemetrySample(
                    timestampMs = i * 1000L,
                    cpuPercent = i * 10f,
                    gpuPercent = null,
                    ramPercent = 50f,
                    netDownKbps = 10f,
                    netUpKbps = 5f,
                    diskReadMbps = 1f,
                    diskWriteMbps = 0.5f
                )
            )
        }
        assertEquals(5, buf.size())
        val all = buf.samplesForRange(GraphTimeRange.ONE_HOUR, nowMs = 9000L)
        assertEquals(5, all.size)
        assertEquals(40f, all.first().cpuPercent)
        assertEquals(80f, all.last().cpuPercent)
    }

    @Test
    fun `history buffer filters by time range`() {
        val buf = TelemetryHistoryBuffer(maxSamples = 100)
        val now = 1_000_000L
        // 2 minutes ago
        buf.addSample(TelemetrySample(now - 120_000L, 15f, null, 40f, 0f, 0f, 0f, 0f))
        // 30 seconds ago
        buf.addSample(TelemetrySample(now - 30_000L, 65f, null, 45f, 0f, 0f, 0f, 0f))

        val oneMin = buf.samplesForRange(GraphTimeRange.ONE_MIN, nowMs = now)
        val fiveMin = buf.samplesForRange(GraphTimeRange.FIVE_MIN, nowMs = now)

        assertEquals(1, oneMin.size)
        assertEquals(65f, oneMin.first().cpuPercent)
        assertEquals(2, fiveMin.size)
    }

    @Test
    fun `alert evaluator flags high cpu, ram, disk, and unavailable temperature is not flagged`() {
        val snapshot = PcTelemetrySnapshot(
            timestampMs = 1000L,
            companionVersion = "1.0.0",
            cpu = CpuTelemetry(
                model = "Test CPU",
                utilizationPercent = 94f,
                temperatureC = null,
                temperatureStatus = SensorAvailability.ACCESS_DENIED
            ),
            gpu = GpuTelemetry(
                model = "Test GPU",
                temperatureC = 88f,
                temperatureStatus = SensorAvailability.AVAILABLE
            ),
            ram = RamTelemetry(usagePercent = 88f),
            storage = StorageTelemetry(
                drives = listOf(DriveTelemetry("C:\\", "NTFS", 100L, 92L, 8L, 92f))
            ),
            network = NetworkTelemetry(),
            battery = BatteryTelemetry(present = true, percent = 15f, powerPlugged = false, state = "DISCHARGING"),
            processes = emptyList(),
            fans = emptyList(),
            fanStatus = SensorAvailability.UNAVAILABLE,
            sensorSource = "NONE",
            hardware = HardwareInfo(hostname = "WIN-PC")
        )
        val alerts = AlertEvaluator.evaluate(snapshot, AlertThresholds())
        val ids = alerts.map { it.id }.toSet()
        assertTrue("cpu_high" in ids)
        assertTrue("ram_high" in ids)
        assertTrue("gpu_temp" in ids)
        assertTrue("disk_C:\\" in ids)
        assertTrue("battery_low" in ids)
        assertTrue("cpu_temp" !in ids)
    }

    @Test
    fun `sensor availability maps wire statuses honestly`() {
        assertEquals(SensorAvailability.AVAILABLE, SensorAvailability.fromWire("AVAILABLE"))
        assertEquals(SensorAvailability.ACCESS_DENIED, SensorAvailability.fromWire("ACCESS_DENIED"))
        assertEquals(SensorAvailability.UNSUPPORTED, SensorAvailability.fromWire("UNSUPPORTED"))
        assertEquals(SensorAvailability.READ_ERROR, SensorAvailability.fromWire("READ_ERROR"))
        assertEquals(SensorAvailability.UNAVAILABLE, SensorAvailability.fromWire(null))
    }

    @Test
    fun `multiple discovered computers match trusted paired pcs by companionId even if ip changes`() {
        val paired = listOf(
            PairedPcProfile(
                id = "p1",
                companionId = "comp-alpha",
                hostname = "ALPHA-PC",
                host = "192.168.1.10",
                port = 47725,
                token = "tok1",
                certSha256 = "AA"
            )
        )
        val discovered = listOf(
            DiscoveredPc("comp-alpha", "ALPHA-PC", "ALPHA-PC", "Windows 11", "192.168.1.44", 47725, "AA"),
            DiscoveredPc("comp-beta", "BETA-PC", "BETA-PC", "Windows 10", "192.168.1.55", 47725, "BB")
        )
        val matched = discovered.filter { d ->
            paired.any { p -> d.companionId == p.companionId || (p.host == d.host && p.port == d.port) }
        }
        assertEquals(1, matched.size)
        assertEquals("ALPHA-PC", matched.first().hostname)
        assertEquals("192.168.1.44", matched.first().host)
    }

    @Test
    fun `parsePairingUri validates version, expiry, and fields`() {
        val now = 1_700_000_000L
        val valid = TelemetryJsonParser.parsePairingUri(
            "NEXUS://PAIR?version=1&host=192.168.1.20&port=47725&session=abc123&token=tok999&exp=1700000120&fp=8FC34130",
            nowUnixSeconds = now
        )
        assertTrue(valid.isSuccess)
        assertEquals("192.168.1.20", valid.getOrThrow().host)
        assertEquals(47725, valid.getOrThrow().port)
        assertEquals("abc123", valid.getOrThrow().sessionId)

        val expired = TelemetryJsonParser.parsePairingUri(
            "NEXUS://PAIR?version=1&host=192.168.1.20&port=47725&session=abc&token=tok&exp=1699999999",
            nowUnixSeconds = now
        )
        assertTrue(expired.isFailure)

        val badVer = TelemetryJsonParser.parsePairingUri(
            "NEXUS://PAIR?version=9&host=192.168.1.20&port=47725&session=abc&token=tok",
            nowUnixSeconds = now
        )
        assertTrue(badVer.isFailure)
    }
}
