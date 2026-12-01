package app.nimbule.widgets

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.os.SystemClock
import app.nimbule.M1Trace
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
    internal const val FALLBACK_ALARM_TYPE = AlarmManager.ELAPSED_REALTIME

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var screenWatch: BroadcastReceiver? = null
    private val registrationLock = Any()

    fun attach(context: Context): Boolean {
        val app = context.applicationContext
        synchronized(registrationLock) {
            if (!hasAnyMusicWidget(app)) {
                detachLocked(app)
                return false
            }
            if (screenWatch != null) return true
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) {
                    M1Trace.section("MusicTicker.screenEvent") {
                        when (intent.action) {
                            Intent.ACTION_SCREEN_OFF -> cancel(c)
                            Intent.ACTION_SCREEN_ON -> scope.launch {
                                MusicPublisher.pushNow(c.applicationContext, force = true)
                            }
                        }
                    }
                }
            }
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            }
            app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            screenWatch = receiver
            return true
        }
    }

    /** Reconcile dynamic screen-event registration after a music widget is added or removed. */
    fun onWidgetPlacementChanged(context: Context) {
        attach(context)
    }

    private fun detachLocked(context: Context) {
        screenWatch?.let { receiver ->
            runCatching { context.unregisterReceiver(receiver) }
            screenWatch = null
        }
        cancel(context)
    }

    internal fun hasAnyMusicWidget(context: Context): Boolean =
        shouldRegisterMusicScreenReceiver(*musicWidgetInstanceCounts(context))

    private fun musicWidgetInstanceCounts(context: Context): IntArray {
        val manager = AppWidgetManager.getInstance(context)
        return intArrayOf(
            manager.getAppWidgetIds(ComponentName(context, MusicCardReceiver::class.java)).size,
            manager.getAppWidgetIds(ComponentName(context, MusicHeroReceiver::class.java)).size,
            manager.getAppWidgetIds(ComponentName(context, MusicPosterReceiver::class.java)).size,
            manager.getAppWidgetIds(ComponentName(context, MusicRichReceiver::class.java)).size,
        )
    }

    fun schedule(context: Context, keepAlive: Boolean) {
        synchronized(registrationLock) {
            val am = context.getSystemService(AlarmManager::class.java) ?: return
            val pi = pending(context)
            if (!shouldScheduleMusicFallback(
                    keepAlive = keepAlive,
                    screenInteractive = isScreenInteractive(context),
                    widgetInstanceCounts = musicWidgetInstanceCounts(context),
                )
            ) {
                am.cancel(pi)
                return
            }
            am.setWindow(
                FALLBACK_ALARM_TYPE,
                SystemClock.elapsedRealtime() + FALLBACK_DELAY_MS,
                FALLBACK_WINDOW_MS,
                pi,
            )
        }
    }

    fun cancel(context: Context) {
        synchronized(registrationLock) {
            context.getSystemService(AlarmManager::class.java)?.cancel(pending(context))
        }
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

internal fun shouldRegisterMusicScreenReceiver(vararg widgetInstanceCounts: Int): Boolean =
    widgetInstanceCounts.any { it > 0 }

internal fun shouldScheduleMusicFallback(
    keepAlive: Boolean,
    screenInteractive: Boolean,
    widgetInstanceCounts: IntArray,
): Boolean = keepAlive && screenInteractive && shouldRegisterMusicScreenReceiver(*widgetInstanceCounts)
