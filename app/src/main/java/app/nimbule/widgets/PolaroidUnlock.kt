package app.nimbule.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock

/** One new Polaroid each time the phone wakes. Manifest SCREEN_ON never arrives on HyperOS. */
object PolaroidUnlock {
    const val ACTION_SHUFFLE = "app.nimbule.action.POLAROID_SHUFFLE"

    private const val PREFS = "nimbule_polaroid"
    private const val KEY_LAST = "last_unlock_shuffle_elapse"

    fun onScreenOff(context: Context) {
        scheduleWakeShuffle(context)
    }

    fun onUnlocked(context: Context) {
        val app = context.applicationContext
        val pm = app.getSystemService(PowerManager::class.java)
        if (pm?.isInteractive == false) return
        val now = SystemClock.elapsedRealtime()
        val last = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_LAST, 0L)
        if (last > 0L && now - last < 1_200L) return
        PolaroidFastPush.show(app, shuffle = true)
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST, now)
            .commit()
    }

    private fun scheduleWakeShuffle(context: Context) {
        val app = context.applicationContext
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        val at = System.currentTimeMillis() + 700L
        val pi = PendingIntent.getBroadcast(
            app,
            45,
            Intent(app, PolaroidReceiver::class.java).setAction(ACTION_SHUFFLE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setExact(AlarmManager.RTC, at, pi)
            } else {
                am.set(AlarmManager.RTC, at, pi)
            }
        } catch (_: SecurityException) {
            am.set(AlarmManager.RTC, at, pi)
        }
    }
}
