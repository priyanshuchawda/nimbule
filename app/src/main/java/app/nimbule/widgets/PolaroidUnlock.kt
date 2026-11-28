package app.nimbule.widgets

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** One new Polaroid when the phone is unlocked. No timers, no lock-screen alarm. */
object PolaroidUnlock {
    private const val PREFS = "nimbule_polaroid"
    private const val KEY_LAST = "last_unlock_shuffle_elapse"
    private const val DEBOUNCE_MS = 1_200L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var receiver: BroadcastReceiver? = null
    @Volatile private var screenOnPending = false
    @Volatile private var unlockRequestPending = false

    fun attach(context: Context) {
        val app = context.applicationContext
        if (receiver != null) return
        synchronized(this) {
            if (receiver != null) return
            val watch = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    when (intent.action) {
                        Intent.ACTION_SCREEN_ON -> screenOnPending = true
                        Intent.ACTION_USER_PRESENT -> {
                            if (screenOnPending || unlockRequestPending) onUnlocked(app)
                            screenOnPending = false
                            unlockRequestPending = false
                        }
                    }
                }
            }
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            app.registerReceiver(watch, filter, Context.RECEIVER_NOT_EXPORTED)
            receiver = watch
        }
    }

    fun onScreenOn(context: Context) {
        attach(context)
        screenOnPending = true
    }

    fun onUnlocked(context: Context) {
        unlockRequestPending = true
        onUnlockedNow(context)
    }

    private fun onUnlockedNow(context: Context) {
        val app = context.applicationContext
        if (app.getSystemService(PowerManager::class.java)?.isInteractive == false) return
        if (AppWidgetManager.getInstance(app)
                .getAppWidgetIds(ComponentName(app, PolaroidReceiver::class.java)).isEmpty()
        ) return
        scope.launch {
            val now = SystemClock.elapsedRealtime()
            val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val last = prefs.getLong(KEY_LAST, 0L)
            // elapsedRealtime resets on reboot, so a lower value starts a new debounce window.
            if (last > 0L && now >= last && now - last < DEBOUNCE_MS) return@launch
            PolaroidFastPush.show(app, shuffle = true)
            prefs.edit().putLong(KEY_LAST, now).apply()
        }
    }
}
