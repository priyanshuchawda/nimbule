package app.nimbule.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import app.nimbule.data.MusicPublisher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * HyperOS often stalls NotificationListener media callbacks.
 * While a session is live, tick ~1.8s so vinyl spin + waveform stay alive.
 */
object MusicTicker {
    const val ACTION_TICK = "app.nimbule.action.MUSIC_TICK"
    private const val STEADY_MS = 12_000L
    private const val LIVE_MS = 1_800L
    private const val REQ = 77

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun schedule(context: Context, keepAlive: Boolean, burst: Boolean = false) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(context)
        if (!keepAlive) {
            am.cancel(pi)
            return
        }
        val delay = if (burst) LIVE_MS else STEADY_MS
        am.setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + delay,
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
}
