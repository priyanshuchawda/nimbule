package app.nimbule.widgets

import android.content.Context
import androidx.glance.appwidget.updateAll
import app.nimbule.M1Trace
import app.nimbule.data.MusicPublisher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Process-local, serialized refresh actor. Wallpaper bursts are merged for one short window. */
object WidgetRefresh {
    private const val COALESCE_WINDOW_MS = 350L
    private const val DEFAULT_AWAIT_TIMEOUT_MS = 7_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var appContext: Context? = null

    private val actor = WidgetRefreshActor(
        scope = scope,
        coalescingWindowMs = COALESCE_WINDOW_MS,
        processBatch = { batch ->
            val failed = M1Trace.asyncSpan("WidgetRefresh.batch") { execute(batch) }
            WidgetRefreshExecutionResult(failedTargets = failed)
        },
        onBatchFailure = { batch, error ->
            android.util.Log.e(
                "NimbuleWidgetRefresh",
                "Refresh batch failed for ${batch.reasons}",
                error,
            )
        },
    )

    fun request(context: Context, reason: WidgetRefreshReason) {
        appContext = context.applicationContext
        actor.submit(reason, M1Trace.beginAsync("WidgetRefresh.request.${reason.name}"))
    }

    /**
     * Enqueue a refresh and wait for its serialized batch to finish, bounded for goAsync receivers.
     * A null result means the wait timed out; the actor continues its process-local batch.
     */
    internal suspend fun requestAndAwait(
        context: Context,
        reason: WidgetRefreshReason,
        timeoutMs: Long = DEFAULT_AWAIT_TIMEOUT_MS,
    ): WidgetRefreshExecutionResult? {
        appContext = context.applicationContext
        val completion = actor.submit(reason, M1Trace.beginAsync("WidgetRefresh.request.${reason.name}"))
        return withTimeoutOrNull(timeoutMs.coerceAtLeast(1L)) { completion.await() }
    }

    private suspend fun execute(batch: WidgetRefreshBatch): Set<WidgetRefreshTarget> =
        executeRefreshTargets(
            batch = batch,
            executeTarget = { target ->
                M1Trace.asyncSpan("WidgetRefresh.target.${target.name}") {
                    executeTarget(target)
                }
            },
            onFailure = { target, error ->
                android.util.Log.e(
                    "NimbuleWidgetRefresh",
                    "Refresh target $target failed for ${batch.reasons}",
                    error,
                )
            },
        )

    private suspend fun executeTarget(target: WidgetRefreshTarget) {
        val app = appContext ?: return
        when (target) {
            WidgetRefreshTarget.CLOCK -> {
                AnalogScallopClockRenderer.invalidate()
                ClockTicker.showNowAndWait(app, force = true)
                ClockTicker.schedule(app)
            }
            WidgetRefreshTarget.BUS -> {
                BusLineCache.invalidate()
                BusLineFastPush.show(app)
            }
            WidgetRefreshTarget.POLAROID -> publishPolaroidAndWait(app)
            WidgetRefreshTarget.CAPSULE -> GlanceCapsuleWidget().updateAll(app)
            WidgetRefreshTarget.MUSIC -> MusicPublisher.pushNow(app, force = true)
            WidgetRefreshTarget.NOW -> NowWidget().updateAll(app)
            WidgetRefreshTarget.WEATHER -> WeatherBubbleWidget().updateAll(app)
        }
    }

    private suspend fun publishPolaroidAndWait(context: Context) {
        val outcome = suspendCancellableCoroutine { continuation ->
            try {
                PolaroidFastPush.show(
                    context,
                    shuffle = false,
                    onOutcome = { result ->
                        if (continuation.isActive) continuation.resume(result)
                    },
                )
            } catch (error: Exception) {
                if (continuation.isActive) continuation.resumeWithException(error)
            }
        }
        when (outcome) {
            PolaroidFastPush.Outcome.PUBLISHED_SUCCESSFULLY,
            PolaroidFastPush.Outcome.PUBLISHED_EMPTY_PLACEHOLDER,
            PolaroidFastPush.Outcome.COALESCED,
            PolaroidFastPush.Outcome.SUPERSEDED,
            PolaroidFastPush.Outcome.NO_WIDGET_INSTANCES,
            -> Unit
            else -> error("Polaroid refresh finished with $outcome")
        }
    }
}
