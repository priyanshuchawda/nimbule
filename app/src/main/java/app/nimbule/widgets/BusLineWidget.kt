package app.nimbule.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.nimbule.M1Trace
import app.nimbule.data.BusPlaceStore

/** The single publisher for Bus widgets: AppWidgetProvider callbacks plus RemoteViews. */
class BusLineReceiver : AppWidgetProvider() {
    companion object {
        const val ACTION_CYCLE = "app.nimbule.action.BUS_CYCLE"
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        M1Trace.section("BusLineReceiver.onUpdate") {
            BusLineFastPush.show(context, BusPlaceStore.get(context), appWidgetIds)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, manager, appWidgetId, newOptions)
        BusLineFastPush.show(context, BusPlaceStore.get(context), intArrayOf(appWidgetId))
    }

    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        super.onRestored(context, oldWidgetIds, newWidgetIds)
        val restored = BusWidgetUpdatePlan.restoredPairs(oldWidgetIds, newWidgetIds)
        BusLineFastPush.show(
            context,
            BusPlaceStore.get(context),
            restored.map { (_, newId) -> newId }.toIntArray(),
        )
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (BusWidgetUpdatePlan.isSystemRefreshAction(intent.action)) {
            BusLineFastPush.show(context, BusPlaceStore.get(context))
        }
    }
}

/** Handles the explicit private RemoteViews cycle PendingIntent. */
class BusLineCycleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BusLineReceiver.ACTION_CYCLE) return
        M1Trace.section("BusLineCycleReceiver.onReceive") {
            val next = BusPlaceStore.cycle(context)
            BusLineFastPush.show(context, next)
        }
    }
}
