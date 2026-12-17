package app.nimbule.widgets

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import app.nimbule.M1Trace
import app.nimbule.data.Bus165Schedule
import app.nimbule.data.BusPlace
import app.nimbule.data.BusPlaces

/** Shares bus faces across equal route, minute and per-instance dimensions. */
object BusLineCache {
    private data class Key(
        val place: BusPlace,
        val minute: Int,
        val width: Int,
        val height: Int,
    )

    private const val MAX_CACHE_BYTES = 8 * 1024 * 1024
    private val lock = Any()
    private val faces = object : LruCache<Key, Bitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: Key, value: Bitmap): Int = value.allocationByteCount
    }

    fun invalidate() = synchronized(lock) { faces.evictAll() }

    fun trimMemory(): Int = synchronized(lock) {
        val bytes = faces.size()
        faces.evictAll()
        bytes
    }

    fun face(
        context: Context,
        place: BusPlace,
        width: Int,
        height: Int,
        nowMinutes: Int = Bus165Schedule.minutesNow(),
    ): Bitmap {
        // The renderer clamps dimensions; key the cache by the actual rendered size.
        val key = Key(
            place = place,
            minute = nowMinutes,
            width = width.coerceIn(220, 980),
            height = height.coerceIn(88, 280),
        )
        synchronized(lock) {
            faces.get(key)?.let { cached ->
                return M1Trace.section("BusLineCache.hit") { cached }
            }
            val rendered = M1Trace.section("BusLineCache.miss") {
                BusLineRenderer.render(context, key.width, key.height, BusPlaces.glance(place, nowMinutes))
            }
            faces.put(key, rendered)
            return rendered
        }
    }
}
