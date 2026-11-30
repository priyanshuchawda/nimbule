package app.nimbule.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import app.nimbule.receivers.WallpaperDayPartReceiver
import app.nimbule.receivers.WallpaperDayPartTickReceiver
import app.nimbule.ui.DayPartResolver
import app.nimbule.ui.WallpaperDayPartEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import app.nimbule.data.WallpaperScheduleStore

/** Fires at each IST day-part boundary to swap wallpaper + refresh widgets. */
object WallpaperDayPartScheduler {
    const val ACTION_TICK = "app.nimbule.action.WALLPAPER_DAY_PART"
    private const val REQ = 88

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun schedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val at = DayPartResolver.nextBoundaryEpochMs()
        am.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            at,
            pending(context),
        )
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(context))
    }

    fun runNow(context: Context, force: Boolean = false) {
        scope.launch {
            applyNow(context, force)
        }
    }

    suspend fun applyAlarm(context: Context) {
        val app = context.applicationContext
        try {
            val store = WallpaperScheduleStore(app)
            if (store.autoEnabled()) {
                WallpaperDayPartEngine.applyCurrentIfNeeded(
                    app,
                    force = false,
                    awaitWidgetRefresh = true,
                )
                schedule(app)
            } else {
                cancel(app)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.e("NimbuleWallpaper", "Day-part alarm failed", error)
        }
    }

    private suspend fun applyNow(context: Context, force: Boolean) {
        WallpaperDayPartEngine.applyCurrentIfNeeded(context.applicationContext, force = force)
    }

    private fun pending(context: Context): PendingIntent {
        val intent = Intent(context, WallpaperDayPartTickReceiver::class.java).setAction(ACTION_TICK)
        return PendingIntent.getBroadcast(
            context,
            REQ,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
