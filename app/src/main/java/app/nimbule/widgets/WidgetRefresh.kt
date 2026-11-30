package app.nimbule.widgets

import android.content.Context
import android.os.SystemClock
import androidx.glance.appwidget.updateAll
import app.nimbule.M1Trace
import app.nimbule.data.MusicPublisher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Process-local, serialized refresh actor. Wallpaper bursts are merged for one short window. */
object WidgetRefresh {
    private const val COALESCE_WINDOW_MS = 350L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val signal = Channel<Unit>(Channel.CONFLATED)
    private val accumulator = WidgetRefreshBatchAccumulator()
    private val workerLock = Any()
    @Volatile private var workerStarted = false
    @Volatile private var appContext: Context? = null

    fun request(context: Context, reason: WidgetRefreshReason) {
        val app = context.applicationContext
        appContext = app
        val traceSpan = M1Trace.beginAsync("WidgetRefresh.request.${reason.name}")
        accumulator.add(reason, traceSpan)
        signal.trySend(Unit)
        ensureWorker()
    }

    private fun ensureWorker() {
        if (workerStarted) return
        synchronized(workerLock) {
            if (workerStarted) return
            workerStarted = true
            scope.launch { runActor() }
        }
    }

    private suspend fun runActor() {
        while (scope.isActive) {
            signal.receive()
            var pending = accumulator.take() ?: continue
            if (!pending.batch.immediate) {
                val deadline = SystemClock.elapsedRealtime() + COALESCE_WINDOW_MS
                while (!pending.batch.immediate) {
                    val remainingMs = deadline - SystemClock.elapsedRealtime()
                    if (remainingMs <= 0L) break
                    val received = withTimeoutOrNull(remainingMs) {
                        signal.receive()
                        true
                    } ?: false
                    if (!received) break
                    pending = accumulator.take()?.let { pending.merge(it) } ?: pending
                }
            }
            pending = accumulator.take()?.let { pending.merge(it) } ?: pending
            try {
                M1Trace.asyncSpan("WidgetRefresh.batch") {
                    execute(pending.batch)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // Keep the process-local actor alive if batch-level work fails unexpectedly.
                android.util.Log.e(
                    "NimbuleWidgetRefresh",
                    "Refresh batch failed for ${pending.batch.reasons}",
                    error,
                )
            } finally {
                pending.traceSpans.forEach(M1Trace::endAsync)
            }
        }
    }

    private fun PendingWidgetRefresh.merge(other: PendingWidgetRefresh): PendingWidgetRefresh {
        val mergedBatch = other.batch.reasons.fold(batch) { current, reason -> current.merge(reason) }
        return PendingWidgetRefresh(mergedBatch, traceSpans + other.traceSpans)
    }

    private suspend fun execute(batch: WidgetRefreshBatch) {
        for (target in WidgetRefreshTarget.entries) {
            if (target !in batch.targets) continue
            try {
                M1Trace.asyncSpan("WidgetRefresh.target.${target.name}") {
                    executeTarget(target)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.e(
                    "NimbuleWidgetRefresh",
                    "Refresh target $target failed for ${batch.reasons}",
                    error,
                )
            }
        }
    }

    private suspend fun executeTarget(target: WidgetRefreshTarget) {
        val app = appContext ?: return
        when (target) {
            WidgetRefreshTarget.CLOCK -> {
                AnalogScallopClockRenderer.invalidate()
                ClockTicker.showNow(app, force = true)
                ClockTicker.schedule(app)
            }
            WidgetRefreshTarget.BUS -> {
                BusLineCache.invalidate()
                BusLineFastPush.show(app)
            }
            WidgetRefreshTarget.POLAROID -> PolaroidFastPush.show(app, shuffle = false)
            WidgetRefreshTarget.CAPSULE -> GlanceCapsuleWidget().updateAll(app)
            WidgetRefreshTarget.MUSIC -> MusicPublisher.pushNow(app, force = true)
            WidgetRefreshTarget.NOW -> NowWidget().updateAll(app)
            WidgetRefreshTarget.WEATHER -> WeatherBubbleWidget().updateAll(app)
        }
    }
}
