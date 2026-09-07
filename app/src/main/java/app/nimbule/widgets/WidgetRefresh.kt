package app.nimbule.widgets

import android.content.Context
import androidx.glance.appwidget.updateAll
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
        val app = context.applicationContext
        job?.cancel()
        ClockTicker.showNow(app)
        ClockTicker.schedule(app)
        PolaroidFastPush.show(app, shuffle = false)
        job = scope.launch {
            delay(450)
            GlanceCapsuleWidget().updateAll(app)
            MusicPublisher.pushNow(app, force = true)
            MusicPosterWidget().updateAll(app)
            NowWidget().updateAll(app)
            WeatherBubbleWidget().updateAll(app)
        }
    }
}
