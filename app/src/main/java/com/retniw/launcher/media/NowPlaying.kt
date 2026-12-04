package com.retniw.launcher.media

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleStartEffect

/**
 * Exists only so Android lets us read active media sessions (song title + controls).
 * It never reads, stores or sends notifications.
 */
class MediaListener : NotificationListenerService()

@Immutable
class NowPlaying(
    val title: String,
    val artist: String,
    val art: ImageBitmap?,
    val playing: Boolean,
    private val controller: MediaController,
) {
    fun playPause() {
        val controls = controller.transportControls
        if (playing) controls.pause() else controls.play()
    }

    fun next() = controller.transportControls.skipToNext()
    fun previous() = controller.transportControls.skipToPrevious()

    fun openPlayer() {
        try {
            controller.sessionActivity?.send()
        } catch (e: PendingIntent.CanceledException) {
            // Player went away; nothing to open.
        }
    }
}

fun hasNotificationAccess(context: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

/** Follows the active media session while the home screen is visible. Event-driven, no polling. */
private class NowPlayingTracker(private val context: Context, private val onChange: (NowPlaying?) -> Unit) {
    private val sessions = context.getSystemService(MediaSessionManager::class.java)
    private val component = ComponentName(context, MediaListener::class.java)
    private var controller: MediaController? = null
    private var lastArtSource: Bitmap? = null
    private var lastArt: ImageBitmap? = null

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onSessionDestroyed() = pick(currentSessions())
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { pick(it) }

    fun start() {
        try {
            sessions.addOnActiveSessionsChangedListener(sessionsListener, component)
            pick(currentSessions())
        } catch (e: SecurityException) {
            onChange(null)
        }
    }

    fun stop() {
        runCatching { sessions.removeOnActiveSessionsChangedListener(sessionsListener) }
        controller?.unregisterCallback(callback)
        controller = null
    }

    private fun currentSessions(): List<MediaController>? =
        runCatching { sessions.getActiveSessions(component) }.getOrNull()

    private fun pick(list: List<MediaController>?) {
        controller?.unregisterCallback(callback)
        controller = list?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: list?.firstOrNull()
        controller?.registerCallback(callback)
        publish()
    }

    private fun publish() {
        val c = controller
        val meta = c?.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
        if (c == null || title.isNullOrBlank()) {
            onChange(null)
            return
        }
        val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty()
        val source = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
        // Downscale album art once per track; it's drawn at 44dp.
        if (source !== lastArtSource) {
            lastArtSource = source
            lastArt = source?.let { Bitmap.createScaledBitmap(it, 144, 144, true).asImageBitmap() }
        }
        val playing = c.playbackState?.state == PlaybackState.STATE_PLAYING
        onChange(NowPlaying(title, artist, lastArt, playing, c))
    }
}

@Composable
fun rememberNowPlaying(enabled: Boolean): State<NowPlaying?> {
    val context = LocalContext.current
    val state = remember { mutableStateOf<NowPlaying?>(null) }
    LifecycleStartEffect(enabled) {
        val tracker = if (enabled && hasNotificationAccess(context)) {
            NowPlayingTracker(context) { state.value = it }.also { it.start() }
        } else {
            state.value = null
            null
        }
        onStopOrDispose { tracker?.stop() }
    }
    return state
}
