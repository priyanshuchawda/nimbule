package app.nimbule.data

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.StatusBarNotification
import app.nimbule.notifications.WhatsAppNotificationListener

object MediaNotificationTracker {
    @Volatile
    var ready: Boolean = false
        private set
    private val packages = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun sync(notifications: Array<StatusBarNotification>?) {
        packages.clear()
        notifications?.forEach { sbn ->
            if (isMedia(sbn)) packages.add(sbn.packageName)
        }
        ready = true
    }

    fun add(packageName: String) {
        if (packageName.isBlank()) return
        packages.add(packageName)
        ready = true
    }

    fun remove(packageName: String) {
        packages.remove(packageName)
        ready = true
    }

    /** Paused sessions only count while the player still has a media notification. */
    fun keepsPaused(packageName: String): Boolean {
        if (!ready) return true
        return packageName in packages
    }

    fun isMedia(sbn: StatusBarNotification): Boolean =
        sbn.notification.extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true
}

object MusicSessionReader {
    fun readActive(context: Context): MusicNowPlaying? =
        readActiveSnapshot(context, includeArtwork = false)?.track

    internal fun readActiveSnapshot(
        context: Context,
        includeArtwork: Boolean = true,
    ): MusicSessionSnapshot? {
        val controller = pickBestController(listControllers(context)) ?: return null
        return readControllerSnapshot(context, controller, includeArtwork)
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
        val state = ps?.state ?: PlaybackState.STATE_NONE
        val speed = ps?.playbackSpeed ?: 0f
        if (!isLiveSession(state, speed, MediaNotificationTracker.keepsPaused(controller.packageName))) {
            return 0
        }
        val playing = isActivelyPlaying(ps)
        return when {
            playing && meta -> 100
            playing -> 80
            state == PlaybackState.STATE_PAUSED && meta -> 40
            meta -> 10
            else -> 0
        }
    }

    /**
     * Playing counts. Paused only counts while the player still shows a media notification
     * (closing Auxio drops that shade row immediately).
     */
    fun isLiveSession(stateCode: Int, playbackSpeed: Float, hasMediaNotification: Boolean): Boolean {
        if (isActivelyPlaying(stateCode, playbackSpeed)) return true
        return stateCode == PlaybackState.STATE_PAUSED && hasMediaNotification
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

    fun fromController(context: Context, controller: MediaController): MusicNowPlaying? =
        readControllerSnapshot(context, controller)?.track

    private fun readControllerSnapshot(
        context: Context,
        controller: MediaController,
        includeArtwork: Boolean = true,
    ): MusicSessionSnapshot? {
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
        val mediaId = meta.getString(MediaMetadata.METADATA_KEY_MEDIA_ID).orEmpty()
        val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?.trim()
            .orEmpty()
            .ifBlank { meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)?.trim().orEmpty() }
        // Keep media metadata and transport state available without waiting on URI artwork,
        // image decoding, or local artwork-cache reads.
        val metaArt = if (includeArtwork) {
            MusicArtLoader.loadFromMetadata(context, meta, controller.packageName)
        } else {
            null
        }
        val candidate = MusicFormatter.fromMetadata(
            title = meta.getString(MediaMetadata.METADATA_KEY_TITLE),
            artist = artist,
            albumArtist = meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
            appLabel = appLabel,
            isPlaying = playing,
            updatedAtEpochMs = System.currentTimeMillis(),
            packageName = controller.packageName,
            artUri = artUri,
            mediaId = mediaId,
        ) ?: return null
        val storedArt = if (includeArtwork && metaArt == null) {
            MusicArtStore.loadForTrack(context, candidate)
        } else {
            null
        }
        val artHash = when {
            metaArt != null -> MusicArtStore.fingerprint(metaArt)
            storedArt != null -> MusicArtStore.currentHash(context)
            else -> ""
        }
        return MusicSessionSnapshot(candidate.copy(artHash = artHash), metaArt)
    }

    /** Covers immediately around the active queue item for carousel-style widgets. */
    fun neighborArtwork(context: Context, title: String, previous: Boolean): android.graphics.Bitmap? {
        val controller = pickBestController(listControllers(context)) ?: return null
        val queue = controller.queue ?: return null
        if (queue.isEmpty()) return null
        val activeId = controller.playbackState?.activeQueueItemId ?: android.media.session.MediaSession.QueueItem.UNKNOWN_ID
        val activeIndex = queue.indexOfFirst { item ->
            item.queueId == activeId || item.description.title?.toString()?.trim() == title.trim()
        }
        if (activeIndex < 0) return null
        val neighborIndex = if (previous) activeIndex - 1 else activeIndex + 1
        // Widget composition must not perform URI or network IO for secondary queue artwork.
        // A cached bitmap is an optional enhancement; the main track artwork remains available.
        return queue.getOrNull(neighborIndex)?.description?.iconBitmap?.let(MusicArtLoader::bound)
    }
}

internal data class MusicSessionSnapshot(
    val track: MusicNowPlaying,
    val artwork: android.graphics.Bitmap?,
)
