package app.nimbule.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
class PolaroidReceiver : android.appwidget.AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        PolaroidFastPush.show(context)
    }

    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        PolaroidFastPush.show(context)
    }

    companion object {
        const val ACTION_SHUFFLE = "app.nimbule.action.POLAROID_SHUFFLE"
    }

}

/** Non-exported handler for the private widget shuffle PendingIntent. */
class PolaroidShuffleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != PolaroidReceiver.ACTION_SHUFFLE) return
        PolaroidFastPush.show(context, shuffle = true)
    }
}

fun hasPolaroidWidget(context: Context): Boolean = AppWidgetManager.getInstance(context.applicationContext)
    .getAppWidgetIds(ComponentName(context.applicationContext, PolaroidReceiver::class.java))
    .isNotEmpty()
