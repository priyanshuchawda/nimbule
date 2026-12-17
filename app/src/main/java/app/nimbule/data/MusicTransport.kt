package app.nimbule.data

import android.content.Context
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Bundle
import android.support.v4.media.session.MediaControllerCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat

object MusicTransport {
    fun activeController(context: Context): MediaController? =
        MusicSessionReader.pickBestController(MusicSessionReader.listControllers(context))

    fun togglePlayPause(context: Context): Boolean {
        val c = activeController(context) ?: return false
        val state = c.playbackState ?: return false
        if (MusicSessionReader.isActivelyPlaying(state)) {
            if (!state.supports(PlaybackState.ACTION_PAUSE)) return false
            c.transportControls.pause()
        } else {
            if (!state.supports(PlaybackState.ACTION_PLAY)) return false
            c.transportControls.play()
        }
        return true
    }

    fun skipNext(context: Context): Boolean {
        val controller = activeController(context) ?: return false
        val state = controller.playbackState ?: return false
        if (!state.supports(PlaybackState.ACTION_SKIP_TO_NEXT)) return false
        controller.transportControls.skipToNext()
        return true
    }

    fun skipPrevious(context: Context): Boolean {
        val controller = activeController(context) ?: return false
        val state = controller.playbackState ?: return false
        val queue = controller.queue.orEmpty()
        val activeId = state.activeQueueItemId
        val currentMediaId = controller.metadata
            ?.getString(android.media.MediaMetadata.METADATA_KEY_MEDIA_ID)
            ?.takeIf(String::isNotBlank)
        val currentTitle = controller.metadata
            ?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE)
            ?.trim()
        val currentIndex = when {
            activeId != android.media.session.MediaSession.QueueItem.UNKNOWN_ID.toLong() ->
                queue.indexOfFirst { it.queueId == activeId }
            currentMediaId != null ->
                queue.indexOfFirst { it.description.mediaId == currentMediaId }
            else -> {
                val matchingTitles = queue.indices.filter { index ->
                    queue[index].description.title?.toString()?.trim() == currentTitle
                }
                matchingTitles.singleOrNull() ?: -1
            }
        }
        val previous = queue.getOrNull(currentIndex - 1)
        if (previous != null && state.supports(PlaybackState.ACTION_SKIP_TO_QUEUE_ITEM)) {
            controller.transportControls.skipToQueueItem(previous.queueId)
        } else if (state.supports(PlaybackState.ACTION_SKIP_TO_PREVIOUS)) {
            controller.transportControls.skipToPrevious()
        } else {
            return false
        }
        return true
    }

    /** Expose shuffle only when the selected session advertises a usable shuffle operation. */
    @Suppress("DEPRECATION")
    fun supportsShuffle(context: Context): Boolean {
        val controller = activeController(context) ?: return false
        return compatibleShuffleCommand(context, controller) != null || shuffleActionFor(controller) != null
    }

    @Suppress("DEPRECATION")
    fun toggleShuffle(context: Context): Boolean {
        val controller = activeController(context) ?: return false
        compatibleShuffleCommand(context, controller)?.let { command ->
            command.controller.transportControls.setShuffleMode(command.targetMode)
            return true
        }
        val action = shuffleActionFor(controller) ?: return false
        controller.transportControls.sendCustomAction(action, Bundle())
        return true
    }

    @Suppress("DEPRECATION")
    private fun compatibleShuffleCommand(
        context: Context,
        controller: MediaController,
    ): CompatibleShuffleCommand? {
        val token = MediaSessionCompat.Token.fromToken(controller.sessionToken) ?: return null
        val compat = runCatching { MediaControllerCompat(context, token) }.getOrNull() ?: return null
        val state = compat.playbackState ?: return null
        val targetMode = MusicActionPolicy.compatibleShuffleTargetMode(
            advertisedActions = state.actions,
            shuffleActionFlag = PlaybackStateCompat.ACTION_SET_SHUFFLE_MODE,
            currentMode = compat.shuffleMode,
            invalidMode = PlaybackStateCompat.SHUFFLE_MODE_INVALID,
            noneMode = PlaybackStateCompat.SHUFFLE_MODE_NONE,
            allMode = PlaybackStateCompat.SHUFFLE_MODE_ALL,
        ) ?: return null
        return CompatibleShuffleCommand(compat, targetMode)
    }

    private data class CompatibleShuffleCommand(
        val controller: MediaControllerCompat,
        val targetMode: Int,
    )

    private fun shuffleActionFor(controller: MediaController): PlaybackState.CustomAction? {
        val customActions = controller.playbackState?.customActions.orEmpty()
        val descriptor = MusicActionPolicy.shuffleAction(
            customActions.map { MusicCustomActionDescriptor(it.action, it.name?.toString().orEmpty()) },
        ) ?: return null
        return customActions.firstOrNull { it.action == descriptor.action }
    }

    private fun PlaybackState.supports(action: Long): Boolean = actions and action != 0L

}
