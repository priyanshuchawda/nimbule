package app.nimbule.widgets

import android.content.Context
import androidx.glance.appwidget.updateAll
import app.nimbule.data.MusicPublisher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object WidgetRefresh {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun all(context: Context) {
        val app = context.applicationContext
        scope.launch {
            GlanceCapsuleWidget().updateAll(app)
            MusicPublisher.pushNow(app, force = true)
            ScallopClockWidget().updateAll(app)
            NowWidget().updateAll(app)
            WeatherBubbleWidget().updateAll(app)
        }
    }
}
