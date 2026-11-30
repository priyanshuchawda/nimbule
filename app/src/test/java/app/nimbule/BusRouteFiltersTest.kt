package app.nimbule

import app.nimbule.data.BusPlace
import app.nimbule.data.BusDeparture
import app.nimbule.data.BusDepartureCountdown
import app.nimbule.data.BusRouteFilters
import app.nimbule.data.BusPlaces
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class BusRouteFiltersTest {
    @Test
    fun ramwadiOffersAllPrimaryRoutesAndCombinedOthers() {
        val routes = BusPlaces.busRoutes(BusPlace.RAMWADI)
        val options = BusRouteFilters.options(routes)

        assertThat(options.map { it.label }).containsExactly("All", "165", "133A", "Others").inOrder()
        assertThat(options.last().description).isEqualTo("149 · 200 · 376A · MS20A")
        assertThat(BusRouteFilters.filteredRoutes(routes, BusRouteFilters.OTHERS).map { it.line })
            .containsExactly("149", "200", "376A", "MS20A").inOrder()
    }

    @Test
    fun selectedRouteFiltersDeparturesAndKeepsThemChronological() {
        val routes = BusPlaces.busRoutes(BusPlace.RAMWADI)
        val selected = BusRouteFilters.filteredRoutes(routes, BusRouteFilters.routeFilterId("165"))
        val departures = BusRouteFilters.departures(selected)

        assertThat(selected.map { it.line }).containsExactly("165")
        assertThat(departures.map { it.minutes }).isInOrder()
        assertThat(departures.all { it.destination == "Vadgaon Sheri" }).isTrue()
    }

    @Test
    fun filterOptionsFollowRoutesAvailableAtEachStop() {
        assertThat(BusRouteFilters.options(BusPlaces.busRoutes(BusPlace.HOME)).map { it.label })
            .containsExactly("All", "165").inOrder()
        assertThat(BusRouteFilters.options(BusPlaces.busRoutes(BusPlace.MANAPA)).map { it.label })
            .containsExactly("All", "165", "133A").inOrder()
    }

    @Test
    fun unknownOrOtherStopsFilterFallsBackToAllWhereNotAvailable() {
        val homeRoutes = BusPlaces.busRoutes(BusPlace.HOME)
        assertThat(BusRouteFilters.filteredRoutes(homeRoutes, "route:missing"))
            .containsExactlyElementsIn(homeRoutes)
        assertThat(BusRouteFilters.filteredRoutes(homeRoutes, BusRouteFilters.OTHERS))
            .containsExactlyElementsIn(homeRoutes)
    }

    @Test
    fun filterPreferenceKeysAreScopedToEachStop() {
        val keys = BusPlace.entries.map(BusRouteFilters::preferenceKey)
        assertThat(keys).containsNoDuplicates()
        assertThat(keys).hasSize(BusPlace.entries.size)
    }

    @Test
    fun routeFiltersAreHiddenWhenOnlyOneBusLineExists() {
        assertThat(BusRouteFilters.shouldShowFilters(BusPlaces.busRoutes(BusPlace.HOME))).isFalse()
        assertThat(BusRouteFilters.shouldShowFilters(BusPlaces.busRoutes(BusPlace.RAMWADI))).isTrue()
    }

    @Test
    fun nextDepartureAndScrollTargetHandleFirstLaterAndNoUpcoming() {
        val departures = listOf(
            BusDeparture("165", "A", 600),
            BusDeparture("133A", "B", 610),
            BusDeparture("165", "A", 620),
        )

        assertThat(BusRouteFilters.nextDeparture(departures, mapOf("165" to 600, "133A" to null)))
            .isEqualTo(departures[0])
        assertThat(BusRouteFilters.scrollStartIndex(departures, mapOf("165" to 600, "133A" to null)))
            .isEqualTo(0)
        assertThat(BusRouteFilters.scrollStartIndex(departures, mapOf("165" to 620, "133A" to null)))
            .isEqualTo(1)
        assertThat(BusRouteFilters.nextDeparture(departures, mapOf("165" to null, "133A" to null)))
            .isNull()
        assertThat(BusRouteFilters.scrollStartIndex(departures, mapOf("165" to null, "133A" to null)))
            .isEqualTo(0)
    }

    @Test
    fun departureCountdownLabelsNowFuturePastAndHours() {
        assertThat(BusDepartureCountdown.label(600, 596)).isEqualTo("In 4 min")
        assertThat(BusDepartureCountdown.label(600, 600)).isEqualTo("Now")
        assertThat(BusDepartureCountdown.label(599, 600)).isEqualTo("Departed")
        assertThat(BusDepartureCountdown.label(735, 600)).isEqualTo("In 2 hr 15 min")
        assertThat(BusDepartureCountdown.label(720, 600)).isEqualTo("In 2 hr")
    }
}
