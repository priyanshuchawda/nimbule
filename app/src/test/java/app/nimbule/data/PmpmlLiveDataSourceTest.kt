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
}
