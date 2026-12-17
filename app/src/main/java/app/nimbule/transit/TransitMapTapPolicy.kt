package app.nimbule.transit

/** Resolves map taps while keeping visible bus markers easy to select. */
internal object TransitMapTapPolicy {
    enum class Target { BUS, STOP, NONE }

    data class BusCandidate<T>(
        val value: T,
        val distancePx: Float,
        val insideVisibleMarker: Boolean,
        val insideExpandedTarget: Boolean,
    )

    /** Prefer a marker actually under the finger, even if another bus is marginally nearer. */
    fun <T> chooseBusCandidate(candidates: List<BusCandidate<T>>): BusCandidate<T>? =
        candidates.filter(BusCandidate<T>::insideVisibleMarker).minByOrNull(BusCandidate<T>::distancePx)
            ?: candidates.filter(BusCandidate<T>::insideExpandedTarget).minByOrNull(BusCandidate<T>::distancePx)
            ?: candidates.minByOrNull(BusCandidate<T>::distancePx)

    fun resolve(
        insideVisibleBusMarker: Boolean,
        insideExpandedBusTarget: Boolean,
        insideStopTarget: Boolean,
        busAlreadySelected: Boolean,
        stopCloserThanBus: Boolean,
    ): Target = when {
        // The drawn bus pill is the clearest signal of a bus tap, even over a stop.
        insideVisibleBusMarker -> Target.BUS
        // Once a bus is selected, let nearby stop taps set its destination.
        busAlreadySelected && insideStopTarget -> Target.STOP
        // Before selection, favor the bus's enlarged target when the map is crowded.
        insideExpandedBusTarget -> Target.BUS
        // Outside bus hit areas, resolve overlapping stop targets by distance.
        insideStopTarget && stopCloserThanBus -> Target.STOP
        insideStopTarget -> Target.STOP
        else -> Target.NONE
    }

    fun shouldClearInheritedTarget(
        liveMode: Boolean,
        hasSelectedLiveBus: Boolean,
        targetWasExplicitlyChosen: Boolean,
        hasTarget: Boolean,
        scheduleMatchIsConfident: Boolean,
        targetIsDownstream: Boolean,
    ): Boolean = liveMode && hasSelectedLiveBus && !targetWasExplicitlyChosen && hasTarget &&
        scheduleMatchIsConfident && !targetIsDownstream
}
