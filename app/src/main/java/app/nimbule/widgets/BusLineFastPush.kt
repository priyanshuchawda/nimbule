package app.nimbule.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.widget.RemoteViews
import app.nimbule.R
import app.nimbule.M1Trace
import app.nimbule.data.BusPlace
import app.nimbule.data.BusPlaces
import app.nimbule.ui.Bus165Activity

object BusLineFastPush {
    fun show(context: Context, place: BusPlace) {
        M1Trace.asyncSection("BusLineFastPush.show") {
        val app = context.applicationContext
        val mgr = AppWidgetManager.getInstance(app)
        val ids = mgr.getAppWidgetIds(ComponentName(app, BusLineReceiver::class.java))
        if (ids.isEmpty()) return@asyncSection
        val density = app.resources.displayMetrics.density
        val opts = mgr.getAppWidgetOptions(ids[0])
        val w = ((opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH).takeIf { it > 0 }
            ?: 220) * density).toInt()
        val h = ((opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 }
            ?: 80) * density).toInt()
        val bmp = BusLineCache.face(app, BusPlaces.glance(place), w, h)
        val views = RemoteViews(app.packageName, R.layout.bus_line_fast)
        views.setImageViewBitmap(R.id.bus_face, bmp)
        val chip = BusLineRenderer.chipPx(h)
        val inset = BusLineRenderer.chipInset(h)
        views.setViewLayoutWidth(R.id.bus_cycle, chip.toFloat(), TypedValue.COMPLEX_UNIT_PX)
        views.setViewLayoutHeight(R.id.bus_cycle, chip.toFloat(), TypedValue.COMPLEX_UNIT_PX)
        views.setViewLayoutMargin(
            R.id.bus_cycle,
            RemoteViews.MARGIN_END,
            inset,
            TypedValue.COMPLEX_UNIT_PX,
        )
        val list = PendingIntent.getActivity(
            app,
            11,
            Intent(app, Bus165Activity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cycle = PendingIntent.getBroadcast(
            app,
            12,
            Intent(app, BusLineCycleReceiver::class.java).setAction(BusLineReceiver.ACTION_CYCLE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.bus_list, list)
        views.setOnClickPendingIntent(R.id.bus_cycle, cycle)
        mgr.updateAppWidget(ids, views)
        }
    }
}
