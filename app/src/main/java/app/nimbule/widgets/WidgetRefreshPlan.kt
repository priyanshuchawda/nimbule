package app.nimbule.widgets

import android.os.SystemClock
import app.nimbule.M1Trace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private val allRefreshTargets = setOf(
    WidgetRefreshTarget.CLOCK,
    WidgetRefreshTarget.BUS,
    WidgetRefreshTarget.POLAROID,
    WidgetRefreshTarget.CAPSULE,
    WidgetRefreshTarget.MUSIC,
    WidgetRefreshTarget.NOW,
    WidgetRefreshTarget.WEATHER,
)

enum class WidgetRefreshTarget {
    CLOCK,
    BUS,
    CAPSULE,
    MUSIC,
    NOW,
    WEATHER,
    POLAROID,
}

/** Reasons describe which source changed; targets describe the widgets that need new state. */
enum class WidgetRefreshReason(
    val targets: Set<WidgetRefreshTarget>,
    val immediate: Boolean,
) {
    WALLPAPER_APPLIED(allRefreshTargets, immediate = false),
    WALLPAPER_COLORS_CHANGED(allRefreshTargets, immediate = false),
    POLAROID_PROCESS_INITIALIZATION(setOf(WidgetRefreshTarget.POLAROID), immediate = false),
    MUSIC_PROCESS_INITIALIZATION(setOf(WidgetRefreshTarget.MUSIC), immediate = false),
    PHOTO_PERMISSION_CHANGED(setOf(WidgetRefreshTarget.POLAROID), immediate = true),
    BLUETOOTH_PERMISSION_CHANGED(
        setOf(WidgetRefreshTarget.CAPSULE, WidgetRefreshTarget.MUSIC, WidgetRefreshTarget.NOW),
        immediate = true,
    ),
    EARBUD_STATUS_REFRESH(
        setOf(WidgetRefreshTarget.CAPSULE, WidgetRefreshTarget.MUSIC, WidgetRefreshTarget.NOW),
        immediate = true,
    ),
    EXPLICIT_REFRESH_ALL(allRefreshTargets, immediate = true),
}

internal fun applicationInitializationReasons(
    hasPolaroidWidget: Boolean,
    hasMusicWidget: Boolean,
): Set<WidgetRefreshReason> = buildSet {
    if (hasPolaroidWidget) add(WidgetRefreshReason.POLAROID_PROCESS_INITIALIZATION)
    if (hasMusicWidget) add(WidgetRefreshReason.MUSIC_PROCESS_INITIALIZATION)
}

data class WidgetRefreshBatch(
    val reasons: Set<WidgetRefreshReason>,
    val targets: Set<WidgetRefreshTarget>,
    val immediate: Boolean,
) {
    fun merge(reason: WidgetRefreshReason): WidgetRefreshBatch = WidgetRefreshBatch(
        reasons = reasons + reason,
        targets = targets + reason.targets,
        immediate = immediate || reason.immediate,
    )

    companion object {
        fun forReason(reason: WidgetRefreshReason): WidgetRefreshBatch = WidgetRefreshBatch(
            reasons = setOf(reason),
            targets = reason.targets,
            immediate = reason.immediate,
        )
    }
}

/** Synchronized request coalescing used by the process-local refresh actor. */
internal class WidgetRefreshBatchAccumulator {
    private var pending: PendingWidgetRefresh? = null

    @Synchronized
    fun add(
        reason: WidgetRefreshReason,
        traceSpan: M1Trace.Span?,
        completion: CompletableDeferred<WidgetRefreshExecutionResult> = CompletableDeferred(),
    ) {
        val current = pending
        pending = if (current == null) {
            PendingWidgetRefresh(
                WidgetRefreshBatch.forReason(reason),
                listOfNotNull(traceSpan),
                listOf(completion),
            )
        } else {
            PendingWidgetRefresh(
                batch = current.batch.merge(reason),
                traceSpans = current.traceSpans + listOfNotNull(traceSpan),
                completions = current.completions + completion,
            )
        }
    }

    @Synchronized
    fun take(): PendingWidgetRefresh? = pending.also { pending = null }

