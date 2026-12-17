package app.nimbule.metro

import app.nimbule.metro.engine.MetroDepartureSelectionMatcher
import app.nimbule.metro.engine.MetroJourney
import app.nimbule.metro.engine.MetroJourneyPosition
import app.nimbule.metro.engine.MetroStopTime
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MetroDepartureSelectionMatcherTest {
    private val date = LocalDate.of(2026, 12, 7)
    private val stop = MetroStopTime("start", "Start", 0, 0, 18.0, 73.0)
    private val boarding = MetroStopTime("district", "District Court", 100, 120, 18.1, 73.1)

    @Test
    fun destinationDisambiguatesMatchingBoardingDepartureAcrossDirections() {
        val positions = listOf(
            position("outbound", "Ramwadi Metro Station"),
            position("inbound", "Vanaz"),
        )

        val selected = MetroDepartureSelectionMatcher.findPosition(
            positions, "District Court", "Ramwadi", 120, date.toEpochDay(),
        )

        assertEquals("outbound", selected?.journey?.tripId)
    }

    @Test
    fun ambiguousDirectionDoesNotGuess() {
        val positions = listOf(position("outbound", "Ramwadi"), position("inbound", "Vanaz"))

        assertNull(MetroDepartureSelectionMatcher.findPosition(
            positions, "District Court", "", 120, date.toEpochDay(),
        ))
    }

    private fun position(id: String, destination: String): MetroJourneyPosition {
        val journey = MetroJourney(
            "line", "Line", destination, "service", id,
            listOf(stop, boarding, MetroStopTime("end", destination, 200, 200, 18.2, 73.2)),
        )
        return MetroJourneyPosition(journey, date, "district", "end", 18.1, 73.1, .5, 80, isDwelling = false)
    }
}
