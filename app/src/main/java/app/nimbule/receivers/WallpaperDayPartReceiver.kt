package app.nimbule.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.nimbule.widgets.WallpaperDayPartScheduler

/** Boot + day-part alarm → apply IST wallpaper slot. */
class WallpaperDayPartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            WallpaperDayPartScheduler.ACTION_TICK,
            -> WallpaperDayPartScheduler.runNow(context.applicationContext, force = false)
        }
        if (intent?.action == WallpaperDayPartScheduler.ACTION_TICK) {
            WallpaperDayPartScheduler.schedule(context.applicationContext)
        }
    }
}
