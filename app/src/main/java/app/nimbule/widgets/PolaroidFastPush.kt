package app.nimbule.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.TypedValue
import android.widget.RemoteViews
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import app.nimbule.R
import app.nimbule.data.LatestPhotoCopy
import app.nimbule.data.LatestPhotoReader
import app.nimbule.data.LatestPhoto

object PolaroidFastPush {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "nimbule-polaroid").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val generation = AtomicLong()

    fun show(context: Context, shuffle: Boolean = false) {
        val app = context.applicationContext
        val requestGeneration = generation.incrementAndGet()
        executor.execute {
            if (requestGeneration != generation.get()) return@execute
            try {
            val mgr = AppWidgetManager.getInstance(app)
            val ids = mgr.getAppWidgetIds(ComponentName(app, PolaroidReceiver::class.java))
            if (ids.isEmpty()) return@execute
            val density = app.resources.displayMetrics.density
            val opts = mgr.getAppWidgetOptions(ids[0])
            val minSide = minOf(
                opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH).takeIf { it > 0 } ?: 148,
                opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 148,
            )
            val sizePx = (minSide * density).toInt().coerceIn(280, 640)
            val first = if (shuffle) LatestPhotoReader.nextRandom(app) else LatestPhotoReader.current(app)
            val alternatives = if (first == null) emptyList() else LatestPhotoReader.recent(app)
                .filterNot { it.first.id == first.first.id }
                .shuffled()
                .take(2)
            val candidates = listOfNotNull(first) + alternatives
            var displayed: Pair<LatestPhoto, Uri>? = null
            var photo: android.graphics.Bitmap? = null
            for (candidate in candidates) {
                photo = LatestPhotoReader.thumbnail(app, candidate.second, sizePx)
                if (photo != null) {
                    displayed = candidate
                    break
                }
            }
            if (candidates.isNotEmpty() && photo == null) {
                android.util.Log.w("NimbulePolaroid", "No thumbnail decoded; keeping current widget image")
                return@execute
            }
            val stamp = displayed?.first?.let { LatestPhotoCopy.dateStamp(it.takenEpochMs) }.orEmpty()
            val bmp = try {
                PolaroidRenderer.render(app, photo, stamp, sizePx)
            } finally {
                if (photo != null && !photo.isRecycled) photo.recycle()
            }
            if (requestGeneration != generation.get()) {
                bmp.recycle()
                return@execute
            }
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
                if (requestGeneration == generation.get()) {
                    try {
                        mgr.updateAppWidget(ids, views)
                        LatestPhotoReader.rememberDisplayed(app, displayed?.first)
                    } catch (error: RuntimeException) {
                        android.util.Log.e("NimbulePolaroid", "Widget publish failed", error)
                    } finally {
                        bmp.recycle()
                    }
                } else {
                    bmp.recycle()
                }
            }
            } catch (error: Exception) {
                android.util.Log.e("NimbulePolaroid", "Photo render failed", error)
            }
        }
    }
}
