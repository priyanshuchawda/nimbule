package app.nimbule.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.TypedValue
import android.widget.RemoteViews
import app.nimbule.R
import app.nimbule.data.LatestPhotoCopy
import app.nimbule.data.LatestPhotoReader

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
        if (photo != null && photo != bmp && !photo.isRecycled) photo.recycle()
        val views = RemoteViews(app.packageName, R.layout.polaroid_fast)
        views.setImageViewBitmap(R.id.polaroid_face, bmp)
        val whiteH = sizePx * 0.23f
        if (Build.VERSION.SDK_INT >= 31) {
            views.setViewLayoutHeight(R.id.polaroid_shuffle, whiteH, TypedValue.COMPLEX_UNIT_PX)
            views.setViewLayoutMargin(
                R.id.polaroid_photo,
                RemoteViews.MARGIN_BOTTOM,
                whiteH,
                TypedValue.COMPLEX_UNIT_PX,
            )
        }
        views.setOnClickPendingIntent(
            R.id.polaroid_photo,
            PendingIntent.getActivity(
                app,
                44,
                LatestPhotoReader.viewIntent(app, picked?.second),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        views.setOnClickPendingIntent(
            R.id.polaroid_shuffle,
            PendingIntent.getBroadcast(
                app,
                46,
                Intent(app, PolaroidReceiver::class.java).setAction(PolaroidReceiver.ACTION_SHUFFLE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        mgr.updateAppWidget(ids, views)
    }
}
