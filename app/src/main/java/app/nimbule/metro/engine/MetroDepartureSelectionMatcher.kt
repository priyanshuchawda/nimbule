package app.nimbule.metro.engine

/** Resolves a departure row to its active journey without guessing between opposite directions. */
object MetroDepartureSelectionMatcher {
    fun findPosition(
        positions: List<MetroJourneyPosition>,
        boardingStation: String,
        destination: String,
        departureSeconds: Int,
        serviceDateEpochDay: Long,
    ): MetroJourneyPosition? {
        val boardingKey = normalizeStation(boardingStation)
        val destinationKey = normalizeStation(destination)
        if (boardingKey.isEmpty()) return null
        return positions.asSequence()
            .filter { it.serviceDate.toEpochDay() == serviceDateEpochDay }
            .filter { position ->
                position.journey.stops.any { stop ->
                    normalizeStation(stop.stopName) == boardingKey && stop.departureSeconds == departureSeconds
                }
            }
            .filter { position ->
                destinationKey.isEmpty() || normalizeStation(position.journey.stops.lastOrNull()?.stopName.orEmpty()) == destinationKey
            }
            .distinctBy { it.journey.routeId to it.journey.tripId }
            .singleOrNull()
    }

    private fun normalizeStation(value: String): String {
        val normalized = value.lowercase().replace(Regex("[^a-z0-9]"), "").removeSuffix("metrostation")
        return when {
            normalized.contains("dengle") || normalized.contains("manapa") -> "districtcourt"
            else -> normalized
        }
    }
}
