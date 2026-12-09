package app.nimbule.metro

import app.nimbule.metro.engine.MetroCalendar
import app.nimbule.metro.engine.MetroException
import app.nimbule.metro.engine.MetroJourney
import app.nimbule.metro.engine.MetroFrequency
import app.nimbule.metro.engine.MetroStopTime
import app.nimbule.metro.engine.MetroScheduleResolver
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MetroScheduleResolverTest {
    private val monday = LocalDate.of(2026, 12, 7)
    private val calendar = MetroCalendar("weekday", setOf(DayOfWeek.MONDAY),
        LocalDate.of(2026, 12, 4), LocalDate.of(2027, 12, 4))
    private val journey = MetroJourney("purple", "Purple", "towards North", "weekday", "trip-1", listOf(
        MetroStopTime("A", "Alpha", 6 * 3600, 6 * 3600 + 60, 18.0, 73.0),
        MetroStopTime("B", "Beta", 6 * 3600 + 180, 6 * 3600 + 240, 18.1, 73.1),
        MetroStopTime("C", "Gamma", 6 * 3600 + 420, 6 * 3600 + 420, 18.2, 73.2),
    ))

    @Test fun resolvesDwellAtStationAndNextStationEta() {
        val result = MetroScheduleResolver.resolve(LocalDateTime.of(monday, java.time.LocalTime.of(6, 3)), listOf(calendar), emptyList(), listOf(journey))
        assertEquals(1, result.size)
        assertEquals("B", result.single().currentStopId)
        assertEquals("C", result.single().nextStopId)
        assertEquals(240, result.single().etaSeconds)
    }

    @Test fun calendarExceptionCanRemoveService() {
        val exceptions = listOf(MetroException("weekday", monday, 2))
        val result = MetroScheduleResolver.resolve(LocalDateTime.of(monday, java.time.LocalTime.of(6, 1)), listOf(calendar), exceptions, listOf(journey))
        assertEquals(0, result.size)
    }

    @Test fun afterMidnightGtfsTimeBelongsToPreviousServiceDate() {
        val late = journey.copy(tripId = "late", stops = journey.stops.map { it.copy(arrivalSeconds = it.arrivalSeconds + 18 * 3600, departureSeconds = it.departureSeconds + 18 * 3600) })
        val result = MetroScheduleResolver.resolve(LocalDateTime.of(monday.plusDays(1), java.time.LocalTime.of(0, 3)), listOf(calendar), emptyList(), listOf(late))
        assertEquals(1, result.size)
        assertEquals("B", result.single().currentStopId)
    }

    @Test fun excludesNonServiceDayAndFinishedJourney() {
        val sunday = LocalDateTime.of(monday.plusDays(6), java.time.LocalTime.of(6, 1))
        assertNull(MetroScheduleResolver.resolve(sunday, listOf(calendar), emptyList(), listOf(journey)).firstOrNull())
        val ended = LocalDateTime.of(monday, java.time.LocalTime.of(7, 0))
        assertNull(MetroScheduleResolver.resolve(ended, listOf(calendar), emptyList(), listOf(journey)).firstOrNull())
    }

    @Test fun frequencyRunsAreExpandedAsApproximateInstances() {
        val pink = journey.copy(routeId = "pink", lineName = "Pink", tripId = "freq",
            frequencies = listOf(MetroFrequency(6 * 3600, 6 * 3600 + 5 * 60, 120, exactTimes = false)))
        val result = MetroScheduleResolver.resolve(LocalDateTime.of(monday, java.time.LocalTime.of(6, 3)), listOf(calendar), emptyList(), listOf(pink))
        assertEquals(2, result.size)
        assertEquals(true, result.all { it.approximate })
        assertEquals("B", result.first().currentStopId)
    }

    @Test fun preparedIndexPreservesScheduledPositionsAndServiceExceptions() {
        val exceptions = listOf(MetroException("weekday", monday.plusDays(1), 2))
        val index = MetroScheduleResolver.prepare(listOf(calendar), exceptions, listOf(journey))
        val activeTime = LocalDateTime.of(monday, java.time.LocalTime.of(6, 3))
        val removedTime = LocalDateTime.of(monday.plusDays(1), java.time.LocalTime.of(6, 3))

        assertEquals(MetroScheduleResolver.resolve(activeTime, listOf(calendar), exceptions, listOf(journey)),
            MetroScheduleResolver.resolve(activeTime, index))
        assertEquals(0, MetroScheduleResolver.resolve(removedTime, index).size)
    }

    @Test fun frequencyArithmeticOnlyReturnsTripsWhoseJourneyIntervalIsActive() {
        val longFrequency = journey.copy(
            tripId = "long-frequency",
            frequencies = listOf(MetroFrequency(6 * 3_600, 18 * 3_600, 60, exactTimes = true)),
        )
        val now = LocalDateTime.of(monday, java.time.LocalTime.of(12, 0))
        val result = MetroScheduleResolver.resolve(now, listOf(calendar), emptyList(), listOf(longFrequency))

        // The template runs six minutes from its first departure with one-minute headways: at most seven
        // departures can be active at once, regardless of the twelve-hour frequency window.
        assertEquals(7, result.size)
        assertEquals(true, result.none { it.approximate })
    }

    @Test fun terminalArrivalKeepsMarkerAtLastStation() {
        val now = LocalDateTime.of(monday, java.time.LocalTime.of(6, 7))
        val result = MetroScheduleResolver.resolve(now, listOf(calendar), emptyList(), listOf(journey))
        assertEquals("C", result.single().currentStopId)
        assertNull(result.single().nextStopId)
        assertEquals(18.2, result.single().latitude, 0.00001)
    }

    @Test fun nextDepartureFindsNextServiceAndPreviousDayOvernightStart() {
        val tuesdayCalendar = calendar.copy(weekdays = setOf(DayOfWeek.TUESDAY))
        val beforeStart = LocalDateTime.of(monday.plusDays(1), java.time.LocalTime.of(5, 59))
        assertEquals(120_000L, MetroScheduleResolver.millisUntilNextDeparture(beforeStart, listOf(tuesdayCalendar), emptyList(), listOf(journey)))

        val overnight = journey.copy(stops = journey.stops.map {
            it.copy(arrivalSeconds = it.arrivalSeconds + 18 * 3_600 + 5 * 60, departureSeconds = it.departureSeconds + 18 * 3_600 + 5 * 60)
        })
        val justBefore = LocalDateTime.of(monday.plusDays(1), java.time.LocalTime.of(0, 4))
        assertEquals(120_000L, MetroScheduleResolver.millisUntilNextDeparture(justBefore, listOf(calendar), emptyList(), listOf(overnight)))
    }

    @Test fun nextDepartureHonorsServiceRemovalExceptions() {
        val now = LocalDateTime.of(monday, java.time.LocalTime.of(5, 59))
        val removed = listOf(MetroException("weekday", monday, 2))
        assertEquals(
            7 * 24 * 60 * 60 * 1_000L + 120_000L,
            MetroScheduleResolver.millisUntilNextDeparture(now, listOf(calendar), removed, listOf(journey)),
        )
    }

    @Test fun nextFrequencyDepartureUsesHeadwayAndExclusiveEnd() {
        val frequencyJourney = journey.copy(
            frequencies = listOf(MetroFrequency(6 * 3_600, 6 * 3_600 + 5 * 60, 120, exactTimes = false)),
        )
        val betweenDepartures = LocalDateTime.of(monday, java.time.LocalTime.of(6, 2, 30))
        assertEquals(90_000L, MetroScheduleResolver.millisUntilNextDeparture(betweenDepartures, listOf(calendar), emptyList(), listOf(frequencyJourney)))

        val atLastDeparture = LocalDateTime.of(monday, java.time.LocalTime.of(6, 4))
        assertNull(MetroScheduleResolver.millisUntilNextDeparture(atLastDeparture, listOf(calendar.copy(endDate = monday)), emptyList(), listOf(frequencyJourney)))
    }
}
