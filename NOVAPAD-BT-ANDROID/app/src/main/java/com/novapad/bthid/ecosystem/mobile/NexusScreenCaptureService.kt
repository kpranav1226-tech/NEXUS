package com.novapad.bthid.ecosystem.mobile

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream

/**
 * Foreground service required on modern Android for explicit-consent MediaProjection screen sharing.
 * Captures frames into a bounded latest-frame buffer (no unbounded memory retention) and stops cleanly.
 */
class NexusScreenCaptureService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var handlerThread: HandlerThread? = null
    private var handler: Handler? = null
    private var lastFrameMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopCapture()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                _isPaused.value = true
                return START_STICKY
            }
            ACTION_RESUME -> {
                _isPaused.value = false
                return START_STICKY
            }
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                @Suppress("DEPRECATION")
                val data = intent.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
                if (resultCode != Activity.RESULT_OK || data == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                val width = intent.getIntExtra(EXTRA_WIDTH, 540).coerceIn(360, 1080)
                val height = intent.getIntExtra(EXTRA_HEIGHT, 960).coerceIn(640, 1920)
                val fps = intent.getIntExtra(EXTRA_FPS, 6).coerceIn(1, 15)
                startForegroundCompat()
                startProjection(resultCode, data, width, height, fps)
            }
        }
        return START_STICKY
    }

    private fun startForegroundCompat() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(CHANNEL_ID, "NEXUS Screen Share", NotificationManager.IMPORTANCE_LOW)
        nm.createNotificationChannel(ch)
        val notif = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("NEXUS Screen Sharing Active")
            .setContentText("Your screen is being shared with an approved NEXUS device.")
            .setSmallIcon(android.R.drawable.ic_menu_share)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun startProjection(resultCode: Int, data: Intent, width: Int, height: Int, fps: Int) {
        stopCapture()
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val proj = mpm.getMediaProjection(resultCode, data) ?: return
        mediaProjection = proj
        proj.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stopCapture()
                stopSelf()
            }
        }, null)

        val ht = HandlerThread("NexusScreenCapture").apply { start() }
        handlerThread = ht
        val h = Handler(ht.looper)
        handler = h

        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        imageReader = reader
        val minIntervalMs = 1000L / fps

        reader.setOnImageAvailableListener({ r ->
            val img = r.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                if (_isPaused.value) return@setOnImageAvailableListener
                val now = System.currentTimeMillis()
                if (now - lastFrameMs < minIntervalMs) return@setOnImageAvailableListener
                lastFrameMs = now

                val plane = img.planes[0]
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * width
                val bmp = Bitmap.createBitmap(width + rowPadding / pixelStride, height, Bitmap.Config.ARGB_8888)
                bmp.copyPixelsFromBuffer(buffer)
                val cropped = Bitmap.createBitmap(bmp, 0, 0, width, height)
                if (cropped !== bmp) bmp.recycle()

                val baos = ByteArrayOutputStream()
                cropped.compress(Bitmap.CompressFormat.JPEG, 55, baos)
                cropped.recycle()
                _latestFrameBase64.value = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            } catch (_: Exception) {
                // Ignore transient frame conversion issues
            } finally {
                img.close()
            }
        }, h)

        val density = resources.displayMetrics.densityDpi
        virtualDisplay = proj.createVirtualDisplay(
            "NexusScreenShare",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            h
        )
        _isSharing.value = true
        _isPaused.value = false
    }

    private fun stopCapture() {
        _isSharing.value = false
        _isPaused.value = false
        runCatching { virtualDisplay?.release() }
        runCatching { imageReader?.close() }
        runCatching { mediaProjection?.stop() }
        runCatching { handlerThread?.quitSafely() }
        virtualDisplay = null
        imageReader = null
        mediaProjection = null
        handlerThread = null
        handler = null
    }

    override fun onDestroy() {
        stopCapture()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.novapad.bthid.SCREEN_SHARE_START"
        const val ACTION_STOP = "com.novapad.bthid.SCREEN_SHARE_STOP"
        const val ACTION_PAUSE = "com.novapad.bthid.SCREEN_SHARE_PAUSE"
        const val ACTION_RESUME = "com.novapad.bthid.SCREEN_SHARE_RESUME"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val EXTRA_WIDTH = "width"
        const val EXTRA_HEIGHT = "height"
        const val EXTRA_FPS = "fps"
        private const val CHANNEL_ID = "nexus_screen_share"
        private const val NOTIF_ID = 47727

        private val _isSharing = MutableStateFlow(false)
        val isSharing: StateFlow<Boolean> = _isSharing.asStateFlow()

        private val _isPaused = MutableStateFlow(false)
        val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

        private val _latestFrameBase64 = MutableStateFlow<String?>(null)
        val latestFrameBase64: StateFlow<String?> = _latestFrameBase64.asStateFlow()

        fun start(context: Context, resultCode: Int, data: Intent, width: Int = 540, height: Int = 960, fps: Int = 6) {
            val intent = Intent(context, NexusScreenCaptureService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
                putExtra(EXTRA_WIDTH, width)
                putExtra(EXTRA_HEIGHT, height)
                putExtra(EXTRA_FPS, fps)
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, NexusScreenCaptureService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }
    }
}
