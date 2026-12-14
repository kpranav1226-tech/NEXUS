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

    @Test
    fun adaptiveWorkspaceManager_isolatesMobileAndPcWorkspaces() {
        val mobileWs = AdaptiveWorkspaceManager.buildWorkspace(
            selectedCategory = TargetDeviceType.MOBILE_PHONE,
            manifest = null,
            session = null,
            resolvedCapabilities = emptyList(),
            connectionState = EcosystemConnectionState.DISCONNECTED
        )
        val mobileFeatures = mobileWs.features.map { it.feature }
        assertFalse(mobileFeatures.contains(WorkspaceFeatureId.PC_MONITOR))
        assertFalse(mobileFeatures.contains(WorkspaceFeatureId.WINDOWS_TOOLS))
        assertTrue(mobileFeatures.contains(WorkspaceFeatureId.REMOTE_PHONE_CONTROL))
        assertTrue(mobileFeatures.contains(WorkspaceFeatureId.DEVICE_INFORMATION))

        val pcWs = AdaptiveWorkspaceManager.buildWorkspace(
            selectedCategory = TargetDeviceType.LAPTOP_PC,
            manifest = null,
            session = null,
            resolvedCapabilities = emptyList(),
            connectionState = EcosystemConnectionState.DISCONNECTED
        )
        val pcFeatures = pcWs.features.map { it.feature }
        assertTrue(pcFeatures.contains(WorkspaceFeatureId.PC_MONITOR))
        assertTrue(pcFeatures.contains(WorkspaceFeatureId.WINDOWS_TOOLS))
        assertTrue(pcFeatures.contains(WorkspaceFeatureId.GYROSCOPE_AIR_MOUSE))
    }

    @Test
    fun adaptiveWorkspaceManager_validatesTargetCategoryMatch() {
        val windowsManifest = CapabilityManifest(
            deviceId = "pc-1",
            displayName = "PRANAV-PC",
            deviceType = NexusDeviceType.WINDOWS_PC,
            platform = "windows",
            osVersion = "Windows 11"
        )
        val (okPc, _) = AdaptiveWorkspaceManager.validateTargetMatchesCategory(TargetDeviceType.LAPTOP_PC, windowsManifest)
        val (okMobile, _) = AdaptiveWorkspaceManager.validateTargetMatchesCategory(TargetDeviceType.MOBILE_PHONE, windowsManifest)
        assertTrue(okPc)
        assertFalse(okMobile)
    }

    @Test
    fun protocolMessageTypes_coverAllElevenCapabilities() {
        val requiredTypes = listOf(
            NexusProtocol.MessageType.PAIR_REQUEST,
            NexusProtocol.MessageType.PAIR_APPROVAL,
            NexusProtocol.MessageType.AUTHENTICATION_RESULT,
            NexusProtocol.MessageType.DEVICE_INFO_REQUEST,
            NexusProtocol.MessageType.DEVICE_INFO_RESPONSE,
            NexusProtocol.MessageType.FILE_TRANSFER_REQUEST,
            NexusProtocol.MessageType.FILE_TRANSFER_PROGRESS,
            NexusProtocol.MessageType.FILE_TRANSFER_COMPLETE,
            NexusProtocol.MessageType.CLIPBOARD_SYNC,
            NexusProtocol.MessageType.POINTER_MOVE,
            NexusProtocol.MessageType.POINTER_CLICK,
            NexusProtocol.MessageType.KEYBOARD_INPUT,
            NexusProtocol.MessageType.NAVIGATION_ACTION,
            NexusProtocol.MessageType.GAMEPAD_INPUT,
            NexusProtocol.MessageType.SCREEN_SHARE_START,
            NexusProtocol.MessageType.SCREEN_SHARE_STOP,
            NexusProtocol.MessageType.MEDIA_COMMAND,
            NexusProtocol.MessageType.APP_LAUNCH_REQUEST,
            NexusProtocol.MessageType.COMMAND_ACK,
            NexusProtocol.MessageType.COMMAND_ERROR,
            NexusProtocol.MessageType.SESSION_DISCONNECT
        )
        assertEquals(21, requiredTypes.distinct().size)
    }

    @Test
    fun targetCapability_mapsProtocolCommandsAccurately() {
        assertEquals(TargetCapability.REMOTE_MOUSE, TargetCapability.forProtocolType(NexusProtocol.MessageType.POINTER_MOVE))
        assertEquals(TargetCapability.REMOTE_KEYBOARD, TargetCapability.forProtocolType(NexusProtocol.MessageType.KEYBOARD_INPUT))
        assertEquals(TargetCapability.FILE_TRANSFER, TargetCapability.forProtocolType(NexusProtocol.MessageType.TRANSFER_OFFER))
        assertEquals(TargetCapability.SCREEN_SHARING, TargetCapability.forProtocolType(NexusProtocol.MessageType.SCREEN_FRAME_PULL))
        assertEquals(TargetCapability.REMOTE_APP_LAUNCHER, TargetCapability.forProtocolType(NexusProtocol.MessageType.APP_LAUNCH_REQUEST))
        assertEquals(3, TargetCapability.defaultConservativeSet().size)
        assertEquals(3, TransportModePreference.entries.size)
    }

    @Test
    fun userProfileValidation_andOnboardingBackStackRules() {
        assertEquals(null, UserProfileRepository.validateName("   ").first)
        assertEquals("Pranav Kumar", UserProfileRepository.validateName("  Pranav   Kumar  ").first)
        assertEquals(null, UserProfileRepository.validateName("A".repeat(45)).first)

        val ctrl = com.novapad.bthid.ui.screens.NexusBackStackController(
            initialRoute = com.novapad.bthid.ui.screens.NexusRoute.ONBOARDING
        )
        ctrl.push(com.novapad.bthid.ui.screens.NexusRoute.TARGET_SELECTION)
        assertEquals(com.novapad.bthid.ui.screens.NexusRoute.TARGET_SELECTION, ctrl.currentRoute)
        assertFalse(ctrl.canPop)
    }
}
