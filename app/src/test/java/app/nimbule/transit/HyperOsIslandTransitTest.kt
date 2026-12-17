package app.nimbule.transit

import com.google.common.truth.Truth.assertThat
import app.nimbule.data.PmpmlLiveBus
import org.junit.Test

class HyperOsIslandTransitTest {
    @Test
    fun focusPayloadUsesDocumentedParamV2AndKeepsGpsFreshnessExplicit() {
        val bus = PmpmlLiveBus(
            entityKey = "route-247-vehicle-165",
            routeId = "247",
            routeNumber = "165",
            latitude = 18.5,
            longitude = 73.9,
            bearingDegrees = 90f,
            fixEpochSeconds = 1_800_000_000L,
            nextStopId = null,
            nextStopArrivalEpochSeconds = null,
            currentStatus = null,
            vehicleId = "vehicle-165",
        )

        val payload = HyperOsIslandTransit.focusPayload(
                bus = bus,
                nextStop = "Ramwadi",
                eta = "6 min",
                freshness = "Live GPS · 24s ago",
                tracking = true,
            )

        assertThat(payload).contains("\"protocol\":1")
        assertThat(payload).contains("\"business\":\"navigation\"")
        assertThat(payload).contains("\"updatable\":true")
        assertThat(payload).contains("\"islandTimeout\":3600")
        assertThat(payload).contains("miui.focus.action_stop")
        assertThat(payload).contains("\"title\":\"Ramwadi\"")
        assertThat(payload).contains("\"pic\":\"miui.focus.pic_transit\"")
        assertThat(payload).contains("Live GPS · 24s ago")
        assertThat(payload).contains("\"smallIslandArea\":{\"imageTextInfoRight\":{\"type\":6")
        assertThat(payload).contains("\"textInfo\":{\"title\":\"165\",\"content\":\"Ramwadi 6m\"")
        assertThat(payload).contains("\"iconTextInfo\":{\"title\":\"Route 165\"")
        assertThat(payload.indexOf("\"actions\"")).isGreaterThan(payload.indexOf("\"baseInfo\""))
        assertThat(payload.toByteArray(Charsets.UTF_8).size).isLessThan(3_072)
    }

    @Test
    fun route133aUsesItsOwnAccentColor() {
        val bus = PmpmlLiveBus(
            entityKey = "133a-test",
            routeId = "116",
            routeNumber = "133A",
            latitude = 18.5,
            longitude = 73.9,
            bearingDegrees = null,
            fixEpochSeconds = 1_800_000_000L,
            nextStopId = null,
            nextStopArrivalEpochSeconds = null,
            currentStatus = null,
        )

        val payload = HyperOsIslandTransit.focusPayload(bus, "Stop", "GPS 3m ago", "Stale GPS · 3m ago")

        assertThat(payload).contains("\"highlightColor\":\"#FFBD61\"")
        assertThat(payload).contains("\"frontTitle\":\"Route 133A\"")
    }

    @Test
    fun trackerSelectsOnlyTheExactStableLiveVehicle() {
        val bus = PmpmlLiveBus(
            entityKey = "247:vehicle:bus-1",
            routeId = "247",
            routeNumber = "165",
            latitude = 18.5,
            longitude = 73.9,
            bearingDegrees = null,
            fixEpochSeconds = 1_800_000_000L,
            nextStopId = null,
            nextStopArrivalEpochSeconds = null,
            currentStatus = null,
            vehicleId = "bus-1",
        )

        assertThat(TransitIslandTrackerPolicy.isTrackable(bus)).isTrue()
        assertThat(TransitIslandTrackerPolicy.isSelectedLiveVehicle(bus, "247", "165", "bus-1")).isTrue()
        assertThat(TransitIslandTrackerPolicy.isSelectedLiveVehicle(bus, "248", "165", "bus-1")).isFalse()
        assertThat(TransitIslandTrackerPolicy.isSelectedLiveVehicle(bus, "247", "133A", "bus-1")).isFalse()
        assertThat(TransitIslandTrackerPolicy.isSelectedLiveVehicle(bus, "247", "165", "bus-2")).isFalse()
        assertThat(TransitIslandTrackerPolicy.isSelectedLiveVehicle(bus.copy(isEstimated = true), "247", "165", "bus-1")).isFalse()
    }

