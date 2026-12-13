package com.novapad.bthid.ecosystem.mobile

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.google.zxing.MultiFormatWriter
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.novapad.bthid.ecosystem.NexusPeerServer
import org.json.JSONObject
import java.util.concurrent.Executors

object MobileQrCodec {

    fun buildPeerQrPayload(
        deviceId: String,
        host: String,
        port: Int,
        code: String
    ): String = JSONObject().apply {
        put("service", "NEXUS_ANDROID_PEER")
        put("deviceId", deviceId)
        put("hostname", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
        put("model", Build.MODEL)
        put("androidVersion", "Android ${Build.VERSION.RELEASE}")
        put("host", host)
        put("port", port)
        put("code", code)
    }.toString()

    fun parsePeerQrPayload(raw: String): Pair<MobileCandidateTarget, String>? {
        return runCatching {
            val obj = JSONObject(raw.trim())
            if (obj.optString("service") != "NEXUS_ANDROID_PEER") return null
            val host = obj.optString("host")
            val code = obj.optString("code")
            if (host.isBlank() || code.isBlank()) return null
            val cand = MobileCandidateTarget(
                deviceId = obj.optString("deviceId").ifBlank { "qr-$host" },
                displayName = obj.optString("hostname", host),
                model = obj.optString("model", "Android Phone"),
                androidVersion = obj.optString("androidVersion", "Android"),
                host = host,
                port = obj.optInt("port", NexusPeerServer.DEFAULT_PEER_PORT),
                prefilledCode = code
            )
            cand to code
        }.getOrNull()
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        return runCatching {
            val matrix = MultiFormatWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565)
            for (x in 0 until sizePx) {
                for (y in 0 until sizePx) {
                    bmp.setPixel(x, y, if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                }
            }
            bmp
        }.getOrNull()
    }
}

@Composable
fun MobileQrScannerDialog(
    onDismiss: () -> Unit,
    onScanned: (MobileCandidateTarget, String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var scanError by remember { mutableStateOf<String?>(null) }
    var alreadyHandled by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) launcher.launch(Manifest.permission.CAMERA)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MobileColors.Card,
        title = { Text("Scan Mobile Phone QR", color = MobileColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (!hasCameraPermission) {
                    Text("Camera permission is required to scan the peer QR code.", color = MobileColors.TextSecondary, fontSize = 13.sp)
                    NexusPrimaryButton(
                        text = "Grant Camera",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { launcher.launch(Manifest.permission.CAMERA) }
                    )
                } else {
                    val executor = remember { Executors.newSingleThreadExecutor() }
                    DisposableEffect(Unit) {
                        onDispose { executor.shutdown() }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.5.dp, MobileColors.Cyan, RoundedCornerShape(14.dp))
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                val previewView = PreviewView(ctx)
                                val cameraFuture = ProcessCameraProvider.getInstance(ctx)
                                cameraFuture.addListener({
                                    val provider = cameraFuture.get()
                                    val preview = Preview.Builder().build().also {
                                        it.setSurfaceProvider(previewView.surfaceProvider)
                                    }
                                    val reader = MultiFormatReader().apply {
                                        setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)))
                                    }
                                    val analysis = ImageAnalysis.Builder()
                                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                        .build()
                                    analysis.setAnalyzer(executor) { proxy ->
                                        if (alreadyHandled) {
                                            proxy.close()
                                            return@setAnalyzer
                                        }
                                        val text = decodeQrFromProxy(proxy, reader)
                                        proxy.close()
                                        if (text != null) {
                                            val parsed = MobileQrCodec.parsePeerQrPayload(text)
                                            if (parsed != null) {
                                                alreadyHandled = true
                                                ContextCompat.getMainExecutor(ctx).execute {
                                                    onScanned(parsed.first, parsed.second)
                                                }
                                            } else {
                                                scanError = "Scanned QR is not a NEXUS Mobile Peer code"
                                            }
                                        }
                                    }
                                    runCatching {
                                        provider.unbindAll()
                                        provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                                    }
                                }, ContextCompat.getMainExecutor(ctx))
                                previewView
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Text(
                        text = scanError ?: "Point camera at the QR code on the target phone",
                        color = if (scanError != null) MobileColors.Warning else MobileColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MobileColors.TextSecondary)
            }
        }
    )
}

private fun decodeQrFromProxy(image: ImageProxy, reader: MultiFormatReader): String? {
    return runCatching {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val data = ByteArray(buffer.remaining())
        buffer.get(data)
        val source = PlanarYUVLuminanceSource(
            data, image.width, image.height, 0, 0, image.width, image.height, false
        )
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
    }.getOrNull().also {
        reader.reset()
    }
}
