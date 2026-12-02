package app.nimbule.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Process
import android.os.SystemClock
import app.nimbule.M1Trace
import app.nimbule.data.BusPlaceStore

/** The single publisher for Bus widgets: AppWidgetProvider callbacks plus RemoteViews. */
class BusLineReceiver : AppWidgetProvider() {
    companion object {
        const val ACTION_CYCLE = "app.nimbule.action.BUS_CYCLE"
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        M1Trace.section("BusLineReceiver.onUpdate") {
            BusLineFastPush.show(context, appWidgetIds)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, manager, appWidgetId, newOptions)
        BusLineFastPush.show(context, intArrayOf(appWidgetId))
    }

    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        super.onRestored(context, oldWidgetIds, newWidgetIds)
        val restored = BusWidgetUpdatePlan.restoredPairs(oldWidgetIds, newWidgetIds)
        val manager = AppWidgetManager.getInstance(context)
        for ((_, newId) in restored) {
            val options = manager.getAppWidgetOptions(newId)
            options.putBoolean(AppWidgetManager.OPTION_APPWIDGET_RESTORE_COMPLETED, true)
            manager.updateAppWidgetOptions(newId, options)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (BusWidgetUpdatePlan.isSystemRefreshAction(intent.action)) {
            BusLineFastPush.show(context)
        }
    }
}

/** Handles the explicit private RemoteViews cycle PendingIntent. */
class BusLineCycleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BusLineReceiver.ACTION_CYCLE) return
        val app = context.applicationContext
        val diagnosticsEnabled = M1Trace.isBenchmarkPackage(app)
        val operationId = if (diagnosticsEnabled) "${Process.myPid()}-${SystemClock.elapsedRealtimeNanos()}" else null
        val previous = if (diagnosticsEnabled) BusPlaceStore.get(app) else null
        if (operationId != null) {
            M1Trace.benchEvent(
                app,
                "bus_cycle_receiver_enter",
                "op=$operationId pid=${Process.myPid()} previous=$previous action=${intent.action}",
            )
        }
        M1Trace.section("BusLineCycleReceiver.onReceive") {
            try {
                val next = BusPlaceStore.cycle(app)
                if (operationId != null) {
                    M1Trace.benchEvent(
                        app,
                        "bus_cycle_route_changed",
                        "op=$operationId pid=${Process.myPid()} previous=$previous next=$next",
                    )
                }
                BusLineFastPush.show(app, diagnosticOperationId = operationId)
                if (operationId != null) {
                    M1Trace.benchEvent(
                        app,
                        "bus_cycle_terminal",
                        "op=$operationId pid=${Process.myPid()} outcome=show_call_returned route=$next",
                    )
                }
            } catch (failure: RuntimeException) {
                if (operationId != null) {
                    M1Trace.benchEvent(
                        app,
                        "bus_cycle_terminal",
                        "op=$operationId pid=${Process.myPid()} outcome=failed error=${failure.javaClass.simpleName}",
                    )
                }
                throw failure
            }
        }
    }
}
