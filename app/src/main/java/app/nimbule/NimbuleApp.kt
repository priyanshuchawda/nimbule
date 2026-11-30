package app.nimbule

import android.app.Application
import android.app.WallpaperManager
import android.os.Handler
import android.os.Looper
import app.nimbule.M1Trace
import app.nimbule.data.WallpaperScheduleStore
import app.nimbule.ui.DayPart
import app.nimbule.ui.WallpaperDayPartEngine
import app.nimbule.widgets.ClockTicker
import app.nimbule.widgets.MusicTicker
import app.nimbule.widgets.WallpaperDayPartScheduler
import app.nimbule.widgets.WidgetRefresh
import app.nimbule.widgets.WidgetRefreshReason
import app.nimbule.workers.CalendarRefreshWorker
import app.nimbule.workers.WeatherRefreshWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NimbuleApp : Application() {
    override fun onCreate() {
        super.onCreate()
        M1Trace.initialize(this)
        WeatherRefreshWorker.enqueuePeriodic(this)
        CalendarRefreshWorker.enqueuePeriodic(this)
        WallpaperManager.getInstance(this).addOnColorsChangedListener(
            { _, _ ->
                M1Trace.section("Wallpaper.colorsChanged") {
                    WidgetRefresh.request(
                        this@NimbuleApp,
                        WidgetRefreshReason.WALLPAPER_COLORS_CHANGED,
                    )
                }
            },
            Handler(Looper.getMainLooper()),
        )
        ClockTicker.attach(this)
        MusicTicker.attach(this)
        WidgetRefresh.request(this, WidgetRefreshReason.APPLICATION_INITIALIZATION)
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            val store = WallpaperScheduleStore(this@NimbuleApp)
            if (store.pinSunsetDefault()) {
                WallpaperDayPartScheduler.cancel(this@NimbuleApp)
                WallpaperDayPartEngine.applyPartNow(this@NimbuleApp, DayPart.SUNSET)
            } else if (!store.autoEnabled()) {
                WallpaperDayPartScheduler.cancel(this@NimbuleApp)
            } else {
                // Reconcile only when the active day-part is stale; process starts can be caused
                // by widget/receiver work and should not reapply the same wallpaper each time.
                WallpaperDayPartScheduler.runNow(this@NimbuleApp)
                WallpaperDayPartScheduler.schedule(this@NimbuleApp)
            }
        }
    }
}
