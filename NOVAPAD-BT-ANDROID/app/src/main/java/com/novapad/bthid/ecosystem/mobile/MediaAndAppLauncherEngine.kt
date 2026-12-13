package com.novapad.bthid.ecosystem.mobile

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.view.KeyEvent
import com.novapad.bthid.ecosystem.NexusNotificationListenerService
import com.novapad.bthid.ecosystem.NotificationSyncRepository
import org.json.JSONArray
import org.json.JSONObject

data class LaunchableAppInfo(
    val packageName: String,
    val label: String
)

data class MediaPlaybackSnapshot(
    val available: Boolean,
    val title: String = "No active media session",
    val artist: String = "",
    val stateLabel: String = "Idle",
    val packageName: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("available", available)
        put("title", title)
        put("artist", artist)
        put("stateLabel", stateLabel)
        put("packageName", packageName)
    }

    companion object {
        fun fromJson(obj: JSONObject): MediaPlaybackSnapshot = MediaPlaybackSnapshot(
            available = obj.optBoolean("available", false),
            title = obj.optString("title", "No active media session"),
            artist = obj.optString("artist", ""),
            stateLabel = obj.optString("stateLabel", "Idle"),
            packageName = obj.optString("packageName", "")
        )
    }
}

/**
 * Target-side MediaSession/AudioManager controller & PackageManager Remote App Launcher.
 * Respects Android package visibility, notification listener permission, and background launch rules.
 */
object MediaAndAppLauncherEngine {

    fun captureMediaSnapshot(context: Context): MediaPlaybackSnapshot {
        if (!NotificationSyncRepository.hasListenerPermission(context)) {
            return MediaPlaybackSnapshot(
                available = false,
                title = "Grant Notification Access for track info",
                stateLabel = "AudioManager keys available"
            )
        }
        return runCatching {
            val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
                ?: return MediaPlaybackSnapshot(false)
            val cn = ComponentName(context, NexusNotificationListenerService::class.java)
            val controllers = msm.getActiveSessions(cn)
            val active = controllers.firstOrNull() ?: return MediaPlaybackSnapshot(false)
            val meta = active.metadata
            val pb = active.playbackState
            val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                ?: "Playing Media"
            val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
            val stateLbl = when (pb?.state) {
                PlaybackState.STATE_PLAYING -> "Playing"
                PlaybackState.STATE_PAUSED -> "Paused"
                PlaybackState.STATE_STOPPED -> "Stopped"
                else -> "Active"
            }
            MediaPlaybackSnapshot(
                available = true,
                title = title,
                artist = artist,
                stateLabel = stateLbl,
                packageName = active.packageName
            )
        }.getOrDefault(MediaPlaybackSnapshot(false))
    }

    fun executeMediaCommand(context: Context, command: String): Boolean {
        if (NotificationSyncRepository.hasListenerPermission(context)) {
            val handled = runCatching {
                val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
                val cn = ComponentName(context, NexusNotificationListenerService::class.java)
                val ctrl = msm?.getActiveSessions(cn)?.firstOrNull()
                val tc = ctrl?.transportControls
                if (tc != null) {
                    when (command.uppercase()) {
                        "PLAY" -> { tc.play(); true }
                        "PAUSE" -> { tc.pause(); true }
                        "PLAY_PAUSE" -> {
                            if (ctrl.playbackState?.state == PlaybackState.STATE_PLAYING) tc.pause() else tc.play()
                            true
                        }
                        "NEXT" -> { tc.skipToNext(); true }
                        "PREVIOUS" -> { tc.skipToPrevious(); true }
                        "STOP" -> { tc.stop(); true }
                        else -> false
                    }
                } else false
            }.getOrDefault(false)
            if (handled) return true
        }

        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        val keyCode = when (command.uppercase()) {
            "PLAY" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "PAUSE" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "PLAY_PAUSE" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            "NEXT" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "PREVIOUS" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "STOP" -> KeyEvent.KEYCODE_MEDIA_STOP
            "VOLUME_UP" -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                return true
            }
            "VOLUME_DOWN" -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                return true
            }
            else -> return false
        }
        val now = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
        return true
    }

    fun listLaunchableApps(context: Context): List<LaunchableAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        return resolved.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            if (pkg == context.packageName) return@mapNotNull null
            val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
            LaunchableAppInfo(packageName = pkg, label = label)
        }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
    }

    fun launchApp(context: Context, packageName: String): Pair<Boolean, String> {
        val pm = context.packageManager
        val launchIntent = pm.getLaunchIntentForPackage(packageName)
            ?: return false to "App not launchable or restricted by package visibility"
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(launchIntent)
            true to "Launched $packageName"
        }.getOrElse { e ->
            false to "Launch blocked: ${e.message ?: "Background activity restriction"}"
        }
    }

    fun appsToJson(apps: List<LaunchableAppInfo>): JSONArray = JSONArray().apply {
        apps.forEach { app ->
            put(JSONObject().put("packageName", app.packageName).put("label", app.label))
        }
    }

    fun appsFromJson(arr: JSONArray): List<LaunchableAppInfo> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val pkg = o.optString("packageName")
            if (pkg.isNotBlank()) add(LaunchableAppInfo(pkg, o.optString("label", pkg)))
        }
    }
}