    @Test
    fun offlineIslandTrackingRequiresTheExactSelectedScheduledTrip() {
        val bus = PmpmlLiveBus(
            entityKey = "offline-247-trip-54-2026-12-17",
            routeId = "247",
            routeNumber = "165",
            latitude = 18.5,
            longitude = 73.9,
            bearingDegrees = 90f,
            fixEpochSeconds = 1_800_000_000L,
            nextStopId = null,
            nextStopArrivalEpochSeconds = 1_800_000_300L,
            currentStatus = null,
            isEstimated = true,
            nextStopName = "Ramwadi",
            vehicleId = null,
            tripId = "DOWN-54",
        )

        assertThat(TransitIslandTrackerPolicy.isTrackable(bus)).isTrue()
        assertThat(TransitIslandTrackerPolicy.isSelectedOfflineTrip(
            bus, "247", "165", bus.entityKey, "DOWN-54",
        )).isTrue()
        assertThat(TransitIslandTrackerPolicy.isSelectedOfflineTrip(
            bus, "247", "165", bus.entityKey, "DOWN-53",
        )).isFalse()
        assertThat(TransitIslandTrackerPolicy.isSelectedOfflineTrip(
            bus.copy(isEstimated = false), "247", "165", bus.entityKey, "DOWN-54",
        )).isFalse()
    }

    @Test
    fun offlineFocusPayloadClearlyLabelsTimetableEstimate() {
        val bus = PmpmlLiveBus(
            entityKey = "offline-247-trip-54-2026-12-17",
            routeId = "247",
            routeNumber = "165",
            latitude = 18.5,
            longitude = 73.9,
            bearingDegrees = 90f,
            fixEpochSeconds = 1_800_000_000L,
            nextStopId = null,
            nextStopArrivalEpochSeconds = 1_800_000_300L,
            currentStatus = null,
            isEstimated = true,
            nextStopName = "Ramwadi",
            tripId = "DOWN-54",
        )

        val payload = HyperOsIslandTransit.focusPayload(
            bus, "Ramwadi", "5 min · schedule", "Offline timetable estimate", tracking = true,
        )

        assertThat(payload).contains("Offline timetable estimate")
        assertThat(payload).contains("5 min · schedule")
        assertThat(payload).contains("\"updatable\":true")
    }

    @Test
    fun compactIslandShowsShortNextStopAndScheduleEstimate() {
        val bus = PmpmlLiveBus(
            entityKey = "compact-schedule-test",
            routeId = "247",
            routeNumber = "165",
            latitude = 18.5,
            longitude = 73.9,
            bearingDegrees = null,
            fixEpochSeconds = 1_800_000_000L,
            nextStopId = null,
            nextStopArrivalEpochSeconds = null,
            currentStatus = null,
            isEstimated = true,
        )

        val payload = HyperOsIslandTransit.focusPayload(
            bus, "Vadgaon Sheri", "~8m · schedule", "Offline timetable estimate",
        )

        assertThat(payload).contains("\"content\":\"Vadgaon S… ~8m\"")
    }

    @Test
    fun compactIslandShowsGpsAgeWhenPositionIsStale() {
        val bus = PmpmlLiveBus(
            entityKey = "compact-stale-test",
            routeId = "247",
            routeNumber = "165",
            latitude = 18.5,
            longitude = 73.9,
            bearingDegrees = null,
            fixEpochSeconds = 1_800_000_000L,
            nextStopId = null,
            nextStopArrivalEpochSeconds = null,
            currentStatus = null,
        )

        val payload = HyperOsIslandTransit.focusPayload(
            bus, "Ruby Hall", "GPS 3m ago", "Stale GPS · 3m ago",
        )

        assertThat(payload).contains("\"content\":\"Ruby Hall 3m\"")
    }

    @Test
    fun islandTitleAndCompactContentUseSelectedBusNextStopWhenTargetIsDifferent() {
        val bus = PmpmlLiveBus(
            entityKey = "selected-bus-next-stop-test",
            routeId = "247",
            routeNumber = "165",
            latitude = 18.5,
            longitude = 73.9,
            bearingDegrees = null,
            fixEpochSeconds = 1_800_000_000L,
            nextStopId = null,
            nextStopArrivalEpochSeconds = null,
            currentStatus = null,
        )

        val payload = HyperOsIslandTransit.focusPayload(
            bus = bus,
            nextStop = "User-selected destination",
            eta = "22 min",
            freshness = "Live GPS · 24s ago",
            compactStopName = "Ruby Hall",
            compactEta = "4 min",
        )

        assertThat(payload).contains("\"title\":\"Ruby Hall\"")
        assertThat(payload).doesNotContain("\"title\":\"User-selected destination\"")
        assertThat(payload).contains("\"content\":\"Ruby Hall 4m\"")
    }
}
