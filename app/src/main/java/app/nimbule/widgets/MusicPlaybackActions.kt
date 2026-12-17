package app.nimbule.widgets

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import app.nimbule.M1Trace
import app.nimbule.data.MusicActionPolicy
import app.nimbule.data.MusicPublisher
import app.nimbule.data.MusicTransport

class MusicPlayPauseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        M1Trace.section("MusicAction.playPause.dispatch") {
            MusicActionPolicy.dispatchThenRefresh(
                dispatch = { MusicTransport.togglePlayPause(context) },
                refresh = { MusicPublisher.request(context, force = true, immediate = true) },
            )
        }
    }
}

class MusicPrevAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        M1Trace.section("MusicAction.previous.dispatch") {
            MusicActionPolicy.dispatchThenRefresh(
                dispatch = { MusicTransport.skipPrevious(context) },
                refresh = { MusicPublisher.request(context, force = true, immediate = true) },
            )
        }
    }
}

class MusicNextAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        M1Trace.section("MusicAction.next.dispatch") {
            MusicActionPolicy.dispatchThenRefresh(
                dispatch = { MusicTransport.skipNext(context) },
                refresh = { MusicPublisher.request(context, force = true, immediate = true) },
            )
        }
    }
}
