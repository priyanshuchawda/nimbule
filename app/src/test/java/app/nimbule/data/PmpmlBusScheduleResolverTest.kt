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

    private fun localEpochMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli()
}
