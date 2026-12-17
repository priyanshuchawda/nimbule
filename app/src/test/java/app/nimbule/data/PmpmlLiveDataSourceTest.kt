package app.nimbule.data

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PmpmlLiveDataSourceTest {
    @Test
    fun decodesGoogleEncodedPolylineToLatitudeLongitudePairs() {
        val points = PmpmlLiveDataSource.decodePolyline("_p~iF~ps|U_ulLnnqC_mqNvxq`@")

        assertThat(points).hasSize(3)
        assertThat(points[0].latitude).isWithin(0.00001).of(38.5)
        assertThat(points[0].longitude).isWithin(0.00001).of(-120.2)
        assertThat(points[1].latitude).isWithin(0.00001).of(40.7)
        assertThat(points[1].longitude).isWithin(0.00001).of(-120.95)
        assertThat(points[2].latitude).isWithin(0.00001).of(43.252)
        assertThat(points[2].longitude).isWithin(0.00001).of(-126.453)
    }

    @Test
    fun malformedPolylineReturnsNoGeometry() {
        assertThat(PmpmlLiveDataSource.decodePolyline("~")).isEmpty()
    }

    @Test
    fun routeSearchSupportsAlphanumericNumbersAndReturnsAllRouteVariants() {
        val catalog = listOf(
            PmpmlRouteCatalogEntry("178", "149", "149DOWN", "Down", "Nigdi", "Hadapsar", "", 34),
            PmpmlRouteCatalogEntry("179", "149", "149UP", "Up", "Hadapsar", "Nigdi", "", 52),
            PmpmlRouteCatalogEntry("116", "133A", "133ADOWN", "Down", "Columbia Hospital", "Ma Na Pa", "", 22),
        )

        assertThat(PmpmlRouteCatalog.matchingRouteNumbers(catalog, "133 a"))
            .containsExactly("133A")
        assertThat(PmpmlRouteCatalog.routeNumbersById(catalog, "149"))
            .containsExactlyEntriesIn(mapOf("178" to "149", "179" to "149"))
        assertThat(PmpmlRouteCatalog.routeNumbersById(catalog, "404")).isEmpty()
    }

    @Test
    fun liveVehicleIdentityPrefersStableFeedIdentifiersAcrossFixes() {
        val first = PmpmlVehicleIdentity.key("route-1", null, "bus-7", "trip-3", 100, 0)
        val later = PmpmlVehicleIdentity.key("route-1", "", "bus-7", "trip-3", 130, 4)

        assertThat(later).isEqualTo(first)
        assertThat(PmpmlVehicleIdentity.key("route-1", "entity-9", "bus-7", "trip-3", 100, 0))
            .isEqualTo("route-1:entity:entity-9")
        assertThat(PmpmlVehicleIdentity.key("route-1", null, null, "trip-3", 100, 0))
            .isEqualTo("route-1:trip:trip-3")
    }

    @Test
    fun liveVehicleFallbackIsExplicitlySnapshotScopedWhenFeedHasNoIdentity() {
        val first = PmpmlVehicleIdentity.key("route-1", null, null, null, 100, 0)
        val later = PmpmlVehicleIdentity.key("route-1", null, null, null, 130, 0)

        assertThat(first).isNotEqualTo(later)
    }
}
