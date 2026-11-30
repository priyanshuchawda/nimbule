package app.nimbule.widgets

import android.content.Context
import androidx.glance.appwidget.updateAll
import app.nimbule.M1Trace
import app.nimbule.data.BusPlaceStore
import app.nimbule.data.MusicPublisher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object WidgetRefresh {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    fun all(context: Context) {
        M1Trace.section("WidgetRefresh.all") {
        val app = context.applicationContext
        job?.cancel()
        AnalogScallopClockRenderer.invalidate()
        ClockTicker.showNow(app, force = true)
        ClockTicker.schedule(app)
        BusLineCache.invalidate()
        BusLineFastPush.show(app, BusPlaceStore.get(app))
        PolaroidFastPush.show(app, shuffle = false)
        job = scope.launch {
            M1Trace.asyncSpan("WidgetRefresh.glanceFanout") {
                delay(450)
                GlanceCapsuleWidget().updateAll(app)
                MusicPublisher.pushNow(app, force = true)
                MusicPosterWidget().updateAll(app)
                MusicRichWidget().updateAll(app)
                NowWidget().updateAll(app)
                WeatherBubbleWidget().updateAll(app)
            }
        }
        }
    }
}