    @Synchronized
    fun hasPending(): Boolean = pending != null
}

internal data class PendingWidgetRefresh(
    val batch: WidgetRefreshBatch,
    val traceSpans: List<M1Trace.Span>,
    val completions: List<CompletableDeferred<WidgetRefreshExecutionResult>>,
)

internal data class WidgetRefreshExecutionResult(
    val failedTargets: Set<WidgetRefreshTarget> = emptySet(),
    val batchFailed: Boolean = false,
)

/** Executes target handlers in stable order while isolating individual provider failures. */
internal suspend fun executeRefreshTargets(
    batch: WidgetRefreshBatch,
    executeTarget: suspend (WidgetRefreshTarget) -> Unit,
    onFailure: (WidgetRefreshTarget, Exception) -> Unit,
): Set<WidgetRefreshTarget> {
    val failed = linkedSetOf<WidgetRefreshTarget>()
    for (target in WidgetRefreshTarget.entries) {
        if (target !in batch.targets) continue
        try {
            executeTarget(target)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            failed += target
            runCatching { onFailure(target, error) }
        }
    }
    return failed
}

/** Single-consumer actor that coalesces requests and keeps arrivals during execution for the next batch. */
internal class WidgetRefreshActor(
    scope: CoroutineScope,
    private val coalescingWindowMs: Long,
    private val nowMs: () -> Long = SystemClock::elapsedRealtime,
    private val processBatch: suspend (WidgetRefreshBatch) -> WidgetRefreshExecutionResult,
    private val onBatchFailure: (WidgetRefreshBatch, Exception) -> Unit,
) {
    private val signal = Channel<Unit>(Channel.CONFLATED)
    private val accumulator = WidgetRefreshBatchAccumulator()
    init {
        scope.launch { runActor() }
    }

    fun submit(
        reason: WidgetRefreshReason,
        traceSpan: M1Trace.Span? = null,
    ): Deferred<WidgetRefreshExecutionResult> {
        val completion = CompletableDeferred<WidgetRefreshExecutionResult>()
        accumulator.add(reason, traceSpan, completion)
        signal.trySend(Unit)
        return completion
    }

    private suspend fun runActor() {
        try {
            while (true) {
                signal.receive()
                var pending = accumulator.take() ?: continue
                var result = WidgetRefreshExecutionResult(batchFailed = true)
                try {
                    if (!pending.batch.immediate) {
                        val deadline = nowMs() + coalescingWindowMs
                        while (!pending.batch.immediate) {
                            val remainingMs = deadline - nowMs()
                            if (remainingMs <= 0L) break
                            val received = withTimeoutOrNull(remainingMs) {
                                signal.receive()
                                true
                            } ?: false
                            if (!received) break
                            pending = accumulator.take()?.let { next -> pending.merge(next) } ?: pending
                        }
                    }
                    pending = accumulator.take()?.let { next -> pending.merge(next) } ?: pending
                    result = processBatch(pending.batch)
                } catch (cancelled: CancellationException) {
                    pending.completions.forEach { it.cancel(cancelled) }
                    throw cancelled
                } catch (error: Exception) {
                    runCatching { onBatchFailure(pending.batch, error) }
                } finally {
                    pending.traceSpans.forEach(M1Trace::endAsync)
                    pending.completions.forEach { it.complete(result) }
                }
            }
        } finally {
            signal.close()
            val abandoned = accumulator.take()
            if (abandoned != null) {
                abandoned.traceSpans.forEach(M1Trace::endAsync)
                abandoned.completions.forEach {
                    it.completeExceptionally(CancellationException("Widget refresh actor stopped"))
                }
            }
        }
    }

    private fun PendingWidgetRefresh.merge(other: PendingWidgetRefresh): PendingWidgetRefresh {
        val mergedBatch = other.batch.reasons.fold(batch) { current, reason -> current.merge(reason) }
        return PendingWidgetRefresh(
            batch = mergedBatch,
            traceSpans = traceSpans + other.traceSpans,
            completions = completions + other.completions,
        )
    }
}
