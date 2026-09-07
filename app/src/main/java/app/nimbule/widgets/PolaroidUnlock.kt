package app.nimbule.widgets

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock

/** One new Polaroid when the phone is unlocked. No timers, no lock-screen alarm. */
object PolaroidUnlock {
    private const val PREFS = "nimbule_polaroid"
    private const val KEY_LAST = "last_unlock_shuffle_elapse"
    private const val DEBOUNCE_MS = 1_200L

    fun onUnlocked(context: Context) {
        val app = context.applicationContext
        if (app.getSystemService(PowerManager::class.java)?.isInteractive == false) return
        val now = SystemClock.elapsedRealtime()
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val last = prefs.getLong(KEY_LAST, 0L)
        if (last > 0L && now - last < DEBOUNCE_MS) return
        PolaroidFastPush.show(app, shuffle = true)
        prefs.edit().putLong(KEY_LAST, now).apply()
    }
}
