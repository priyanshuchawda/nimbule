package app.nimbule.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.TypedValue
import android.widget.RemoteViews
import app.nimbule.M1Trace
import app.nimbule.R
import app.nimbule.data.LatestPhoto
import app.nimbule.data.LatestPhotoCopy
import app.nimbule.data.LatestPhotoReader
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicBoolean
import java.lang.ref.WeakReference

/** Single active render and at most one coalesced pending request. */
object PolaroidFastPush {
    private val syntheticSequence = AtomicInteger()
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "nimbule-polaroid").apply { isDaemon = true }
    }
    private val lock = Any()
    private var runnerScheduled = false
    private var active: Request? = null
    private var pending: Request? = null

    private data class Request(
        val context: WeakReference<Context>,
        val shuffle: Boolean,
        val complete: Completion,
    )

    internal class Completion(
        private val callback: (() -> Unit)?,
        private val operationSpan: M1Trace.Span?,
        private val queueSpan: M1Trace.Span?,
    ) {
        constructor(callback: () -> Unit) : this(callback, null, null)

        private val completed = AtomicBoolean(false)
        private val queueFinished = AtomicBoolean(false)

        fun queueStarted() {
            if (queueFinished.compareAndSet(false, true)) M1Trace.endAsync(queueSpan)
        }

        fun finish() {
            if (completed.compareAndSet(false, true)) {
                queueStarted()
                M1Trace.endAsync(operationSpan)
                runCatching { callback?.invoke() }
                    .onFailure { android.util.Log.e("NimbulePolaroid", "Receiver completion failed", it) }
            }
        }
    }

    fun show(context: Context, shuffle: Boolean = false, onComplete: (() -> Unit)? = null) {
        val operationSpan = M1Trace.beginAsync("Polaroid.operation")
        val queueSpan = M1Trace.beginAsync("Polaroid.queueWait")
        val request = Request(
            WeakReference(context.applicationContext),
            shuffle,
            Completion(onComplete, operationSpan, queueSpan),
        )
        var superseded: Request? = null
        var rejected: Request? = null
        synchronized(lock) {
            val current = active
            if (!shuffle && current?.shuffle == true) {
                rejected = request
            } else {
                val queued = pending
                if (!shouldReplacePending(queued?.shuffle, shuffle)) {
                    rejected = request
                } else {
                    superseded = queued
                    pending = request
                }
                if (rejected == null && !runnerScheduled) {
                    runnerScheduled = true
                    try {
                        executor.execute(::drain)
                    } catch (error: RejectedExecutionException) {
                        runnerScheduled = false
                        rejected = pending
                        pending = null
                        android.util.Log.e("NimbulePolaroid", "Render request rejected", error)
                    }
                }
            }
        }
        superseded?.complete?.finish()
        rejected?.complete?.finish()
    }

    internal fun shouldReplacePending(queuedIsShuffle: Boolean?, incomingIsShuffle: Boolean): Boolean =
        queuedIsShuffle != true || incomingIsShuffle

    private fun drain() {
        while (true) {
            val request = synchronized(lock) {
                val next = pending
                pending = null
                active = next
                if (next == null) runnerScheduled = false
                next
            } ?: return

            try {
                request.complete.queueStarted()
                renderAndPublish(request)
            } catch (error: Exception) {
                android.util.Log.e("NimbulePolaroid", "Photo render failed", error)
            } finally {
                request.complete.finish()
                synchronized(lock) { active = null }
            }
        }
    }

    private fun renderAndPublish(request: Request) {
        val app = request.context.get()?.applicationContext ?: return
        val manager = AppWidgetManager.getInstance(app)
        val ids = manager.getAppWidgetIds(ComponentName(app, PolaroidReceiver::class.java))
        if (ids.isEmpty()) return

        // Benchmark fixture mode never queries MediaStore, even when the user has
        // granted access. This keeps M0Bench deterministic and avoids personal media.
        val syntheticFixture = M1Trace.usesSyntheticPhotoFixture(app)
        val pool = if (syntheticFixture) {
            LatestPhotoReader.PhotoQuery(emptyList(), succeeded = true)
        } else {
            M1Trace.section("Polaroid.mediaQuery") { LatestPhotoReader.queryRecent(app) }
        }
        if (!pool.succeeded) return
        val currentId = LatestPhotoReader.lastDisplayedId(app)
        val alternatives = if (request.shuffle) pool.photos.filterNot { it.first.id == currentId } else pool.photos
        val selected = when {
            pool.photos.isEmpty() -> null
            request.shuffle -> alternatives.ifEmpty { pool.photos }.random()
            else -> pool.photos.firstOrNull { it.first.id == currentId } ?: pool.photos.first()
        }

        val density = app.resources.displayMetrics.density
        val options = manager.getAppWidgetOptions(ids[0])
        val minSide = minOf(
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH).takeIf { it > 0 } ?: 148,
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 148,
        )
        val sizePx = (minSide * density).toInt().coerceIn(280, 640)
        var photo: android.graphics.Bitmap? = null
        var displayed: Pair<LatestPhoto, Uri>? = null
        val candidates = selected?.let { first ->
            listOf(first) + pool.photos.filterNot {
                it.first.id == first.first.id || (request.shuffle && it.first.id == currentId)
            }.shuffled().take(2)
        }.orEmpty()
        for (candidate in candidates) {
            photo = M1Trace.section("Polaroid.thumbnailDecode") {
                LatestPhotoReader.thumbnail(app, candidate.second, sizePx)
            }
            if (photo != null) {
                displayed = candidate
                break
            }
        }
        if (candidates.isNotEmpty() && photo == null) {
            android.util.Log.w("NimbulePolaroid", "No thumbnail decoded; preserving current widget image")
            return
        }
        if (candidates.isEmpty() && syntheticFixture) {
            photo = M1Trace.syntheticPhoto(sizePx, syntheticSequence.getAndIncrement())
        }

        val stamp = displayed?.first?.let { LatestPhotoCopy.dateStamp(it.takenEpochMs) }.orEmpty()
        val bitmap = try {
            M1Trace.section("Polaroid.renderer") { PolaroidRenderer.render(app, photo, stamp, sizePx) }
        } finally {
            photo?.takeIf { !it.isRecycled }?.recycle()
        }
        try {
            synchronized(lock) {
                if (!request.shuffle && pending?.shuffle == true) return
                val views = RemoteViews(app.packageName, R.layout.polaroid_fast).apply {
                    setImageViewBitmap(R.id.polaroid_face, bitmap)
                    val whiteHeight = sizePx * 0.23f
                    setViewLayoutHeight(R.id.polaroid_shuffle, whiteHeight, TypedValue.COMPLEX_UNIT_PX)
                    setViewLayoutMargin(R.id.polaroid_photo, RemoteViews.MARGIN_BOTTOM, whiteHeight, TypedValue.COMPLEX_UNIT_PX)
                    setOnClickPendingIntent(
                        R.id.polaroid_photo,
                        PendingIntent.getActivity(
                            app,
                            44,
                            LatestPhotoReader.viewIntent(app, displayed?.second),
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        ),
                    )
                    setOnClickPendingIntent(
                        R.id.polaroid_shuffle,
                        PendingIntent.getBroadcast(
                            app,
                            46,
                            Intent(app, PolaroidShuffleReceiver::class.java)
                                .setAction(PolaroidReceiver.ACTION_SHUFFLE),
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        ),
                    )
                }
                M1Trace.section("Polaroid.remoteViewsPublish") { manager.updateAppWidget(ids, views) }
                LatestPhotoReader.rememberDisplayed(app, displayed?.first)
            }
        } finally {
            bitmap.recycle()
        }
    }
}
