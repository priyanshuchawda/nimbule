package app.nimbule.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.nimbule.M1Trace
import app.nimbule.data.MusicPublisher
import app.nimbule.widgets.MusicTicker
import kotlinx.coroutines.launch

/** Single tick target — Capsule, Vinyl, and Poster all refresh through MusicPublisher. */
class MusicTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        M1Trace.section("MusicTickReceiver.onReceive") {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> MusicTicker.cancel(context)
                Intent.ACTION_SCREEN_ON -> MusicTicker.scope.launch {
                    MusicPublisher.pushNow(context.applicationContext, force = true)
                }
                MusicTicker.ACTION_TICK -> MusicTicker.scope.launch {
                    MusicPublisher.pushNow(context.applicationContext)
                }
            }
        }
    }
}
