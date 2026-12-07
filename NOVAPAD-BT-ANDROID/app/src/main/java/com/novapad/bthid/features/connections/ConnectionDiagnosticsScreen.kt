package com.novapad.bthid.features.connections

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.core.connections.UniversalConnectionManager
import com.novapad.bthid.ui.components.NexusPanel
import com.novapad.bthid.ui.components.NexusSectionTitle
import com.novapad.bthid.ui.theme.NexusBackground
import com.novapad.bthid.ui.theme.NexusError
import com.novapad.bthid.ui.theme.NexusPrimary
import com.novapad.bthid.ui.theme.NexusSecondary
import com.novapad.bthid.ui.theme.NexusTextPrimary
import com.novapad.bthid.ui.theme.NexusTextSecondary
import java.text.DateFormat
import java.util.Date

@Composable
fun ConnectionDiagnosticsScreen(
    manager: UniversalConnectionManager,
    onBack: () -> Unit
) {
    val snapshot by manager.snapshot.collectAsState()
    val monState by manager.monitorClient.uiState.collectAsState()
    val usbCable by manager.usbManager.usbCableConnected.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = NexusTextPrimary)
            }
            Text(
                text = "Connection Diagnostics",
                color = NexusTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NexusSectionTitle("Transport Status")
            NexusPanel(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DiagRow("Bluetooth HID", "${snapshot.bluetoothHid.state.label} (${snapshot.bluetoothHid.detail})")
                    DiagRow("Wi-Fi Direct Support", if (snapshot.wifiDirect.supported) "Supported" else "Unsupported")
                    DiagRow("Wi-Fi Direct Status", "${snapshot.wifiDirect.state.label} (${snapshot.wifiDirect.detail})")
                    DiagRow("Same-Wi-Fi Discovery", "${snapshot.sameWifi.state.label} (${snapshot.sameWifi.detail})")
                    DiagRow("USB Cable / RNDIS", "${if (usbCable) "Cable Attached" else "No Cable"} • ${snapshot.usb.state.label}")
                }
            }

            NexusSectionTitle("Telemetry Security & Session")
            NexusPanel(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val activeT = snapshot.activeTelemetryTransport
                    val activeStatus = activeT?.let { snapshot.statusFor(it) }
                    DiagRow("Current Transport", activeT?.label ?: "None")
                    DiagRow("Companion Availability", if (monState.snapshot != null) "Online" else "Not Connected")
                    DiagRow("Authentication", if (activeStatus?.authenticated == true) "Token Verified" else "Not Authenticated")
                    DiagRow("Encryption", if (activeStatus?.encrypted == true) "TLS 1.2+ (SHA-256 Pinned)" else "Inactive")
                    DiagRow(
                        "Last Telemetry",
                        monState.lastUpdatedMs?.let {
                            DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(it))
                        } ?: "Never"
                    )
                    val lastFailure = listOfNotNull(
                        snapshot.wifiDirect.errorReason,
                        snapshot.sameWifi.errorReason,
                        snapshot.usb.errorReason
                    ).firstOrNull()
                    if (lastFailure != null) {
                        DiagRow("Failure Reason", lastFailure, isError = true)
                    }
                }
            }

            NexusSectionTitle("Troubleshooting Guidance")
            NexusPanel(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "• Bluetooth HID works independently over Bluetooth even when Wi-Fi Direct, Same Wi-Fi, or USB are disconnected.",
                        color = NexusTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    Text(
                        text = "• Wi-Fi Direct requires Nearby Wi-Fi permission (Android 13+) or Location permission (Android 9-12) and a Windows Wi-Fi adapter with Wi-Fi Direct support.",
                        color = NexusTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    Text(
                        text = "• Same Wi-Fi requires both devices on the same non-isolated Wi-Fi subnet with Windows Firewall allowing UDP 5353/47724 and TCP 47725.",
                        color = NexusTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    Text(
                        text = "• USB requires a data-capable USB cable and Android USB Tethering enabled so Windows exposes the RNDIS network link.",
                        color = NexusTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagRow(label: String, value: String, isError: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(label, color = NexusTextSecondary, fontSize = 12.sp, modifier = Modifier.weight(0.42f))
        Text(
            text = value,
            color = if (isError) NexusError else NexusTextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.58f)
        )
    }
}
