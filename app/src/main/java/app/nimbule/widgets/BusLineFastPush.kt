package app.nimbule.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Process
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import app.nimbule.M1Trace
import app.nimbule.R
import app.nimbule.data.Bus165Schedule
import app.nimbule.data.BusPlaceStore
import app.nimbule.ui.Bus165Activity

object BusLineFastPush {
    private val publicationLock = Any()

    fun show(
        context: Context,
        targetWidgetIds: IntArray? = null,
        diagnosticOperationId: String? = null,
    ) {
        val app = context.applicationContext
        fun event(name: String, detail: String) {
            val operationId = diagnosticOperationId ?: return
            M1Trace.benchEvent(
                app,
                name,
                "op=$operationId pid=${Process.myPid()} thread=${Thread.currentThread().name} $detail",
            )
        }
        event("bus_publish_begin", "targetIds=${targetWidgetIds?.joinToString() ?: "all"}")
        try {
            M1Trace.asyncSection("BusLineFastPush.show") {
                synchronized(publicationLock) {
                    val manager = AppWidgetManager.getInstance(app)
                    val ids = (targetWidgetIds
                        ?: manager.getAppWidgetIds(ComponentName(app, BusLineReceiver::class.java)))
                        .distinct()
                        .filter { it > 0 }
                    if (ids.isEmpty()) {
                        event("bus_publish_end", "outcome=no_widget_instances")
                        return@synchronized
                    }
                    event("bus_publish_targets", "widgetCount=${ids.size} widgetIds=${ids.joinToString()}")

                    // Read the persisted choice under the publication lock so an older caller cannot
                    // publish a route captured before a newer user selection.
                    val place = BusPlaceStore.get(app)
                    val nowMinutes = Bus165Schedule.minutesNow()
                    val density = app.resources.displayMetrics.density
                    val instances = ids.map { id ->
                        val options = manager.getAppWidgetOptions(id)
                        BusWidgetInstanceSize(
                            appWidgetId = id,
                            maxWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH),
                            maxHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT),
                        )
                    }
                    val groups = BusWidgetUpdatePlan.groups(instances, density)
                    for ((size, groupIds) in groups) {
                        val renderStartNs = SystemClock.elapsedRealtimeNanos()
                        event(
                            "bus_render_begin",
                            "widgetIds=${groupIds.joinToString()} widthPx=${size.widthPx} heightPx=${size.heightPx}",
                        )
                        val bitmap = M1Trace.section("BusLineFastPush.render") {
                            BusLineCache.face(app, place, size.widthPx, size.heightPx, nowMinutes)
                        }
                        event(
                            "bus_render_end",
                            "widgetIds=${groupIds.joinToString()} elapsedNs=${SystemClock.elapsedRealtimeNanos() - renderStartNs}",
                        )
                        val control = BusWidgetUpdatePlan.cycleControlGeometry(size)
                        val views = RemoteViews(app.packageName, R.layout.bus_line_fast).apply {
                            setImageViewBitmap(R.id.bus_face, bitmap)
                            setContentDescription(
                                R.id.bus_list,
                                app.getString(R.string.widget_bus_open_timetable_at_stop, place.title),
                            )
                            setViewLayoutWidth(
                                R.id.bus_cycle,
                                control.widthPx,
                                TypedValue.COMPLEX_UNIT_PX,
                            )
                            setViewLayoutHeight(
                                R.id.bus_cycle,
                                control.heightPx,
                                TypedValue.COMPLEX_UNIT_PX,
                            )
                            setViewLayoutMargin(
                                R.id.bus_cycle,
                                RemoteViews.MARGIN_END,
                                control.endMarginPx,
                                TypedValue.COMPLEX_UNIT_PX,
                            )
                            setOnClickPendingIntent(
                                R.id.bus_list,
                                PendingIntent.getActivity(
                                    app,
                                    11,
                                    Intent(app, Bus165Activity::class.java)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                                ),
                            )
                            setOnClickPendingIntent(
                                R.id.bus_cycle,
                                PendingIntent.getBroadcast(
                                    app,
                                    12,
                                    Intent(app, BusLineCycleReceiver::class.java)
                                        .setAction(BusLineReceiver.ACTION_CYCLE),
                                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                                ),
                            )
                        }
                        val publishStartNs = SystemClock.elapsedRealtimeNanos()
                        event("bus_publish_update_start", "widgetIds=${groupIds.joinToString()}")
                        M1Trace.section("BusLineFastPush.publish") {
                            manager.updateAppWidget(groupIds.toIntArray(), views)
                        }
                        event(
                            "bus_publish_update_returned",
                            "widgetIds=${groupIds.joinToString()} elapsedNs=${SystemClock.elapsedRealtimeNanos() - publishStartNs} route=$place",
                        )
                    }
                    event(
                        "bus_publish_end",
                        "outcome=updateAppWidget_calls_returned groupCount=${groups.size} route=$place",
                    )
                }
            }
        } catch (failure: RuntimeException) {
            event("bus_publish_end", "outcome=failed error=${failure.javaClass.simpleName}")
            throw failure
        }
    }
}
