package com.novapad.bthid.ecosystem

import com.novapad.bthid.core.connections.TransportType

enum class TargetDeviceType(val label: String, val subtitle: String) {
    MOBILE_PHONE(
        label = "MOBILE PHONE",
        subtitle = "Connect and interact with another Android smartphone."
    ),
    LAPTOP_PC(
        label = "LAPTOP / PC",
        subtitle = "Connect and control a Windows computer."
    )
}

enum class WorkspaceFeatureId(
    val label: String,
    val capability: NexusCapabilityId?
) {
    // Mobile Phone Workspace features
    REMOTE_PHONE_CONTROL("Remote Phone Control", NexusCapabilityId.REMOTE_ASSISTANCE),
    REMOTE_TOUCHPAD("Remote Touchpad", NexusCapabilityId.INPUT_MOUSE),
    REMOTE_KEYBOARD("Remote Keyboard", NexusCapabilityId.INPUT_KEYBOARD),
    MOBILE_GAMEPAD("Mobile Gamepad", NexusCapabilityId.INPUT_GAMEPAD),
    MEDIA_CONTROL("Media Control", NexusCapabilityId.MEDIA_CONTROL),
    DEVICE_INFORMATION("Device Information", NexusCapabilityId.TELEMETRY_ANDROID),

    // Laptop / PC Workspace features
    WIRELESS_MOUSE("Wireless Mouse", NexusCapabilityId.INPUT_MOUSE),
    WIRELESS_KEYBOARD("Wireless Keyboard", NexusCapabilityId.INPUT_KEYBOARD),
    GYROSCOPE_AIR_MOUSE("Gyroscope Air Mouse", NexusCapabilityId.INPUT_AIR_MOUSE),
    PC_GAMEPAD("PC Gamepad", NexusCapabilityId.INPUT_GAMEPAD),
    PC_MONITOR("PC Monitor", NexusCapabilityId.TELEMETRY_PC),
    WINDOWS_TOOLS("Windows Tools", NexusCapabilityId.WINDOWS_TOOLS),
    MACRO_STUDIO("Macro Studio", null),
    LAYOUT_STUDIO("Layout Studio", null),

    // Shared ecosystem features (filtered per target manifest)
    SCREEN_SHARING("Screen Sharing", NexusCapabilityId.SCREEN_SHARE),
    FILE_TRANSFER("File Transfer", NexusCapabilityId.FILE_TRANSFER),
    CLIPBOARD_SHARING("Clipboard Sharing", NexusCapabilityId.CLIPBOARD_SHARE),
    CONNECTION_MANAGEMENT("Connection Management", null)
}

typealias DeviceCapabilityManifest = CapabilityManifest
typealias ConnectionSession = NexusSession

data class WorkspaceFeatureItem(
    val feature: WorkspaceFeatureId,
    val availability: CapabilityAvailability,
    val detail: String
)

data class WorkspaceConfiguration(
    val targetType: TargetDeviceType,
    val title: String,
    val subtitle: String,
    val features: List<WorkspaceFeatureItem>,
    val targetDeviceName: String?,
    val connectionState: EcosystemConnectionState
)

/**
 * Reusable Adaptive Workspace Manager.
 * Uses [TargetDeviceType], [DeviceCapabilityManifest], [ConnectionSession], and [WorkspaceConfiguration]
 * to strictly isolate Mobile Phone and Laptop/PC workspaces and validate target OS/device type.
 */
object AdaptiveWorkspaceManager {

    private val mobileFeatureOrder = listOf(
        WorkspaceFeatureId.REMOTE_PHONE_CONTROL,
        WorkspaceFeatureId.REMOTE_TOUCHPAD,
        WorkspaceFeatureId.REMOTE_KEYBOARD,
        WorkspaceFeatureId.MOBILE_GAMEPAD,
        WorkspaceFeatureId.SCREEN_SHARING,
        WorkspaceFeatureId.FILE_TRANSFER,
        WorkspaceFeatureId.CLIPBOARD_SHARING,
        WorkspaceFeatureId.MEDIA_CONTROL,
        WorkspaceFeatureId.DEVICE_INFORMATION,
        WorkspaceFeatureId.CONNECTION_MANAGEMENT
    )

