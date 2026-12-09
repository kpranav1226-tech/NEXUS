package com.novapad.bthid.features.pcmonitor

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.novapad.bthid.ui.theme.NexusBackground
import com.novapad.bthid.ui.theme.NexusBorder
import com.novapad.bthid.ui.theme.NexusError
import com.novapad.bthid.ui.theme.NexusPrimary
import com.novapad.bthid.ui.theme.NexusSecondary
import com.novapad.bthid.ui.theme.NexusSurface
import com.novapad.bthid.ui.theme.NexusTextPrimary
import com.novapad.bthid.ui.theme.NexusTextSecondary
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

@Composable
fun QrScannerPairingDialog(
    client: PcMonitorClient,
    onDismiss: () -> Unit,
    onPaired: (PairedPcProfile) -> Unit,
    onSwitchToManual: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPerm = granted
    }

    var statusText by remember { mutableStateOf("Point camera at the NEXUS Companion QR code") }
    var isError by remember { mutableStateOf(false) }
    var isPairing by remember { mutableStateOf(false) }
    var scanLocked by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!hasCameraPerm) {
            permLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NexusSurface,
        title = {
            Text("Scan Windows Companion QR", color = NexusTextPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!hasCameraPerm) {
                    Text(
                        text = "Camera permission is required to scan the QR code displayed on your Windows PC.",
                        color = NexusTextSecondary,
                        fontSize = 13.sp
                    )
                    Button(
                        onClick = { permLauncher.launch(Manifest.permission.CAMERA) },
                        colors = ButtonDefaults.buttonColors(containerColor = NexusPrimary, contentColor = NexusBackground)
                    ) {
                        Text("Grant Camera Permission", fontWeight = FontWeight.Bold)
                    }
                } else if (isPairing) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(NexusBackground)
                            .border(1.dp, NexusPrimary, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = NexusPrimary, modifier = Modifier.size(36.dp))
                            Text(statusText, color = NexusTextPrimary, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                } else {
                    CameraQrPreviewBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.5.dp, if (isError) NexusError else NexusPrimary, RoundedCornerShape(12.dp)),
                        lifecycleOwner = lifecycleOwner,
                        onQrDecoded = { raw ->
                            if (scanLocked) return@CameraQrPreviewBox
                            scanLocked = true
                            val uriRes = TelemetryJsonParser.parsePairingUri(raw)
                            if (uriRes.isSuccess) {
                                val qr = uriRes.getOrThrow()
                                isPairing = true
                                isError = false
                                statusText = "Request sent to ${qr.host}:${qr.port}. Approve on your Windows PC..."
                                scope.launch {
                                    val pairRes = client.pairWithQrUri(qr)
                                    isPairing = false
                                    pairRes.onSuccess { profile ->
                                        onPaired(profile)
                                    }.onFailure { err ->
                                        isError = true
                                        val rawMsg = err.message.orEmpty()
                                        statusText = if (rawMsg.contains("EHOSTUNREACH", ignoreCase = true) ||
                                            rawMsg.contains("No route to host", ignoreCase = true)
                                        ) {
                                            "Cannot reach ${qr.host}:${qr.port} — your Wi-Fi router is blocking phone-to-PC traffic (AP/Client Isolation). Connect via Windows Mobile Hotspot or USB Tethering, then tap Retry."
                                        } else {
                                            "Pairing failed: $rawMsg"
                                        }
                                        scanLocked = false
                                    }
                                }
                            } else {
                                val legacy = TelemetryJsonParser.parsePairingPayload(raw)
                                if (legacy != null) {
                                    isPairing = true
                                    isError = false
                                    statusText = "Connecting to ${legacy.hostname}..."
                                    scope.launch {
                                        val (ok, msg) = client.testConnection(legacy)
                                        isPairing = false
                                        if (ok) {
                                            onPaired(legacy)
                                        } else {
                                            isError = true
                                            statusText = msg
                                            scanLocked = false
                                        }
                                    }
                                } else {
                                    isError = true
                                    statusText = uriRes.exceptionOrNull()?.message ?: "Invalid QR code"
                                    scanLocked = false
                                }
                            }
                        }
                    )
                }

                if (!isPairing) {
                    Text(
                        text = statusText,
                        color = if (isError) NexusError else NexusSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSwitchToManual) {
                Text("Paste JSON / Manual IP", color = NexusPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = NexusTextSecondary)
            }
        }
    )
}

@Composable
private fun CameraQrPreviewBox(
    modifier: Modifier,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    onQrDecoded: (String) -> Unit
) {
    val context = LocalContext.current
    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val reader = remember {
        MultiFormatReader().apply {
            setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)))
        }
    }

    DisposableEffect(Unit) {
        onDispose { analyzerExecutor.shutdown() }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val previewView = PreviewView(ctx).apply {
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
            cameraProviderFuture.addListener({
                val provider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { imgAnalysis ->
                        imgAnalysis.setAnalyzer(analyzerExecutor) { proxy ->
                            decodeQrFromImageProxy(proxy, reader)?.let(onQrDecoded)
                            proxy.close()
                        }
                    }
                runCatching {
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis
                    )
                }
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        }
    )
}

private fun decodeQrFromImageProxy(image: ImageProxy, reader: MultiFormatReader): String? {
    val plane = image.planes.firstOrNull() ?: return null
    val buffer = plane.buffer
    val data = ByteArray(buffer.remaining())
    buffer.get(data)
    return try {
        val source = PlanarYUVLuminanceSource(
            data,
            plane.rowStride,
            image.height,
            0,
            0,
            image.width,
            image.height,
            false
        )
        val bitmap = BinaryBitmap(HybridBinarizer(source))
        reader.decodeWithState(bitmap).text
    } catch (_: Exception) {
        null
    } finally {
        reader.reset()
    }
}
