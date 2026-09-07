package app.nimbule.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import app.nimbule.R
import app.nimbule.data.LatestPhotoCopy
import app.nimbule.data.LatestPhotoReader
import app.nimbule.ui.PolaroidActivity

object PolaroidFastPush {
    fun show(context: Context, shuffle: Boolean = false) {
        val app = context.applicationContext
        val mgr = AppWidgetManager.getInstance(app)
        val ids = mgr.getAppWidgetIds(ComponentName(app, PolaroidReceiver::class.java))
        if (ids.isEmpty()) return
        val density = app.resources.displayMetrics.density
        val opts = mgr.getAppWidgetOptions(ids[0])
        val minSide = minOf(
            opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH).takeIf { it > 0 } ?: 148,
            opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 148,
        )
        val sizePx = (minSide * density).toInt().coerceIn(280, 640)
        val picked = if (shuffle) LatestPhotoReader.random(app) else LatestPhotoReader.current(app)
        val photo = picked?.second?.let { LatestPhotoReader.thumbnail(app, it, sizePx) }
        val stamp = picked?.first?.let { LatestPhotoCopy.dateStamp(it.takenEpochMs) }.orEmpty()
        val bmp = PolaroidRenderer.render(app, photo, stamp, sizePx)
        val views = RemoteViews(app.packageName, R.layout.polaroid_fast)
        views.setImageViewBitmap(R.id.polaroid_face, bmp)
        val open = Intent(app, PolaroidActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        views.setOnClickPendingIntent(
            R.id.polaroid_face,
            PendingIntent.getActivity(
                app,
                44,
                open,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        mgr.updateAppWidget(ids, views)
    }
}
