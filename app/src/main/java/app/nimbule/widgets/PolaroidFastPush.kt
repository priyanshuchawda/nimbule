package app.nimbule.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.TypedValue
import android.widget.RemoteViews
import app.nimbule.NimbuleDiagnostics
import app.nimbule.M1Trace
import app.nimbule.R
import app.nimbule.data.LatestPhoto
import app.nimbule.data.LatestPhotoCopy
import app.nimbule.data.LatestPhotoReader
import app.nimbule.data.identity
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicBoolean
import java.lang.ref.WeakReference

/** Single active render and at most one coalesced pending request. */
object PolaroidFastPush {
    enum class Outcome {
        PUBLISHED_SUCCESSFULLY, COALESCED, SUPERSEDED, REJECTED, NO_WIDGET_INSTANCES,
        PUBLISHED_EMPTY_PLACEHOLDER, QUERY_FAILURE, DECODE_FAILURE, RENDER_FAILURE, PUBLICATION_FAILURE,
    }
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
        private val outcomeCallback: ((Outcome) -> Unit)?,
        private val operationSpan: M1Trace.Span?,
        private val queueSpan: M1Trace.Span?,
    ) {
        constructor(callback: () -> Unit) : this(callback, null, null, null)
        constructor(callback: () -> Unit, outcomeCallback: (Outcome) -> Unit) :
            this(callback, outcomeCallback, null, null)

        private val completed = AtomicBoolean(false)
        private val queueFinished = AtomicBoolean(false)

        fun queueStarted() {
            if (queueFinished.compareAndSet(false, true)) M1Trace.endAsync(queueSpan)
        }

        fun <T> publication(block: () -> T): T =
            M1Trace.relatedAsync("Polaroid.remoteViewsPublish", operationSpan, block)

        fun finish(outcome: Outcome = Outcome.REJECTED) {
            if (completed.compareAndSet(false, true)) {
                queueStarted()
                M1Trace.markRelated("Polaroid.outcome.${outcome.name}", operationSpan)
                M1Trace.endAsync(operationSpan)
                runCatching { callback?.invoke() }
                    .onFailure { NimbuleDiagnostics.logFailure("NimbulePolaroid", "receiver_completion_failed", it) }
                runCatching { outcomeCallback?.invoke(outcome) }
                    .onFailure { NimbuleDiagnostics.logFailure("NimbulePolaroid", "outcome_callback_failed", it) }
            }
        }
    }

    fun show(
        context: Context,
        shuffle: Boolean = false,
        onOutcome: ((Outcome) -> Unit)? = null,
        onComplete: (() -> Unit)? = null,
    ) {
        val operationSpan = M1Trace.beginAsync("Polaroid.operation")
        val queueSpan = M1Trace.beginAsync("Polaroid.queueWait")
        val request = Request(
            WeakReference(context.applicationContext),
            shuffle,
            Completion(onComplete, onOutcome, operationSpan, queueSpan),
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
                        NimbuleDiagnostics.logFailure("NimbulePolaroid", "render_request_rejected", error)
                    }
                }
            }
        }
        superseded?.complete?.finish(Outcome.SUPERSEDED)
        rejected?.complete?.finish(Outcome.REJECTED)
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
                request.complete.finish(renderAndPublish(request))
            } catch (error: Exception) {
                NimbuleDiagnostics.logFailure("NimbulePolaroid", "photo_render_failed", error)
                request.complete.finish(Outcome.RENDER_FAILURE)
            } finally {
                synchronized(lock) { active = null }
            }
        }
    }

    private fun renderAndPublish(request: Request): Outcome {
        val app = request.context.get()?.applicationContext ?: return Outcome.REJECTED
        val manager = AppWidgetManager.getInstance(app)
        val ids = manager.getAppWidgetIds(ComponentName(app, PolaroidReceiver::class.java))
        if (ids.isEmpty()) return Outcome.NO_WIDGET_INSTANCES

        // Benchmark fixture mode never queries MediaStore, even when the user has
        // granted access. This keeps M0Bench deterministic and avoids personal media.
        val syntheticFixture = M1Trace.usesSyntheticPhotoFixture(app)
        val emptyGalleryFixture = M1Trace.usesEmptyPhotoFixture(app)
        val pool = try {
            if (request.shuffle && !syntheticFixture && !emptyGalleryFixture) {
                M1Trace.section("Polaroid.mediaQuery") { LatestPhotoReader.queryRecent(app) }
            } else {
                LatestPhotoReader.PhotoQuery(emptyList(), succeeded = true)
            }
        } catch (error: Exception) {
            NimbuleDiagnostics.logFailure("NimbulePolaroid", "photo_query_failed", error)
            return Outcome.QUERY_FAILURE
        }
        if (!pool.succeeded) return Outcome.QUERY_FAILURE
        val currentIdentity = LatestPhotoReader.lastDisplayedIdentity(app)
        val restore = if (!request.shuffle && !syntheticFixture && !emptyGalleryFixture) {
            M1Trace.section("Polaroid.restoreLookup") { LatestPhotoReader.currentForRestore(app) }
        } else null
        if (restore != null && !restore.succeeded) return Outcome.QUERY_FAILURE
        val alternatives = if (request.shuffle) pool.photos.filterNot { it.first.identity() == currentIdentity } else emptyList()
        val selected = when {
            restore != null -> restore.photo
            pool.photos.isEmpty() -> null
            request.shuffle -> alternatives.ifEmpty { pool.photos }.random()
            else -> null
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
        var emptyPlaceholder = selected == null && (!syntheticFixture || emptyGalleryFixture) &&
            (restore?.galleryEmpty ?: pool.photos.isEmpty())
        val candidates = selected?.let { first ->
            if (request.shuffle) listOf(first) + pool.photos.filterNot {
                it.first.identity() == first.first.identity() || it.first.identity() == currentIdentity
            }.shuffled().take(2) else listOf(first)
        }.orEmpty()
        for (candidate in candidates) {
            photo = M1Trace.section("Polaroid.thumbnailDecode") {
                LatestPhotoReader.thumbnail(app, candidate.second, sizePx, candidate.first)
            }
            if (photo != null) {
                displayed = candidate
                break
            }
        }
        if (!request.shuffle && selected != null && photo == null) {
            val fallback = try {
                M1Trace.section("Polaroid.mediaQueryFallback") { LatestPhotoReader.queryRecent(app) }
            } catch (error: Exception) {
                NimbuleDiagnostics.logFailure("NimbulePolaroid", "photo_fallback_query_failed", error)
                return Outcome.QUERY_FAILURE
            }
            if (!fallback.succeeded) return Outcome.QUERY_FAILURE
            if (fallback.photos.isEmpty()) emptyPlaceholder = true
            for (candidate in fallback.photos.filterNot {
                it.first.identity() == selected.first.identity()
            }.shuffled().take(2)) {
                photo = M1Trace.section("Polaroid.thumbnailDecode") {
                    LatestPhotoReader.thumbnail(app, candidate.second, sizePx, candidate.first)
                }
                if (photo != null) {
                    displayed = candidate
                    break
                }
            }
        }
        if (candidates.isNotEmpty() && photo == null && !emptyPlaceholder) {
            android.util.Log.w("NimbulePolaroid", "No thumbnail decoded; preserving current widget image")
            return Outcome.DECODE_FAILURE
        }
        if (candidates.isEmpty() && syntheticFixture && !emptyGalleryFixture) {
            photo = M1Trace.syntheticPhoto(sizePx, syntheticSequence.getAndIncrement())
        }

        val stamp = displayed?.first?.let { LatestPhotoCopy.dateStamp(it.takenEpochMs) }.orEmpty()
        val bitmap = try {
            M1Trace.section("Polaroid.renderer") { PolaroidRenderer.render(app, photo, stamp, sizePx) }
        } catch (error: Exception) {
            NimbuleDiagnostics.logFailure("NimbulePolaroid", "photo_renderer_failed", error)
            return Outcome.RENDER_FAILURE
        } finally {
            photo?.takeIf { !it.isRecycled }?.recycle()
        }
        try {
            synchronized(lock) {
                if (!request.shuffle && pending?.shuffle == true) return Outcome.COALESCED
                val mediaPhoto = displayed
                if (mediaPhoto != null &&
                    !LatestPhotoReader.isPhotoStillAccessible(app, mediaPhoto.second, mediaPhoto.first)
                ) {
                    return Outcome.DECODE_FAILURE
                }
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
                request.complete.publication {
                    manager.updateAppWidget(ids, views)
                }
                if (displayed != null) LatestPhotoReader.rememberDisplayed(app, displayed.first)
                else if (emptyPlaceholder) LatestPhotoReader.clearDisplayed(app)
            }
            return if (emptyPlaceholder) Outcome.PUBLISHED_EMPTY_PLACEHOLDER else Outcome.PUBLISHED_SUCCESSFULLY
        } catch (error: Exception) {
            NimbuleDiagnostics.logFailure("NimbulePolaroid", "widget_publication_failed", error)
            return Outcome.PUBLICATION_FAILURE
        } finally {
            bitmap.recycle()
        }
    }
}
