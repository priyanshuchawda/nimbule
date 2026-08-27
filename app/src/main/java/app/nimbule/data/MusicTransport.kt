package app.nimbule.data

import android.content.ComponentName
import android.content.Context
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import app.nimbule.notifications.WhatsAppNotificationListener

object MusicTransport {
    fun activeController(context: Context): MediaController? {
        val manager = context.getSystemService(MediaSessionManager::class.java) ?: return null
        val listener = ComponentName(context, WhatsAppNotificationListener::class.java)
        return try {
            val controllers = manager.getActiveSessions(listener)
            controllers.firstOrNull {
                val s = it.playbackState?.state
                s == PlaybackState.STATE_PLAYING || s == PlaybackState.STATE_PAUSED
            } ?: controllers.firstOrNull()
        } catch (_: SecurityException) {
            null
        }
    }

    fun togglePlayPause(context: Context) {
        val c = activeController(context) ?: return
        val playing = c.playbackState?.state == PlaybackState.STATE_PLAYING
        if (playing) c.transportControls.pause() else c.transportControls.play()
    }

    fun skipNext(context: Context) {
        activeController(context)?.transportControls?.skipToNext()
    }

    fun skipPrevious(context: Context) {
        activeController(context)?.transportControls?.skipToPrevious()
    }
}
