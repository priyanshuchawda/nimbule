package app.nimbule.transit

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Stops the user-started tracker from the persistent notification action. */
class TransitIslandStopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == TransitIslandTrackingService.ACTION_STOP) {
            context.stopService(Intent(context, TransitIslandTrackingService::class.java))
        }
    }
}
