package app.nimbule.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

class PolaroidWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Keep the provider inert; the RemoteViews receiver owns all rendering.
    }
}

class PolaroidReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PolaroidWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        PolaroidFastPush.show(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE) {
            setResultCode(android.app.Activity.RESULT_OK)
            val pending = goAsync()
            PolaroidFastPush.show(context) { pending.finish() }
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
        if (intent.action != PolaroidReceiver.ACTION_SHUFFLE) return
        val pending = goAsync()
        PolaroidFastPush.show(context, shuffle = true) { pending.finish() }
    }
}

fun hasPolaroidWidget(context: Context): Boolean = AppWidgetManager.getInstance(context.applicationContext)
    .getAppWidgetIds(ComponentName(context.applicationContext, PolaroidReceiver::class.java))
    .isNotEmpty()
