package app.nimbule.widgets

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import android.appwidget.AppWidgetManager
import android.content.ComponentName

/** One new Polaroid when the phone is unlocked. No timers, no lock-screen alarm. */
object PolaroidUnlock {
    private const val PREFS = "nimbule_polaroid"
    private const val KEY_LAST = "last_unlock_shuffle_elapse"
    private const val DEBOUNCE_MS = 1_200L
    fun attach(context: Context) = Unit

    fun onScreenOn(context: Context) {
        val keyguard = context.getSystemService(android.app.KeyguardManager::class.java)
        if (keyguard?.isKeyguardLocked != true) onUnlocked(context)
    }

    fun onUnlocked(context: Context) {
        val app = context.applicationContext
        if (app.getSystemService(PowerManager::class.java)?.isInteractive == false) return
        if (AppWidgetManager.getInstance(app)
                .getAppWidgetIds(ComponentName(app, PolaroidReceiver::class.java)).isEmpty()
        ) return
        val now = SystemClock.elapsedRealtime()
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val last = prefs.getLong(KEY_LAST, 0L)
        if (!UnlockDebounce.shouldShuffle(last, now, DEBOUNCE_MS)) return
        PolaroidFastPush.show(app, shuffle = true)
        prefs.edit().putLong(KEY_LAST, now).apply()
    }
}

internal object UnlockDebounce {
    fun shouldShuffle(lastElapsedMs: Long, nowElapsedMs: Long, debounceMs: Long): Boolean =
        lastElapsedMs <= 0L || nowElapsedMs < lastElapsedMs || nowElapsedMs - lastElapsedMs >= debounceMs
}