    private val pcFeatureOrder = listOf(
        WorkspaceFeatureId.WIRELESS_MOUSE,
        WorkspaceFeatureId.WIRELESS_KEYBOARD,
        WorkspaceFeatureId.GYROSCOPE_AIR_MOUSE,
        WorkspaceFeatureId.PC_GAMEPAD,
        WorkspaceFeatureId.PC_MONITOR,
        WorkspaceFeatureId.WINDOWS_TOOLS,
        WorkspaceFeatureId.FILE_TRANSFER,
        WorkspaceFeatureId.CLIPBOARD_SHARING,
        WorkspaceFeatureId.SCREEN_SHARING,
        WorkspaceFeatureId.MACRO_STUDIO,
        WorkspaceFeatureId.LAYOUT_STUDIO,
        WorkspaceFeatureId.CONNECTION_MANAGEMENT
    )

    /**
     * Validates that the discovered/paired target's actual OS & device type matches the selected category.
     * Category selection is an initial filter, never proof of identity or compatibility.
     */
    fun validateTargetMatchesCategory(
        selectedCategory: TargetDeviceType,
        manifest: DeviceCapabilityManifest
    ): Pair<Boolean, String> {
        val actual = manifest.deviceType
        return when (selectedCategory) {
            TargetDeviceType.MOBILE_PHONE -> {
                if (actual == NexusDeviceType.ANDROID_PHONE || manifest.platform.equals("android", ignoreCase = true)) {
                    true to "Validated Android smartphone (${manifest.osVersion})"
                } else {
                    false to "Category mismatch: expected Android phone, but target reported ${manifest.platform} (${actual.label})."
                }
            }
            TargetDeviceType.LAPTOP_PC -> {
                if (actual == NexusDeviceType.WINDOWS_PC || manifest.platform.equals("windows", ignoreCase = true)) {
                    true to "Validated Windows PC (${manifest.osVersion})"
                } else {
                    false to "Category mismatch: expected Windows PC, but target reported ${manifest.platform} (${actual.label})."
                }
            }
        }
    }

    fun buildWorkspace(
        selectedCategory: TargetDeviceType,
        manifest: DeviceCapabilityManifest?,
        session: ConnectionSession?,
        resolvedCapabilities: List<ResolvedCapability>,
        connectionState: EcosystemConnectionState
    ): WorkspaceConfiguration {
        val order = when (selectedCategory) {
            TargetDeviceType.MOBILE_PHONE -> mobileFeatureOrder
            TargetDeviceType.LAPTOP_PC -> pcFeatureOrder
        }

        val resolvedMap = resolvedCapabilities.associateBy { it.capability }

        val items = order.mapNotNull { feature ->
            val capId = feature.capability
            if (capId == null) {
                WorkspaceFeatureItem(
                    feature = feature,
                    availability = CapabilityAvailability.AVAILABLE,
                    detail = "Workspace utility"
                )
            } else if (manifest == null) {
                // Before connection/manifest retrieval, show category baseline as Unavailable until paired
                WorkspaceFeatureItem(
                    feature = feature,
                    availability = CapabilityAvailability.UNAVAILABLE,
                    detail = "Connect a ${selectedCategory.label.lowercase()} to detect support"
                )
            } else {
                val res = resolvedMap[capId]
                val avail = res?.availability ?: CapabilityAvailability.UNSUPPORTED
                // Never show unsupported features when a real manifest is loaded
                if (avail == CapabilityAvailability.UNSUPPORTED && selectedCategory == TargetDeviceType.MOBILE_PHONE) {
                    null
                } else {
                    WorkspaceFeatureItem(
                        feature = feature,
                        availability = avail,
                        detail = res?.reason ?: "Detected via manifest"
                    )
                }
            }
        }

        return WorkspaceConfiguration(
            targetType = selectedCategory,
            title = if (selectedCategory == TargetDeviceType.MOBILE_PHONE) {
                "Mobile Phone Workspace"
            } else {
                "Laptop / PC Workspace"
            },
            subtitle = session?.let { "Session ${it.sessionId.take(8)} • ${connectionState.label}" }
                ?: "Select & pair a ${selectedCategory.label.lowercase()}",
            features = items,
            targetDeviceName = manifest?.displayName,
            connectionState = connectionState
        )
    }
}
