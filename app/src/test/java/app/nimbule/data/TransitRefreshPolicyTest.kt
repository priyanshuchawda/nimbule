package app.nimbule.data

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.Assert.assertThrows
import kotlinx.coroutines.CancellationException

class TransitRefreshPolicyTest {
    @Test fun usesFiveSecondOfflineAndThirtySecondLiveDefaults() {
        assertThat(TransitRefreshPolicy.offlineIntervalMs(false)).isEqualTo(5_000L)
        assertThat(TransitRefreshPolicy.liveIntervalMs(false)).isEqualTo(30_000L)
    }

    @Test fun batterySaverSlowsOptionalVisibleRefreshes() {
        assertThat(TransitRefreshPolicy.offlineIntervalMs(true)).isEqualTo(15_000L)
        assertThat(TransitRefreshPolicy.liveIntervalMs(true)).isEqualTo(60_000L)
    }

    @Test fun liveFailuresBackOffExponentiallyAndRespectJitterCap() {
        assertThat(TransitRefreshPolicy.liveRetryDelayMs(1, false, 1.0)).isEqualTo(30_000L)
        assertThat(TransitRefreshPolicy.liveRetryDelayMs(2, false, 1.0)).isEqualTo(60_000L)
        assertThat(TransitRefreshPolicy.liveRetryDelayMs(3, false, 1.0)).isEqualTo(120_000L)
        assertThat(TransitRefreshPolicy.liveRetryDelayMs(20, false, 1.2)).isAtMost(TransitRefreshPolicy.LIVE_RETRY_MAX_MS)
        assertThat(TransitRefreshPolicy.liveRetryDelayMs(2, false, 0.8)).isEqualTo(48_000L)
    }

    @Test fun noVehicleWaitWakesAtDepartureOrSafetyBound() {
        assertThat(TransitRefreshPolicy.idleDelayMs(90_000L, false)).isEqualTo(90_000L)
        assertThat(TransitRefreshPolicy.idleDelayMs(20 * 60_000L, false)).isEqualTo(15 * 60_000L)
        assertThat(TransitRefreshPolicy.idleDelayMs(null, true)).isEqualTo(15 * 60_000L)
    }

    @Test fun detailTimerTargetsMinuteAndStaleBoundariesInsteadOfEverySecond() {
        assertThat(TransitRefreshPolicy.detailTextDelayMs(1_000L, 1_000L, 120L)).isEqualTo(60_000L)
        assertThat(TransitRefreshPolicy.detailTextDelayMs(1_120L, 1_000L, 120L)).isEqualTo(1_000L)
        assertThat(TransitRefreshPolicy.detailTextDelayMs(1_121L, 1_000L, 120L)).isEqualTo(59_000L)
    }

    @Test fun cancelledTransitWorkPropagatesInsteadOfBecomingFallback() {
        val cancellation = CancellationException("screen stopped")
        assertThat(assertThrows(CancellationException::class.java) {
            TransitRefreshPolicy.propagateCancellation(cancellation)
        }).isSameInstanceAs(cancellation)
        TransitRefreshPolicy.propagateCancellation(IllegalStateException("ordinary error"))
    }

    @Test fun newerTransitRequestInvalidatesAnOlderResult() {
        val gate = TransitRequestGate()
        val oldRequest = gate.begin()
        val currentRequest = gate.begin()
        assertThat(gate.isCurrent(oldRequest)).isFalse()
        assertThat(gate.isCurrent(currentRequest)).isTrue()
    }

    @Test fun liveStatusUsesVehicleFixAgeAndReportsFailedRefreshWithCachedPositions() {
        assertThat(
            classifyLivePositionState(true, 9_880L, 9_999L, false, false, 10_000L),
        ).isEqualTo(LivePositionState.LIVE)
        assertThat(
            classifyLivePositionState(true, 9_700L, 9_999L, false, false, 10_000L),
        ).isEqualTo(LivePositionState.STALE)
        assertThat(
            classifyLivePositionState(true, 9_880L, 9_999L, false, true, 10_000L),
        ).isEqualTo(LivePositionState.REFRESH_FAILED)
        assertThat(
            classifyLivePositionState(true, null, null, false, true, 10_000L),
        ).isEqualTo(LivePositionState.UNAVAILABLE)
        assertThat(
            classifyLivePositionState(true, null, 9_999L, false, false, 10_000L),
        ).isEqualTo(LivePositionState.NO_POSITIONS)
    }
}
