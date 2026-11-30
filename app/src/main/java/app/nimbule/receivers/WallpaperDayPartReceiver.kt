package app.nimbule.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.nimbule.widgets.WallpaperDayPartScheduler
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private const val GO_ASYNC_TIMEOUT_MS = 8_000L

/** Boot + day-part alarm → apply IST wallpaper slot. */
class WallpaperDayPartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        WallpaperDayPartScheduler.scope.launch {
            try {
                withTimeout(GO_ASYNC_TIMEOUT_MS) {
                    WallpaperDayPartScheduler.applyAlarm(context.applicationContext)
                }
            } catch (_: TimeoutCancellationException) {
                android.util.Log.w("NimbuleWallpaper", "Boot wallpaper refresh exceeded receiver budget")
            } finally {
                pending.finish()
            }
        }
    }
}

class WallpaperDayPartTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != WallpaperDayPartScheduler.ACTION_TICK) return
        val pending = goAsync()
        WallpaperDayPartScheduler.scope.launch {
            try {
                withTimeout(GO_ASYNC_TIMEOUT_MS) {
                    WallpaperDayPartScheduler.applyAlarm(context.applicationContext)
                }
            } catch (_: TimeoutCancellationException) {
                android.util.Log.w("NimbuleWallpaper", "Day-part refresh exceeded receiver budget")
            } finally {
                pending.finish()
            }
        }
    }
}
