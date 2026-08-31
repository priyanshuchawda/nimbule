package app.nimbule

import android.app.Application
import android.app.WallpaperManager
import android.os.Handler
import android.os.Looper
import app.nimbule.data.MusicPublisher
import app.nimbule.widgets.WallpaperDayPartScheduler
import app.nimbule.widgets.WidgetRefresh
import app.nimbule.workers.CalendarRefreshWorker
import app.nimbule.workers.WeatherRefreshWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NimbuleApp : Application() {
    override fun onCreate() {
        super.onCreate()
        WeatherRefreshWorker.enqueue(this)
        CalendarRefreshWorker.enqueue(this)
        WallpaperManager.getInstance(this).addOnColorsChangedListener(
            { _, _ -> WidgetRefresh.all(this@NimbuleApp) },
            Handler(Looper.getMainLooper()),
        )
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            MusicPublisher.pushNow(this@NimbuleApp, force = true)
            WallpaperDayPartScheduler.runNow(this@NimbuleApp, force = true)
            WallpaperDayPartScheduler.schedule(this@NimbuleApp)
        }
    }
}
