package app.nimbule.widgets

import android.content.Context
import android.graphics.Bitmap
import app.nimbule.M1Trace
import app.nimbule.data.Bus165Schedule
import app.nimbule.data.BusPlace
import app.nimbule.data.BusPlaceGlance
import app.nimbule.data.BusPlaces
import kotlinx.coroutines.launch

/** Keep all three stop faces ready so › can swap without waiting on Glance. */
object BusLineCache {
    @Volatile var lastW: Int = 0
        private set
    @Volatile var lastH: Int = 0
        private set

    private val lock = Any()
    private val faces = mutableMapOf<BusPlace, Pair<Int, Bitmap>>()

    fun face(context: Context, glance: BusPlaceGlance, width: Int, height: Int): Bitmap {
        lastW = width
        lastH = height
        return bitmap(context, glance.place, width, height)
    }

    fun ready(context: Context, place: BusPlace): Bitmap? {
        val w = lastW
        val h = lastH
        if (w < 80 || h < 40) return null
        return bitmap(context, place, w, h)
    }

    fun prefetchAll(context: Context, width: Int, height: Int) {
        lastW = width
        lastH = height
        val app = context.applicationContext
        ClockTicker.scope.launch {
            for (place in BusPlace.entries) {
                bitmap(app, place, width, height)
            }
        }
    }

    private fun bitmap(context: Context, place: BusPlace, width: Int, height: Int): Bitmap {
        val minute = Bus165Schedule.minutesNow()
        val cached = synchronized(lock) {
            faces[place]?.takeIf { (cachedMinute, bmp) ->
                cachedMinute == minute && bmp.width == width && bmp.height == height
            }?.second
        }
        if (cached != null) return M1Trace.section("BusLineCache.hit") { cached }
        val bmp = M1Trace.section("BusLineCache.miss") {
            BusLineRenderer.render(context, width, height, BusPlaces.glance(place))
        }
        synchronized(lock) { faces[place] = minute to bmp }
        return bmp
    }
}
