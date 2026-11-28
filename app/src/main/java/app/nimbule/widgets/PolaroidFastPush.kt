package app.nimbule.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.widget.RemoteViews
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import app.nimbule.R
import app.nimbule.data.LatestPhotoCopy
import app.nimbule.data.LatestPhotoReader

object PolaroidFastPush {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var renderJob: Job? = null

    fun show(context: Context, shuffle: Boolean = false, onComplete: (() -> Unit)? = null) {
        val app = context.applicationContext
        synchronized(this) {
            renderJob?.cancel()
            renderJob = scope.launch {
            try {
            val mgr = AppWidgetManager.getInstance(app)
            val ids = mgr.getAppWidgetIds(ComponentName(app, PolaroidReceiver::class.java))
            if (ids.isEmpty()) return@launch
            val density = app.resources.displayMetrics.density
            val opts = mgr.getAppWidgetOptions(ids[0])
            val minSide = minOf(
                opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH).takeIf { it > 0 } ?: 148,
                opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 148,
            )
            val sizePx = (minSide * density).toInt().coerceIn(280, 640)
            val picked = if (shuffle) LatestPhotoReader.nextRandom(app) else LatestPhotoReader.current(app)
            val photo = picked?.second?.let { LatestPhotoReader.thumbnail(app, it, sizePx) }
            val displayed = picked?.takeIf { photo != null }
            val stamp = displayed?.first?.let { LatestPhotoCopy.dateStamp(it.takenEpochMs) }.orEmpty()
            val bmp = PolaroidRenderer.render(app, photo, stamp, sizePx)
            if (photo != null && photo != bmp && !photo.isRecycled) photo.recycle()
            val views = RemoteViews(app.packageName, R.layout.polaroid_fast)
            views.setImageViewBitmap(R.id.polaroid_face, bmp)
            val whiteH = sizePx * 0.23f
            views.setViewLayoutHeight(R.id.polaroid_shuffle, whiteH, TypedValue.COMPLEX_UNIT_PX)
            views.setViewLayoutMargin(R.id.polaroid_photo, RemoteViews.MARGIN_BOTTOM, whiteH, TypedValue.COMPLEX_UNIT_PX)
            views.setOnClickPendingIntent(
                R.id.polaroid_photo,
                PendingIntent.getActivity(app, 44, LatestPhotoReader.viewIntent(app, displayed?.second), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
            views.setOnClickPendingIntent(
                R.id.polaroid_shuffle,
                PendingIntent.getBroadcast(app, 46, Intent(app, PolaroidShuffleReceiver::class.java).setAction(PolaroidReceiver.ACTION_SHUFFLE), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
            mainHandler.post {
                mgr.updateAppWidget(ids, views)
                LatestPhotoReader.rememberDisplayed(app, displayed?.first)
            }
            } finally {
                onComplete?.let { mainHandler.post(it) }
            }
            }
        }
    }
}
