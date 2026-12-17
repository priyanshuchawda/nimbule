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

    @Test
    fun chartrLiveSnapshotUsesGpsFixTimestampAndOnlySelectedRoutes() {
        val snapshot = PmpmlLiveDataSource.parseChartrLiveVehicles(
            listOf(
                ChartrLiveVehicle("bus-a", "247", 18.52, 73.87, 1_699_999_990L, 42f, "165DOWN", false),
                ChartrLiveVehicle("bus-b", "248", 18.53, 73.88, 1_699_999_900L, 0f, "165UP", false),
                ChartrLiveVehicle("other-route", "999", 18.54, 73.89, 1_699_999_999L, null, null, false),
                ChartrLiveVehicle("depot", "247", 18.55, 73.90, 1_699_999_999L, null, null, true),
            ),
            mapOf("247" to "165", "248" to "165"),
            nowEpochSeconds = 1_700_000_000L,
        )

        assertThat(snapshot.buses).hasSize(2)
        assertThat(snapshot.buses.map { it.fixEpochSeconds }).containsExactly(1_699_999_990L, 1_699_999_900L)
        assertThat(snapshot.buses.map { it.routeNumber }).containsExactly("165", "165")
        assertThat(snapshot.buses.map { it.vehicleId }).containsExactly("bus-a", "bus-b")
        assertThat(snapshot.buses.first().bearingDegrees).isEqualTo(42f)
        assertThat(snapshot.buses.first().isEstimated).isFalse()
    }

    @Test
    fun chartrLiveSnapshotRejectsInvalidAndFuturePositions() {
        val snapshot = PmpmlLiveDataSource.parseChartrLiveVehicles(
            listOf(
                ChartrLiveVehicle("bad-coordinate", "247", 190.0, 73.0, 1_700_000_000L, null, null, false),
                ChartrLiveVehicle("bad-time", "247", 18.5, 73.8, null, null, null, false),
                ChartrLiveVehicle("future", "247", 18.5, 73.8, 1_700_000_401L, null, null, false),
            ),
            mapOf("247" to "165"),
            1_700_000_000L,
        )
        assertThat(snapshot.buses).isEmpty()
    }

    @Test
    fun chartrZeroOrientationIsTreatedAsMissingHeading() {
        assertThat(PmpmlLiveDataSource.parseLiveOrientation(0.0)).isNull()
        assertThat(PmpmlLiveDataSource.parseLiveOrientation(42.0)).isEqualTo(42f)
        assertThat(PmpmlLiveDataSource.parseLiveOrientation(361.0)).isNull()
    }
}
