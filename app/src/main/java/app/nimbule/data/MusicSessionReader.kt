package app.nimbule.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import app.nimbule.notifications.WhatsAppNotificationListener

object MusicSessionReader {
    fun readActive(context: Context): MusicNowPlaying? {
        val manager = context.getSystemService(MediaSessionManager::class.java) ?: return null
        val listener = ComponentName(context, WhatsAppNotificationListener::class.java)
        val controllers = try {
            manager.getActiveSessions(listener)
        } catch (_: SecurityException) {
            return null
        }
        val controller = controllers
            .firstOrNull { ctrl ->
                val state = ctrl.playbackState?.state
                state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_PAUSED
            }
            ?: controllers.firstOrNull()
            ?: return null
        return fromController(context, controller)
    }

    fun fromController(context: Context, controller: MediaController): MusicNowPlaying? {
        val meta = controller.metadata ?: return null
        val state = controller.playbackState?.state
        val playing = state == PlaybackState.STATE_PLAYING
        val appLabel = try {
            val ai = context.packageManager.getApplicationInfo(controller.packageName, 0)
            context.packageManager.getApplicationLabel(ai).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            controller.packageName
        }
        val art: Bitmap? = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
        MusicArtStore.save(context, art)

        return MusicFormatter.fromMetadata(
            title = meta.getString(MediaMetadata.METADATA_KEY_TITLE),
            artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST),
            albumArtist = meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
            appLabel = appLabel,
            isPlaying = playing,
            updatedAtEpochMs = System.currentTimeMillis(),
            packageName = controller.packageName,
        )
    }
}
