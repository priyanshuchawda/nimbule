package app.nimbule.data

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class PmpmlBusScheduleResolverTest {
    private val track = PmpmlBusTrack.create(
        listOf(PmpmlMapPoint(18.0, 73.0), PmpmlMapPoint(18.0, 73.01)),
    )!!
    private val stopDistance = track.lengthMeters / 2
    private val schedule = PmpmlDirectionSchedule(
        routeNumber = "165",
        routeId = "247",
        direction = "Vadgaon Sheri to Ma.Na.Pa",
        stops = listOf(
            PmpmlScheduledStop("Start", 0.0),
            PmpmlScheduledStop("Middle", stopDistance),
            PmpmlScheduledStop("Terminal", track.lengthMeters),
        ),
        journeys = listOf(PmpmlScheduledJourney("trip-01", listOf(10 * 3_600, 10 * 3_600 + 120, 10 * 3_600 + 240))),
    )

    @Test
    fun interpolatesAlongRouteAndReportsNextScheduledStopAndEta() {
        val now = localEpochMillis(2026, 12, 8, 10, 1)

        val result = PmpmlBusScheduleResolver.resolve(now, listOf(schedule), mapOf("247" to track))

        assertThat(result).hasSize(1)
        assertThat(result.single().latitude).isWithin(0.00001).of(18.0)
        assertThat(result.single().longitude).isWithin(0.0001).of(73.0025)
        assertThat(result.single().nextStopName).isEqualTo("Middle")
        assertThat(result.single().etaSeconds).isEqualTo(60L)
    }

    @Test
    fun exactStationTimeStartsTheFollowingLeg() {
        val now = localEpochMillis(2026, 12, 8, 10, 2)

        val result = PmpmlBusScheduleResolver.resolve(now, listOf(schedule), mapOf("247" to track)).single()

        assertThat(result.longitude).isWithin(0.0001).of(73.005)
        assertThat(result.nextStopName).isEqualTo("Terminal")
        assertThat(result.etaSeconds).isEqualTo(120L)
    }

    @Test
    fun offlineEstimateRetainsItsScheduledTripIdentityForSelectedJourneyDetails() {
        val prepared = PmpmlOfflineBusEstimator.prepare(
            listOf(PmpmlMapRoute("247", "165", "Down", "Route 165", trackPath(), emptyList())),
            listOf(schedule),
        )

        val selected = PmpmlOfflineBusEstimator.estimate(prepared, localEpochMillis(2026, 12, 8, 10, 1))

        assertThat(selected).hasSize(1)
        assertThat(selected.single().tripId).isEqualTo("trip-01")
        assertThat(selected.single().isEstimated).isTrue()
    }

    @Test
    fun keepsJourneysThatCrossMidnightFromThePreviousServiceDate() {
        val overnight = schedule.copy(
            journeys = listOf(PmpmlScheduledJourney("overnight", listOf(23 * 3_600 + 58 * 60, 24 * 3_600 + 2 * 60, 24 * 3_600 + 4 * 60))),
        )
        val now = localEpochMillis(2026, 12, 9, 0, 0)

        val result = PmpmlBusScheduleResolver.resolve(now, listOf(overnight), mapOf("247" to track)).single()

        assertThat(result.serviceDate).isEqualTo(LocalDate.of(2026, 12, 8))
        assertThat(result.tripId).isEqualTo("overnight")
        assertThat(result.longitude).isWithin(0.0001).of(73.0025)
    }

    @Test
    fun returnsNoVehicleOutsideScheduledJourneyWindow() {
        val now = localEpochMillis(2026, 12, 8, 10, 5)

        assertThat(PmpmlBusScheduleResolver.resolve(now, listOf(schedule), mapOf("247" to track))).isEmpty()
    }

    @Test
    fun preparedResolverMatchesReferenceAcrossTripAndStopBoundaries() {
        val prepared = PmpmlOfflineBusEstimator.prepare(
            listOf(PmpmlMapRoute("247", "165", "Down", "Route 165", trackPath(), emptyList())),
            listOf(schedule),
        )
        val nowTimes = listOf(9 * 3_600 + 59 * 60, 10 * 3_600, 10 * 3_600 + 1,
            10 * 3_600 + 120, 10 * 3_600 + 121, 10 * 3_600 + 240, 10 * 3_600 + 241)

        nowTimes.forEach { seconds ->
            val now = localEpochMillis(2026, 12, 8, 0, 0) + seconds * 1_000L
            val reference = PmpmlBusScheduleResolver.resolve(now, listOf(schedule), mapOf("247" to track))
            val optimized = PmpmlBusScheduleResolver.resolvePrepared(now, prepared.tripIndex)
            assertThat(optimized).isEqualTo(reference)
        }
    }

    @Test
    fun preparedTripIndexHandlesOverlappingAndOvernightTrips() {
        val trips = listOf(
            schedule.copy(journeys = listOf(PmpmlScheduledJourney("late", listOf(10 * 3_600 + 30, 10 * 3_600 + 150, 10 * 3_600 + 270)))),
            schedule.copy(journeys = listOf(PmpmlScheduledJourney("early", listOf(10 * 3_600, 10 * 3_600 + 120, 10 * 3_600 + 240)))),
            schedule.copy(journeys = listOf(PmpmlScheduledJourney("overnight", listOf(23 * 3_600 + 58 * 60, 24 * 3_600 + 2 * 60, 24 * 3_600 + 4 * 60)))),
        )
        val prepared = PmpmlOfflineBusEstimator.prepare(
            listOf(PmpmlMapRoute("247", "165", "Down", "Route 165", trackPath(), emptyList())), trips,
        )
        val testTimes = listOf(
            localEpochMillis(2026, 12, 8, 10, 1),
            localEpochMillis(2026, 12, 8, 10, 1),
            localEpochMillis(2026, 12, 9, 0, 0),
        )
        testTimes.forEach { now ->
            val reference = PmpmlBusScheduleResolver.resolve(now, trips, mapOf("247" to track))
            val optimized = PmpmlBusScheduleResolver.resolvePrepared(now, prepared.tripIndex)
            assertThat(optimized).isEqualTo(reference)
        }
    }

    @Test
    fun preparedTrackCacheRebuildsWhenRoutePathChanges() {
        val firstPath = trackPath()
        val secondPath = listOf(PmpmlMapPoint(18.01, 73.0), PmpmlMapPoint(18.01, 73.01))
        val firstPrepared = PmpmlOfflineBusEstimator.prepare(
            listOf(PmpmlMapRoute("cache-test", "165", "Down", "Route 165", firstPath, emptyList())),
            listOf(schedule.copy(routeId = "cache-test")),
        )
        val secondPrepared = PmpmlOfflineBusEstimator.prepare(
            listOf(PmpmlMapRoute("cache-test", "165", "Down", "Route 165", secondPath, emptyList())),
            listOf(schedule.copy(routeId = "cache-test")),
        )
        val now = localEpochMillis(2026, 12, 8, 10, 1)

        assertThat(PmpmlBusScheduleResolver.resolvePrepared(now, firstPrepared.tripIndex).single().latitude)
            .isWithin(0.00001).of(18.0)
        assertThat(PmpmlBusScheduleResolver.resolvePrepared(now, secondPrepared.tripIndex).single().latitude)
            .isWithin(0.00001).of(18.01)
    }

    private fun trackPath() = listOf(PmpmlMapPoint(18.0, 73.0), PmpmlMapPoint(18.0, 73.01))

    @Test
    fun nextDepartureDelayHandlesDailyAndAfterMidnightTrips() {
        val early = schedule.copy(journeys = listOf(PmpmlScheduledJourney("early", listOf(4 * 60, 5 * 60, 6 * 60))))
        val beforeMidnight = localEpochMillis(2026, 12, 8, 23, 59)
        assertThat(PmpmlBusScheduleResolver.millisUntilNextDeparture(beforeMidnight, listOf(early), setOf("247")))
            .isEqualTo(5 * 60_000L)

        val afterMidnightTrip = schedule.copy(
            journeys = listOf(PmpmlScheduledJourney("overnight-start", listOf(24 * 3_600 + 5 * 60, 24 * 3_600 + 6 * 60, 24 * 3_600 + 7 * 60))),
        )
        val justBeforeDeparture = localEpochMillis(2026, 12, 9, 0, 4)
        assertThat(PmpmlBusScheduleResolver.millisUntilNextDeparture(justBeforeDeparture, listOf(afterMidnightTrip), setOf("247")))
            .isEqualTo(60_000L)
    }

    @Test
    fun nextDepartureIgnoresRoutesOutsideCurrentFilter() {
        assertThat(PmpmlBusScheduleResolver.millisUntilNextDeparture(
            localEpochMillis(2026, 12, 8, 9, 0), listOf(schedule), setOf("116"),
        )).isNull()
    }

    @Test
    fun matchesLiveFixToLocalJourneyAndSeparatesGpsTimeFromScheduleDelay() {
        val bus = PmpmlLiveBus(
            entityKey = "vehicle-1", routeId = "247", routeNumber = "165",
            latitude = 18.0, longitude = 73.0025, bearingDegrees = 90f,
            fixEpochSeconds = localEpochMillis(2026, 12, 8, 10, 1) / 1_000,
            nextStopId = null, nextStopArrivalEpochSeconds = null, currentStatus = "IN_TRANSIT",
            vehicleId = "fleet-1", tripId = "feed-trip-unknown",
        )
        val route = PmpmlMapRoute("247", "165", "Down", "Route 165", listOf(PmpmlMapPoint(18.0, 73.0), PmpmlMapPoint(18.0, 73.01)), emptyList())

        val match = PmpmlLiveScheduleMatcher.match(bus, route, listOf(schedule), bus.fixEpochSeconds)

        assertThat(match.confidence).isEqualTo(PmpmlMatchConfidence.HIGH)
        assertThat(match.tripId).isEqualTo("trip-01")
        assertThat(match.nextStop).isEqualTo("Middle")
        assertThat(match.scheduledArrivalEpochSeconds).isEqualTo(bus.fixEpochSeconds + 60)
        assertThat(match.estimatedArrivalEpochSeconds).isEqualTo(match.scheduledArrivalEpochSeconds)
        assertThat(match.delaySeconds).isEqualTo(0)
        assertThat(match.distanceToNextStopMeters).isGreaterThan(0)
    }

    @Test
    fun hidesScheduleEstimateWhenMultipleJourneysAreEquallyPlausible() {
        val overlapping = schedule.copy(journeys = listOf(
            schedule.journeys.single(),
            PmpmlScheduledJourney("trip-02", listOf(10 * 3_600, 10 * 3_600 + 120, 10 * 3_600 + 240)),
        ))
        val bus = PmpmlLiveBus(
            entityKey = "vehicle-1", routeId = "247", routeNumber = "165",
            latitude = 18.0, longitude = 73.0025, bearingDegrees = 90f,
            fixEpochSeconds = localEpochMillis(2026, 12, 8, 10, 1) / 1_000,
            nextStopId = null, nextStopArrivalEpochSeconds = null, currentStatus = null,
        )
        val route = PmpmlMapRoute("247", "165", "Down", "Route 165", listOf(PmpmlMapPoint(18.0, 73.0), PmpmlMapPoint(18.0, 73.01)), emptyList())

        val match = PmpmlLiveScheduleMatcher.match(bus, route, listOf(overlapping), bus.fixEpochSeconds)

        assertThat(match.confidence).isEqualTo(PmpmlMatchConfidence.NONE)
        assertThat(match.estimatedArrivalEpochSeconds).isNull()
    }

    @Test
    fun infersLiveHeadingFromNearestRouteSegmentWhenFeedHeadingIsMissing() {
        val bus = PmpmlLiveBus(
            entityKey = "vehicle-1", routeId = "247", routeNumber = "165",
            latitude = 18.0, longitude = 73.005, bearingDegrees = null,
            fixEpochSeconds = 1_800_000_000L,
            nextStopId = null, nextStopArrivalEpochSeconds = null, currentStatus = null,
        )
        val route = PmpmlMapRoute(
            "247", "165", "Down", "Route 165",
            listOf(PmpmlMapPoint(18.0, 73.0), PmpmlMapPoint(18.0, 73.01)), emptyList(),
        )

        val bearing = PmpmlLiveScheduleMatcher.bearingAlongRoute(bus, route)

        assertThat(bearing).isNotNull()
        assertThat(bearing!!).isWithin(0.1f).of(90f)
    }

    @Test
    fun resolvesOnlyDownstreamTargetStopsAndKeepsDelayAdjustedArrival() {
        val match = PmpmlLiveScheduleMatch(
            direction = "Down",
            tripId = "trip-01",
            previousStop = "Start",
            nextStop = "Middle",
            scheduledArrivalEpochSeconds = 1_800_000_120L,
            estimatedArrivalEpochSeconds = 1_800_000_420L,
            tripDepartureEpochSeconds = 1_800_000_000L,
            scheduledDepartureEpochSeconds = 1_800_000_000L,
            delaySeconds = 300,
            distanceToNextStopMeters = 500,
            upcomingStops = listOf(
                PmpmlMatchedStop("Middle", 1_800_000_120L, 1_800_000_420L),
                PmpmlMatchedStop("Terminal", 1_800_000_240L, 1_800_000_540L),
            ),
            confidence = PmpmlMatchConfidence.HIGH,
        )

        val selected = PmpmlLiveScheduleMatcher.predictionForStop(match, " terminal ")

        assertThat(selected?.name).isEqualTo("Terminal")
        assertThat(selected?.scheduledEpochSeconds).isEqualTo(1_800_000_240L)
        assertThat(selected?.estimatedEpochSeconds).isEqualTo(1_800_000_540L)
        assertThat(PmpmlLiveScheduleMatcher.predictionForStop(match, "Start")).isNull()
        assertThat(PmpmlLiveScheduleMatcher.predictionForStop(match.copy(confidence = PmpmlMatchConfidence.NONE), "Terminal")).isNull()
        assertThat(PmpmlLiveScheduleMatcher.predictionForStop(
            match.copy(upcomingStops = match.upcomingStops + match.upcomingStops.last()), "Terminal",
        )).isNull()
    }

    private fun localEpochMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli()
}
