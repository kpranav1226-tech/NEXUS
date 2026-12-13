package com.novapad.bthid.ecosystem

import com.novapad.bthid.core.connections.TransportType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NexusEcosystemTest {

    @Test
    fun capabilityManifest_supportsAndPermissionLookup() {
        val manifest = CapabilityManifest(
            deviceId = "pc-01",
            displayName = "PRANAV-PC",
            deviceType = NexusDeviceType.WINDOWS_PC,
            platform = "windows",
            osVersion = "Windows 11",
            transports = listOf("wifi.tls_tcp", "bluetooth.hid"),
            capabilities = listOf(
                NexusCapabilityId.INPUT_MOUSE.wireId,
                NexusCapabilityId.TELEMETRY_PC.wireId
            ),
            permissions = mapOf("deviceInfo" to "granted")
        )
        assertEquals("pc-01", manifest.deviceId)
        assertEquals(NexusDeviceType.WINDOWS_PC, manifest.deviceType)
        assertTrue(manifest.supports(NexusCapabilityId.INPUT_MOUSE))
        assertFalse(manifest.supports(NexusCapabilityId.TELEMETRY_ANDROID))
        assertEquals("granted", manifest.permissionState("deviceInfo"))
        assertEquals("not_requested", manifest.permissionState("screenCapture"))
    }

    @Test
    fun transferJob_progressCalculation() {
        val job = TransferJob(
            jobId = "j1",
            sourceId = "s1",
            targetId = "t1",
            fileName = "photo.jpg",
            totalBytes = 1000L,
            bytesTransferred = 250L,
            direction = TransferDirection.SEND,
            state = TransferState.TRANSFERRING
        )
        assertEquals(0.25f, job.progress, 0.001f)
    }

    @Test
    fun notificationSyncRepository_respectsOptInAndFiltering() {
        NotificationSyncRepository.clearHistory()
        NotificationSyncRepository.setSyncEnabled(false)
        NotificationSyncRepository.onNotificationPosted(
            SyncedNotification("k1", "com.example.msg", "Messages", "Hi", "Hello", 1000L)
        )
        assertTrue(NotificationSyncRepository.notifications.value.isEmpty())

        NotificationSyncRepository.setSyncEnabled(true)
        NotificationSyncRepository.togglePackageFilter("com.blocked.app")
        NotificationSyncRepository.onNotificationPosted(
            SyncedNotification("k2", "com.blocked.app", "Blocked", "Secret", "Hidden", 1001L)
        )
        assertTrue(NotificationSyncRepository.notifications.value.isEmpty())

        NotificationSyncRepository.onNotificationPosted(
            SyncedNotification("k3", "com.example.msg", "Messages", "Update", "Ready", 1002L)
        )
        assertEquals(1, NotificationSyncRepository.notifications.value.size)
        NotificationSyncRepository.dismiss("k3")
        assertTrue(NotificationSyncRepository.notifications.value.isEmpty())
    }

    @Test
    fun transportType_andEcosystemStates_remainDistinct() {
        assertEquals(4, TransportType.entries.size)
        assertEquals(8, EcosystemConnectionState.entries.size)
        assertEquals(7, CapabilityAvailability.entries.size)
        assertEquals(NexusCapabilityId.INPUT_MOUSE, NexusCapabilityId.fromWireId("input.mouse"))
    }
}
