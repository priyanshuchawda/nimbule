package app.nimbule.data

import android.content.Context
import android.media.session.MediaController
import kotlinx.coroutines.delay

object MusicTransport {
    fun activeController(context: Context): MediaController? =
        MusicSessionReader.pickBestController(MusicSessionReader.listControllers(context))

    fun togglePlayPause(context: Context) {
        val c = activeController(context) ?: return
        if (MusicSessionReader.isActivelyPlaying(c.playbackState)) {
            c.transportControls.pause()
        } else {
            c.transportControls.play()
        }
    }

    fun skipNext(context: Context) {
        activeController(context)?.transportControls?.skipToNext()
    }

    fun skipPrevious(context: Context) {
        val controller = activeController(context) ?: return
        val queue = controller.queue.orEmpty()
        val activeId = controller.playbackState?.activeQueueItemId
            ?: android.media.session.MediaSession.QueueItem.UNKNOWN_ID
        val currentTitle = controller.metadata
            ?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE)
            ?.trim()
        val currentIndex = queue.indexOfFirst { item ->
            item.queueId == activeId || item.description.title?.toString()?.trim() == currentTitle
        }
        val previous = queue.getOrNull(currentIndex - 1)
        if (previous != null) {
            controller.transportControls.skipToQueueItem(previous.queueId)
        } else {
            controller.transportControls.skipToPrevious()
        }
    }

    suspend fun awaitSession(
        context: Context,
        expectPlaying: Boolean,
        attempts: Int = 12,
        delayMs: Long = 100L,
    ): MusicNowPlaying? {
        repeat(attempts) {
            val track = MusicSessionReader.readActive(context)
            if (track != null && track.isPlaying == expectPlaying) return track
            delay(delayMs)
        }
        return MusicSessionReader.readActive(context)
    }

    /** Wait until title or album-art hash changes (next/prev) or timeout. */
    suspend fun awaitTitleChange(
        context: Context,
        previousTitle: String?,
        previousArtHash: String? = null,
        attempts: Int = 20,
        delayMs: Long = 120L,
    ): MusicNowPlaying? {
        repeat(attempts) {
            val track = MusicSessionReader.readActive(context)
            if (track != null) {
                val titleChanged = previousTitle == null || track.title != previousTitle
                val artChanged = previousArtHash != null &&
                    track.artHash.isNotBlank() &&
                    track.artHash != previousArtHash
                if (titleChanged || artChanged) return track
            }
            delay(delayMs)
        }
        return MusicSessionReader.readActive(context)
    }

    /**
     * After next/prev the title often lands before album art.
     * Keep reading until the thumb hash changes, then give up.
     */
    suspend fun awaitSkipSettled(
        context: Context,
        previousTitle: String?,
        previousArtHash: String?,
    ): MusicNowPlaying? {
        awaitTitleChange(
            context,
            previousTitle = previousTitle,
            previousArtHash = previousArtHash,
            attempts = 12,
            delayMs = 70L,
        )
        repeat(10) {
            val track = MusicSessionReader.readActive(context)
            if (track != null) {
                val newArt = track.artHash.isNotBlank() &&
                    track.artHash != previousArtHash.orEmpty()
                if (newArt) return track
            }
            delay(80L)
        }
        return MusicSessionReader.readActive(context)
    }
}
