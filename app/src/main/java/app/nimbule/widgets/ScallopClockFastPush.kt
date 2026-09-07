package app.nimbule.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import app.nimbule.R

/** Pushes a live analog face without waiting on Glance SessionWorker. */
object ScallopClockFastPush {
    fun show(context: Context) {
        val app = context.applicationContext
        val mgr = AppWidgetManager.getInstance(app)
        val ids = mgr.getAppWidgetIds(ComponentName(app, ScallopClockReceiver::class.java))
        if (ids.isEmpty()) return
        val density = app.resources.displayMetrics.density
        val opts = mgr.getAppWidgetOptions(ids[0])
        val minSide = minOf(
            opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH).takeIf { it > 0 } ?: 148,
            opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 148,
        )
        val sizePx = (minSide * density).toInt().coerceIn(280, 640)
        val bmp = AnalogScallopClockRenderer.render(app, sizePx = sizePx)
        val views = RemoteViews(app.packageName, R.layout.scallop_clock_fast)
        views.setImageViewBitmap(R.id.clock_face, bmp)
        views.setOnClickPendingIntent(R.id.clock_face, clockPending(app))
        mgr.updateAppWidget(ids, views)
    }

    private fun clockPending(app: Context): PendingIntent {
        val known = listOf("com.google.android.deskclock", "com.android.deskclock")
        val launch = known.firstNotNullOfOrNull { pkg ->
            app.packageManager.getLaunchIntentForPackage(pkg)
        } ?: Intent(Intent.ACTION_MAIN).setClassName(
            "com.android.deskclock",
            "com.android.deskclock.DeskClockTabActivity",
        )
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(
            app,
            43,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
