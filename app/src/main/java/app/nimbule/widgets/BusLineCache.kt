package app.nimbule.widgets

import android.content.Context
import android.graphics.Bitmap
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
        synchronized(lock) {
            faces[place]?.let { (cachedMinute, bmp) ->
                if (cachedMinute == minute && bmp.width == width && bmp.height == height) {
                    return bmp
                }
            }
        }
        val bmp = BusLineRenderer.render(context, width, height, BusPlaces.glance(place))
        synchronized(lock) { faces[place] = minute to bmp }
        return bmp
    }
}
