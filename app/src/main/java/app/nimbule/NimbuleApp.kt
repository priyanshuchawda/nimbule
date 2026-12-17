package app.nimbule

import android.app.Application
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Handler
import android.os.Looper
import app.nimbule.M1Trace
import app.nimbule.data.WallpaperScheduleStore
import app.nimbule.data.LatestPhotoReader
import app.nimbule.data.MusicArtLoader
import app.nimbule.data.MusicArtStore
import app.nimbule.ui.WallpaperMutationPolicy
import app.nimbule.widgets.ClockTicker
import app.nimbule.widgets.AnalogScallopClockRenderer
import app.nimbule.widgets.BusLineCache
import app.nimbule.widgets.MusicTicker
import app.nimbule.widgets.PolaroidReceiver
import app.nimbule.widgets.WallpaperDayPartScheduler
import app.nimbule.widgets.WidgetRefresh
import app.nimbule.widgets.WidgetRefreshReason
import app.nimbule.widgets.applicationInitializationReasons
import app.nimbule.workers.CalendarRefreshWorker
import app.nimbule.workers.WeatherRefreshWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NimbuleApp : Application() {
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Android 14+ no longer sends the legacy running-low/critical levels.
        // Retain the cache through UI_HIDDEN; clear it once the process enters the background LRU.
        if (NimbuleDiagnostics.shouldTrimRebuildableCaches(level)) {
            val cachedBitmapBytesDropped = LatestPhotoReader.trimMemory().toLong() +
                MusicArtLoader.trimMemory() +
                MusicArtStore.trimMemory() +
                BusLineCache.trimMemory() +
                AnalogScallopClockRenderer.trimMemory()
            NimbuleDiagnostics.logBackgroundTrim(level, cachedBitmapBytesDropped)
        }
    }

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
        val hasMusicWidget = MusicTicker.attach(this)
        val hasPolaroidWidget = AppWidgetManager.getInstance(this)
            .getAppWidgetIds(ComponentName(this, PolaroidReceiver::class.java))
            .isNotEmpty()
        applicationInitializationReasons(hasPolaroidWidget, hasMusicWidget).forEach { reason ->
            WidgetRefresh.request(this, reason)
        }
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            val store = WallpaperScheduleStore(this@NimbuleApp)
            if (!WallpaperMutationPolicy.shouldReconcileOnStartup(
                    automaticWallpaperEnabled = store.autoEnabled(),
                    manualOverride = store.manualOverride(),
                )
            ) {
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
