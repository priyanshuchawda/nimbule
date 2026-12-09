package app.nimbule.widgets

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import app.nimbule.data.MusicPublisher
import app.nimbule.data.MusicSessionReader
import app.nimbule.data.MusicTransport

class MusicPlayPauseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val before = MusicSessionReader.readActive(context)
        val wasPlaying = before != null && before.isPlaying
        if (before != null) {
            MusicPublisher.pushOptimistic(context, before, isPlaying = !wasPlaying)
        }
        MusicTransport.togglePlayPause(context)
        MusicTransport.awaitSession(context, expectPlaying = !wasPlaying)
        MusicPublisher.pushNow(context, force = true)
    }
}

class MusicPrevAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val before = MusicSessionReader.readActive(context)
        MusicTransport.skipPrevious(context)
        MusicTransport.awaitSkipSettled(
            context,
            previousTitle = before?.title,
            previousArtHash = before?.artHash,
        )
        MusicPublisher.pushNow(context, force = true)
        MusicPublisher.burstRefresh(context)
    }
}

class MusicNextAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val before = MusicSessionReader.readActive(context)
        MusicTransport.skipNext(context)
        MusicTransport.awaitSkipSettled(
            context,
            previousTitle = before?.title,
            previousArtHash = before?.artHash,
        )
        MusicPublisher.pushNow(context, force = true)
        MusicPublisher.burstRefresh(context)
    }
}
