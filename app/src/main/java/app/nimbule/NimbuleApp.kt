package app.nimbule

import android.app.Application
import android.app.WallpaperManager
import android.os.Handler
import android.os.Looper
import app.nimbule.data.MusicPublisher
import app.nimbule.data.WallpaperScheduleStore
import app.nimbule.ui.DayPart
import app.nimbule.ui.WallpaperDayPartEngine
import app.nimbule.widgets.ClockTicker
import app.nimbule.widgets.MusicTicker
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
        ClockTicker.attach(this)
        MusicTicker.attach(this)
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            MusicPublisher.pushNow(this@NimbuleApp, force = true)
            val store = WallpaperScheduleStore(this@NimbuleApp)
            if (store.pinSunsetDefault()) {
                WallpaperDayPartScheduler.cancel(this@NimbuleApp)
                WallpaperDayPartEngine.applyPartNow(this@NimbuleApp, DayPart.SUNSET)
            } else if (!store.autoEnabled()) {
                WallpaperDayPartScheduler.cancel(this@NimbuleApp)
            } else {
                WallpaperDayPartScheduler.runNow(this@NimbuleApp, force = true)
                WallpaperDayPartScheduler.schedule(this@NimbuleApp)
            }
        }
    }
}
