package app.nimbule.widgets

import org.junit.Assert.assertEquals
import org.junit.Test

class BusWidgetPublicationCacheTest {
    @Test fun unchangedContentSkipsPreviouslyUpdatedInstances() {
        val cache = BusWidgetPublicationCache()
        assertEquals(listOf(1, 2), cache.changedWidgetIds(listOf(1, 2), "same"))
        cache.record(listOf(1, 2), "same")

        assertEquals(emptyList<Int>(), cache.changedWidgetIds(listOf(1, 2), "same"))
        cache.record(listOf(1), "changed")
        assertEquals(listOf(2, 3), cache.changedWidgetIds(listOf(1, 2, 3), "changed"))
    }

    @Test fun removedWidgetInstancesAreForgotten() {
        val cache = BusWidgetPublicationCache()
        cache.record(listOf(1, 2), "same")
        cache.retain(setOf(2))

        assertEquals(listOf(1), cache.changedWidgetIds(listOf(1), "same"))
        assertEquals(emptyList<Int>(), cache.changedWidgetIds(listOf(2), "same"))
    }
}
