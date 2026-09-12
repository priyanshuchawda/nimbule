package app.nimbule.widgets

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import app.nimbule.data.MusicPublisher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Safety net for OEMs that occasionally stall media callbacks. Normal refreshes
 * are event-driven; this alarm is deliberately slow and screen-aware.
 */
object MusicTicker {
    const val ACTION_TICK = "app.nimbule.action.MUSIC_TICK"
    private const val FALLBACK_DELAY_MS = 5 * 60_000L
    private const val FALLBACK_WINDOW_MS = 10 * 60_000L
    private const val REQ = 77

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var screenWatch: BroadcastReceiver? = null

    fun attach(context: Context) {
        val app = context.applicationContext
        if (screenWatch != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_SCREEN_OFF -> cancel(c)
                    Intent.ACTION_SCREEN_ON -> scope.launch {
                        MusicPublisher.pushNow(c.applicationContext, force = true)
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            app.registerReceiver(receiver, filter)
        }
        screenWatch = receiver
    }

    fun schedule(context: Context, keepAlive: Boolean) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(context)
        if (!keepAlive || !isScreenInteractive(context)) {
            am.cancel(pi)
            return
        }
        am.setWindow(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + FALLBACK_DELAY_MS,
            FALLBACK_WINDOW_MS,
            pi,
        )
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(context))
    }

    private fun pending(context: Context): PendingIntent {
        val intent = Intent(context, app.nimbule.receivers.MusicTickReceiver::class.java)
            .setAction(ACTION_TICK)
        return PendingIntent.getBroadcast(
            context,
            REQ,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun isScreenInteractive(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isInteractive == true
}
