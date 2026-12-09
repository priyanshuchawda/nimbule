package app.nimbule.data

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PmpmlRouteDetailsCacheTest {
    @Test
    fun evictsLeastRecentlyUsedEntryAtCapacity() {
        val cache = PmpmlLiveDataSource.RouteDetailsLruCache(maxEntries = 2)
        val a = route("a")
        val b = route("b")
        val c = route("c")
        cache.put("a", a)
        cache.put("b", b)
        assertThat(cache.get("a")).isEqualTo(a) // refresh A's LRU order
        cache.put("c", c)

        assertThat(cache.get("a")).isEqualTo(a)
        assertThat(cache.get("b")).isNull()
        assertThat(cache.get("c")).isEqualTo(c)
    }

    @Test
    fun evictsEntriesToRespectGeometryWeightLimit() {
        val cache = PmpmlLiveDataSource.RouteDetailsLruCache(maxEntries = 10, maxGeometryUnits = 6)
        val a = route("a", geometryPoints = 2)
        val b = route("b", geometryPoints = 2)
        val c = route("c", geometryPoints = 3)
        cache.put("a", a)
        cache.put("b", b)
        cache.put("c", c)

        assertThat(cache.get("a")).isNull()
        assertThat(cache.get("b")).isEqualTo(b)
        assertThat(cache.get("c")).isEqualTo(c)
    }

    private fun route(id: String, geometryPoints: Int = 2) = PmpmlMapRoute(
        routeId = id,
        routeNumber = id,
        direction = "Down",
        title = id,
        path = List(geometryPoints) { PmpmlMapPoint(18.0 + it * 0.01, 73.0 + it * 0.01) },
        stops = emptyList(),
    )
}
