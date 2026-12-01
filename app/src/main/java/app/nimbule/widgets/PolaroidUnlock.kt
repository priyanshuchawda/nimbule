package app.nimbule.widgets

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import app.nimbule.M1Trace

/** One new Polaroid when the phone is unlocked. No timers, no lock-screen alarm. */
object PolaroidUnlock {
    private const val PREFS = "nimbule_polaroid"
    private const val KEY_LAST = "last_unlock_shuffle_elapse"
    private const val DEBOUNCE_MS = 1_200L
    fun onScreenOn(context: Context) {
        val keyguard = context.getSystemService(android.app.KeyguardManager::class.java)
        if (keyguard?.isKeyguardLocked != true) onUnlocked(context)
    }

    fun onUnlocked(context: Context) {
        val app = context.applicationContext
        if (app.getSystemService(PowerManager::class.java)?.isInteractive == false) {
            M1Trace.benchEvent(app, "polaroid_unlock", "result=screen_not_interactive")
            return
        }
        if (AppWidgetManager.getInstance(app)
                .getAppWidgetIds(ComponentName(app, PolaroidReceiver::class.java)).isEmpty()
        ) {
            M1Trace.benchEvent(app, "polaroid_unlock", "result=no_widget_instances")
            return
        }
        val now = SystemClock.elapsedRealtime()
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val last = prefs.getLong(KEY_LAST, 0L)
        if (!UnlockDebounce.shouldShuffle(last, now, DEBOUNCE_MS)) {
            M1Trace.benchEvent(app, "polaroid_unlock", "result=debounced")
            return
        }
        M1Trace.benchEvent(app, "polaroid_unlock", "result=shuffle_requested")
        PolaroidFastPush.show(app, shuffle = true, onOutcome = { outcome ->
            M1Trace.benchEvent(app, "polaroid_unlock", "result=${outcome.name}")
        })
        prefs.edit().putLong(KEY_LAST, now).apply()
    }
}

internal object UnlockDebounce {
    fun shouldShuffle(lastElapsedMs: Long, nowElapsedMs: Long, debounceMs: Long): Boolean =
        lastElapsedMs <= 0L || nowElapsedMs < lastElapsedMs || nowElapsedMs - lastElapsedMs >= debounceMs
}
