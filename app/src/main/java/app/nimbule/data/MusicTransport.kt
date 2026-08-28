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
        activeController(context)?.transportControls?.skipToPrevious()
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
}
