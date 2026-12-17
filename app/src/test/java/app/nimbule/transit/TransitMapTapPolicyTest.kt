package app.nimbule.transit

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TransitMapTapPolicyTest {
    @Test
    fun visibleBusMarkerWinsWhenItOverlapsAStop() {
        assertThat(
            TransitMapTapPolicy.resolve(
                insideVisibleBusMarker = true,
                insideExpandedBusTarget = true,
                insideStopTarget = true,
                busAlreadySelected = false,
                stopCloserThanBus = true,
            ),
        ).isEqualTo(TransitMapTapPolicy.Target.BUS)
    }

    @Test
    fun selectedBusAllowsNearbyStopTapOutsideVisibleBusPill() {
        assertThat(
            TransitMapTapPolicy.resolve(
                insideVisibleBusMarker = false,
                insideExpandedBusTarget = true,
                insideStopTarget = true,
                busAlreadySelected = true,
                stopCloserThanBus = false,
            ),
        ).isEqualTo(TransitMapTapPolicy.Target.STOP)
    }

    @Test
    fun stopFirstChoosesCloserStopWithinExpandedBusTarget() {
        assertThat(
            TransitMapTapPolicy.resolve(
                insideVisibleBusMarker = false,
                insideExpandedBusTarget = true,
                insideStopTarget = true,
                busAlreadySelected = false,
                stopCloserThanBus = true,
            ),
        ).isEqualTo(TransitMapTapPolicy.Target.STOP)
    }

    @Test
    fun expandedBusTargetStillSelectsBusAwayFromStops() {
        assertThat(
            TransitMapTapPolicy.resolve(
                insideVisibleBusMarker = false,
                insideExpandedBusTarget = true,
                insideStopTarget = false,
                busAlreadySelected = false,
                stopCloserThanBus = false,
            ),
        ).isEqualTo(TransitMapTapPolicy.Target.BUS)
    }

    @Test
    fun inheritedTargetBehindConfidentlyMatchedLiveBusIsCleared() {
        assertThat(
            TransitMapTapPolicy.shouldClearInheritedTarget(
                liveMode = true,
                hasSelectedLiveBus = true,
                targetWasExplicitlyChosen = false,
                hasTarget = true,
                scheduleMatchIsConfident = true,
                targetIsDownstream = false,
            ),
        ).isTrue()
    }

    @Test
    fun explicitStopChoiceIsNotClearedWhenBehindSelectedBus() {
        assertThat(
            TransitMapTapPolicy.shouldClearInheritedTarget(
                liveMode = true,
                hasSelectedLiveBus = true,
                targetWasExplicitlyChosen = true,
                hasTarget = true,
                scheduleMatchIsConfident = true,
                targetIsDownstream = false,
            ),
        ).isFalse()
    }
}
