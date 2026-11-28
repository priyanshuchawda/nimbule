package app.nimbule.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.nimbule.widgets.WallpaperDayPartScheduler
import kotlinx.coroutines.launch

/** Boot + day-part alarm → apply IST wallpaper slot. */
class WallpaperDayPartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        WallpaperDayPartScheduler.scope.launch {
            try {
                WallpaperDayPartScheduler.applyAlarm(context.applicationContext)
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
                WallpaperDayPartScheduler.applyAlarm(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}
