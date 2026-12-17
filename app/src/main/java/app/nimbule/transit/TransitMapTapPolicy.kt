package app.nimbule.transit

/** Resolves map taps while keeping visible bus markers easy to select. */
internal object TransitMapTapPolicy {
    enum class Target { BUS, STOP, NONE }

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
        // Before a bus is selected, choose the closest map object when targets overlap.
        insideStopTarget && stopCloserThanBus -> Target.STOP
        insideExpandedBusTarget -> Target.BUS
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
