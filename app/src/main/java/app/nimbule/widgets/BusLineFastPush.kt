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
import app.nimbule.data.BusPlaces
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
                        val model = M1Trace.section("BusLineFastPush.prepareNativeContent") {
                            BusPlaces.glance(place, nowMinutes)
                        }
                        val nextLine = model.lines
                            .filterNot { it.doneToday }
                            .minByOrNull { it.nextMinutes }
                        val primary = nextLine ?: model.lines.firstOrNull()
                        val secondary = model.lines
                            .filter { it != primary && !it.doneToday }
                            .minByOrNull { it.nextMinutes }
                        val compact = BusWidgetUpdatePlan.isCompact(
                            widthDp = size.widthPx / density,
                            heightDp = size.heightPx / density,
                        )
                        event(
                            "bus_remoteviews_build",
                            "widgetIds=${groupIds.joinToString()} widthDp=${size.widthPx / density} heightDp=${size.heightPx / density} compact=$compact",
                        )
                        val views = RemoteViews(app.packageName, R.layout.bus_line_fast).apply {
                            setTextViewText(
                                R.id.bus_stop,
                                if (compact) place.title else "${place.title.uppercase()} · TRANSIT",
                            )
                            setTextViewText(
                                R.id.bus_countdown,
                                if (compact) compactCountdownLabel(app, model.nextInMinutes)
                                else model.nextCountdownLabel,
                            )
                            setTextViewText(R.id.bus_primary_line, primary?.let { BusPlaces.displayLine(it.line) } ?: "—")
                            setTextViewText(R.id.bus_primary_destination, primary?.shortTo ?: "No departures")
                            setTextViewText(
                                R.id.bus_primary_time,
                                primary?.takeUnless { it.doneToday }?.let { Bus165Schedule.formatHm(it.nextMinutes) }.orEmpty(),
                            )
                            setTextViewText(R.id.bus_secondary_line, secondary?.let { BusPlaces.displayLine(it.line) }.orEmpty())
                            setTextViewText(R.id.bus_secondary_destination, secondary?.shortTo.orEmpty())
                            setTextViewText(
                                R.id.bus_secondary_time,
                                secondary?.let { Bus165Schedule.formatHm(it.nextMinutes) }.orEmpty(),
                            )
                            setViewVisibility(
                                R.id.bus_secondary,
                                if (!compact && secondary != null) android.view.View.VISIBLE else android.view.View.GONE,
                            )
                            setViewVisibility(
                                R.id.bus_primary_destination,
                                if (compact) android.view.View.INVISIBLE else android.view.View.VISIBLE,
                            )
                            setViewVisibility(
                                R.id.bus_divider,
                                if (!compact && secondary != null) android.view.View.VISIBLE else android.view.View.GONE,
                            )
                            setViewPadding(
                                R.id.bus_list,
                                (if (compact) 10 else 12).let { (it * density).toInt() },
                                (if (compact) 6 else 10).let { (it * density).toInt() },
                                ((if (compact) 52 else 58) * density).toInt(),
                                (if (compact) 6 else 10).let { (it * density).toInt() },
                            )
                            if (compact) {
                                setTextViewTextSize(R.id.bus_stop, TypedValue.COMPLEX_UNIT_SP, 10f)
                                setTextViewTextSize(R.id.bus_countdown, TypedValue.COMPLEX_UNIT_SP, 10f)
                                setTextViewTextSize(R.id.bus_primary_line, TypedValue.COMPLEX_UNIT_SP, 11f)
                                setTextViewTextSize(R.id.bus_primary_time, TypedValue.COMPLEX_UNIT_SP, 14f)
                            }
                            setContentDescription(
                                R.id.bus_list,
                                buildString {
                                    append(app.getString(R.string.widget_bus_open_timetable_at_stop, place.title))
                                    primary?.takeUnless { it.doneToday }?.let {
                                        append(". Next ")
                                        append(BusPlaces.displayLine(it.line))
                                        append(" to ")
                                        append(it.to)
                                        append(" at ")
                                        append(Bus165Schedule.formatHm(it.nextMinutes))
                                    }
                                },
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
                            setContentDescription(
                                R.id.bus_cycle,
                                app.getString(
                                    R.string.widget_bus_cycle_to_stop,
                                    place.title,
                                    place.next().title,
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
                            "widgetIds=${groupIds.joinToString()} elapsedNs=${SystemClock.elapsedRealtimeNanos() - publishStartNs} route=$place native=true",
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

    private fun compactCountdownLabel(context: Context, minutes: Int?): String = when (minutes) {
        null -> context.getString(R.string.widget_bus_countdown_done)
        0 -> context.getString(R.string.widget_bus_countdown_now)
        else -> context.getString(R.string.widget_bus_countdown_compact_minutes, minutes)
    }
}
