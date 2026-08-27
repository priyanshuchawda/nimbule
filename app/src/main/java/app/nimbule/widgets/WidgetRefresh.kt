package app.nimbule.widgets

import android.content.Context
import androidx.glance.appwidget.updateAll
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
            MusicCardWidget().updateAll(app)
            ScallopClockWidget().updateAll(app)
            NowWidget().updateAll(app)
            WeatherBubbleWidget().updateAll(app)
        }
    }
}
