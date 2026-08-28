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
        val controller = pickBestController(listControllers(context)) ?: return null
        return fromController(context, controller)
    }

    fun listControllers(context: Context): List<MediaController> {
        val manager = context.getSystemService(MediaSessionManager::class.java) ?: return emptyList()
        val listener = ComponentName(context, WhatsAppNotificationListener::class.java)
        return try {
            manager.getActiveSessions(listener)
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    /** Prefer a session that is actually playing over a stale paused one (OEM + multi-player). */
    fun pickBestController(controllers: List<MediaController>): MediaController? =
        controllers.maxByOrNull { controllerScore(it) }?.takeIf { controllerScore(it) > 0 }

    fun controllerScore(controller: MediaController): Int {
        val meta = controller.metadata != null
        val ps = controller.playbackState
        val playing = isActivelyPlaying(ps)
        return when {
            playing && meta -> 100
            playing -> 80
            ps?.state == PlaybackState.STATE_PAUSED && meta -> 40
            meta -> 10
            else -> 0
        }
    }

    /**
     * True when media is audibly/actively progressing — not only STATE_PLAYING.
     * playbackSpeed > 0 catches players that mis-report state (seen with some OEMs).
     */
    fun isActivelyPlaying(state: PlaybackState?): Boolean {
        if (state == null) return false
        return isActivelyPlaying(state.state, state.playbackSpeed)
    }

    fun isActivelyPlaying(stateCode: Int, playbackSpeed: Float): Boolean {
        if (playbackSpeed > 0f) return true
        return when (stateCode) {
            PlaybackState.STATE_PLAYING,
            PlaybackState.STATE_BUFFERING,
            PlaybackState.STATE_CONNECTING,
            PlaybackState.STATE_FAST_FORWARDING,
            PlaybackState.STATE_REWINDING,
            PlaybackState.STATE_SKIPPING_TO_NEXT,
            PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
            PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM,
            -> true
            else -> false
        }
    }

    fun fromController(context: Context, controller: MediaController): MusicNowPlaying? {
        val meta = controller.metadata ?: return null
        val playing = isActivelyPlaying(controller.playbackState)
        val appLabel = try {
            val ai = context.packageManager.getApplicationInfo(controller.packageName, 0)
            context.packageManager.getApplicationLabel(ai).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            controller.packageName
        }
        val artUri = meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
            ?: ""
        val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim().orEmpty()
        val metaArt = MusicArtLoader.loadFromMetadata(context, meta)
        val art = metaArt ?: run {
            val bound = MusicArtStore.boundTitle(context)
            if (bound.isNotBlank() && bound == title) MusicArtStore.load(context) else null
        }
        val artHash = if (metaArt != null) {
            MusicArtStore.save(context, metaArt, title = title)
        } else {
            art?.let { MusicArtStore.currentHash(context) }.orEmpty()
        }

        return MusicFormatter.fromMetadata(
            title = meta.getString(MediaMetadata.METADATA_KEY_TITLE),
            artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST),
            albumArtist = meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
            appLabel = appLabel,
            isPlaying = playing,
            updatedAtEpochMs = System.currentTimeMillis(),
            packageName = controller.packageName,
            artUri = artUri,
            artHash = artHash,
        )
    }
}
