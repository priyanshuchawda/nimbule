package app.nimbule.data

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ScheduledBusTripMatcherTest {
    private val schedules = listOf(
        PmpmlDirectionSchedule(
            routeNumber = "165",
            routeId = "247",
            direction = "Vadgaon Sheri to Ma.Na.Pa",
            stops = listOf(PmpmlScheduledStop("Vadgaon Sheri", 0.0), PmpmlScheduledStop("Datta Mandir", 500.0)),
            journeys = listOf(
                PmpmlScheduledJourney("DOWN-54", listOf(22 * 3600 + 10 * 60, 22 * 3600 + 12 * 60)),
                PmpmlScheduledJourney("DOWN-55", listOf(22 * 3600 + 25 * 60, 22 * 3600 + 27 * 60)),
            ),
        ),
    )

    @Test
    fun resolvesExactTripUsingRouteBoardingStopAndTime() {
        assertThat(ScheduledBusTripMatcher.findTripId("165", "Vadgaon Sheri", 22 * 60 + 10, schedules))
            .isEqualTo("DOWN-54")
    }

    @Test
    fun doesNotGuessWhenStopTimeHasNoExactMatch() {
        assertThat(ScheduledBusTripMatcher.findTripId("165", "Vadgaon Sheri", 22 * 60 + 11, schedules)).isNull()
        assertThat(ScheduledBusTripMatcher.findTripId("165", "Unknown stop", 22 * 60 + 10, schedules)).isNull()
    }

    @Test
    fun routeIdentityPreventsCrossRouteMatch() {
        assertThat(ScheduledBusTripMatcher.findTripId("133A", "Vadgaon Sheri", 22 * 60 + 10, schedules)).isNull()
    }
}
