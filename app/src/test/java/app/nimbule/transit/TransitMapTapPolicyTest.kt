package app.nimbule.transit

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TransitMapTapPolicyTest {
    @Test
    fun visibleBusMarkerWinsWhenAnotherBusIsMarginallyCloser() {
        val visible = TransitMapTapPolicy.BusCandidate(
            value = "bus-under-finger",
            distancePx = 18f,
            insideVisibleMarker = true,
            insideExpandedTarget = true,
        )
        val closerButNotVisible = TransitMapTapPolicy.BusCandidate(
            value = "nearby-bus",
            distancePx = 5f,
            insideVisibleMarker = false,
            insideExpandedTarget = true,
        )

        assertThat(TransitMapTapPolicy.chooseBusCandidate(listOf(closerButNotVisible, visible))?.value)
            .isEqualTo("bus-under-finger")
    }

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
    fun busHitAreaWinsOverCloserStopBeforeAnyBusIsSelected() {
        assertThat(
            TransitMapTapPolicy.resolve(
                insideVisibleBusMarker = false,
                insideExpandedBusTarget = true,
                insideStopTarget = true,
                busAlreadySelected = false,
                stopCloserThanBus = true,
            ),
        ).isEqualTo(TransitMapTapPolicy.Target.BUS)
    }

    @Test
    fun stopCanBeSelectedOutsideBusHitAreaBeforeBusSelection() {
        assertThat(
            TransitMapTapPolicy.resolve(
                insideVisibleBusMarker = false,
                insideExpandedBusTarget = false,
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
