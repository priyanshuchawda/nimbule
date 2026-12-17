package app.nimbule.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.BroadcastReceiver
import android.content.Context
import app.nimbule.NimbuleDiagnostics
import android.content.Intent
import app.nimbule.M1Trace
import java.util.concurrent.atomic.AtomicBoolean
class PolaroidReceiver : android.appwidget.AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE ||
            intent.action == AppWidgetManager.ACTION_APPWIDGET_ENABLED
        ) {
            M1Trace.section("PolaroidReceiver.onReceive") {
                enqueueWithLifetime(context, shuffle = false)
            }
        } else {
            super.onReceive(context, intent)
        }
    }

    companion object {
        const val ACTION_SHUFFLE = "app.nimbule.action.POLAROID_SHUFFLE"
    }

}

/** Non-exported handler for the private widget shuffle PendingIntent. */
class PolaroidShuffleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        M1Trace.section("PolaroidShuffleReceiver.onReceive") {
            if (intent.action != PolaroidReceiver.ACTION_SHUFFLE) return@section
            enqueueWithLifetime(context, shuffle = true)
        }
    }
}

private fun BroadcastReceiver.enqueueWithLifetime(context: Context, shuffle: Boolean) {
    val pending = goAsync()
    val finished = AtomicBoolean(false)
    val complete = { if (finished.compareAndSet(false, true)) pending.finish() }
    try {
        PolaroidFastPush.show(context, shuffle = shuffle, onComplete = complete)
    } catch (error: Exception) {
        complete()
        NimbuleDiagnostics.logFailure("NimbulePolaroid", "receiver_work_queue_failed", error)
    }
}

fun hasPolaroidWidget(context: Context): Boolean = AppWidgetManager.getInstance(context.applicationContext)
    .getAppWidgetIds(ComponentName(context.applicationContext, PolaroidReceiver::class.java))
    .isNotEmpty()
