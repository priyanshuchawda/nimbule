package app.nimbule.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.widget.RemoteViews
import app.nimbule.M1Trace
import app.nimbule.R
import app.nimbule.data.BusPlace
import app.nimbule.ui.Bus165Activity

object BusLineFastPush {
    fun show(context: Context, place: BusPlace, targetWidgetIds: IntArray? = null) {
        M1Trace.asyncSection("BusLineFastPush.show") {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            val ids = (targetWidgetIds
                ?: manager.getAppWidgetIds(ComponentName(app, BusLineReceiver::class.java)))
                .distinct()
                .filter { it > 0 }
            if (ids.isEmpty()) return@asyncSection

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
                val bitmap = M1Trace.section("BusLineFastPush.render") {
                    BusLineCache.face(app, place, size.widthPx, size.heightPx)
                }
                val views = RemoteViews(app.packageName, R.layout.bus_line_fast).apply {
                    setImageViewBitmap(R.id.bus_face, bitmap)
                    val chip = BusLineRenderer.chipPx(size.heightPx)
                    val inset = BusLineRenderer.chipInset(size.heightPx)
                    setViewLayoutWidth(R.id.bus_cycle, chip.toFloat(), TypedValue.COMPLEX_UNIT_PX)
                    setViewLayoutHeight(R.id.bus_cycle, chip.toFloat(), TypedValue.COMPLEX_UNIT_PX)
                    setViewLayoutMargin(
                        R.id.bus_cycle,
                        RemoteViews.MARGIN_END,
                        inset,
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
                M1Trace.section("BusLineFastPush.publish") {
                    manager.updateAppWidget(groupIds.toIntArray(), views)
                }
            }
        }
    }
}
