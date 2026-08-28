package app.nimbule.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.nimbule.data.MusicPublisher
import app.nimbule.widgets.MusicTicker
import kotlinx.coroutines.launch

/** Single tick target — Capsule, Vinyl, and Poster all refresh through MusicPublisher. */
class MusicTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != MusicTicker.ACTION_TICK) return
        MusicTicker.scope.launch {
            MusicPublisher.pushNow(context.applicationContext, force = true)
        }
    }
}
