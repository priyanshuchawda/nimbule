package app.nimbule.data

import android.content.Context

object BusPlaceStore {
    private const val PREFS = "nimbule_bus"
    private const val KEY = "place"

    fun get(context: Context): BusPlace {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, BusPlace.HOME.name)
        return runCatching { BusPlace.valueOf(raw ?: BusPlace.HOME.name) }.getOrDefault(BusPlace.HOME)
    }

    fun set(context: Context, place: BusPlace) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, place.name)
            .commit()
    }

    fun cycle(context: Context): BusPlace {
        val next = get(context).next()
        set(context, next)
        return next
    }
}
