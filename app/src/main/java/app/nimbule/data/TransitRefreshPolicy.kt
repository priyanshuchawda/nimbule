package app.nimbule.data

import kotlin.math.roundToLong
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException

/** Visible-screen-only cadence for transit work. It does not schedule background work. */
object TransitRefreshPolicy {
    const val OFFLINE_INTERVAL_MS = 5_000L
    const val OFFLINE_BATTERY_SAVER_INTERVAL_MS = 15_000L
    const val LIVE_INTERVAL_MS = 30_000L
    const val LIVE_BATTERY_SAVER_INTERVAL_MS = 60_000L
    const val LIVE_RETRY_MAX_MS = 5 * 60_000L
    const val IDLE_FALLBACK_MS = 5 * 60_000L
    const val BATTERY_SAVER_IDLE_FALLBACK_MS = 15 * 60_000L
    private const val MAX_IDLE_CHECK_MS = 15 * 60_000L
    private const val BATTERY_SAVER_MAX_IDLE_CHECK_MS = 30 * 60_000L

    fun offlineIntervalMs(batterySaver: Boolean): Long =
        if (batterySaver) OFFLINE_BATTERY_SAVER_INTERVAL_MS else OFFLINE_INTERVAL_MS

    fun liveIntervalMs(batterySaver: Boolean): Long =
        if (batterySaver) LIVE_BATTERY_SAVER_INTERVAL_MS else LIVE_INTERVAL_MS

    /** Exponential retry with caller-provided jitter factor for deterministic tests. */
    fun liveRetryDelayMs(failureCount: Int, batterySaver: Boolean, jitterFactor: Double): Long {
        if (failureCount <= 0) return liveIntervalMs(batterySaver)
        val exponent = (failureCount - 1).coerceAtMost(20)
        val base = (liveIntervalMs(batterySaver) * (1L shl exponent))
            .coerceAtMost(LIVE_RETRY_MAX_MS)
        return (base * jitterFactor.coerceIn(0.8, 1.2)).roundToLong()
            .coerceIn(1L, LIVE_RETRY_MAX_MS)
    }

    /** Sleep until the next known departure, with a periodic clock/calendar safety check. */
    fun idleDelayMs(untilNextDepartureMs: Long?, batterySaver: Boolean): Long {
        val fallback = if (batterySaver) BATTERY_SAVER_IDLE_FALLBACK_MS else IDLE_FALLBACK_MS
        val cap = if (batterySaver) BATTERY_SAVER_MAX_IDLE_CHECK_MS else MAX_IDLE_CHECK_MS
        return (untilNextDepartureMs?.coerceAtLeast(1L) ?: fallback).coerceAtMost(cap)
    }

    /** Refresh only visible detail text when its age label or stale state can change. */
    fun detailTextDelayMs(nowEpochSeconds: Long, fixEpochSeconds: Long, staleAfterSeconds: Long): Long {
        val age = (nowEpochSeconds - fixEpochSeconds).coerceAtLeast(0L)
        val nextAgeMinute = 60L - (age % 60L)
        val untilStale = (staleAfterSeconds + 1L - age).takeIf { it > 0L } ?: Long.MAX_VALUE
        return minOf(nextAgeMinute, untilStale).coerceAtLeast(1L) * 1_000L
    }

    fun propagateCancellation(failure: Throwable) {
        if (failure is CancellationException) throw failure
    }
}

enum class LivePositionState { OFFLINE, CONNECTING, UNAVAILABLE, NO_POSITIONS, REFRESH_FAILED, LIVE, STALE }

/** Classifies GPS by vehicle-fix time, never by the time the app fetched the response. */
fun classifyLivePositionState(
    liveEnabled: Boolean,
    newestFixEpochSeconds: Long?,
    lastSuccessfulFetchEpochSeconds: Long?,
    loading: Boolean,
    refreshFailed: Boolean,
    nowEpochSeconds: Long,
    staleAfterSeconds: Long = 120L,
): LivePositionState = when {
    !liveEnabled -> LivePositionState.OFFLINE
    refreshFailed -> if (newestFixEpochSeconds == null) LivePositionState.UNAVAILABLE else LivePositionState.REFRESH_FAILED
    newestFixEpochSeconds == null && loading -> LivePositionState.CONNECTING
    newestFixEpochSeconds == null && lastSuccessfulFetchEpochSeconds != null -> LivePositionState.NO_POSITIONS
    newestFixEpochSeconds == null -> LivePositionState.CONNECTING
    nowEpochSeconds - newestFixEpochSeconds > staleAfterSeconds -> LivePositionState.STALE
    else -> LivePositionState.LIVE
}

/** Guards UI publication when a route/mode effect has been replaced by a newer request. */
class TransitRequestGate {
    private val generation = AtomicLong()

    fun begin(): Long = generation.incrementAndGet()
    fun isCurrent(requestGeneration: Long): Boolean = generation.get() == requestGeneration
}
