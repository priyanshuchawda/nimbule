package app.nimbule

import app.nimbule.data.BusPlace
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
}
