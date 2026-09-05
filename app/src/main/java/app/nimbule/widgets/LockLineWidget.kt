package app.nimbule.widgets

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.width
import app.nimbule.data.CalendarRepository
import app.nimbule.data.LockLineCopy
import app.nimbule.data.MusicRepository
import app.nimbule.data.WeatherRepository
import app.nimbule.ui.WallpaperTone
import kotlinx.coroutines.launch

class LockLineWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val density = context.resources.displayMetrics.density
        val width = (340f * density).toInt().coerceIn(480, 1200)
        val height = (48f * density).toInt().coerceIn(80, 180)
        val line = LockLineCopy.compose(
            weather = WeatherRepository(context).latest(),
            items = CalendarRepository(context).latestItems(),
            track = MusicRepository(context).latest(),
        )
        val tones = WallpaperTone.resolve(context)
        val bitmap = LockLineRenderer.render(
            context = context,
            line = line,
            width = width,
            height = height,
            fillArgb = tones.glance.pill,
            inkArgb = tones.glance.ink,
        )
        provideContent {
            GlanceTheme {
                LockLineContent(bitmap)
            }
        }
    }
}

@Composable
private fun LockLineContent(bitmap: android.graphics.Bitmap) {
    Box(
        modifier = GlanceModifier
            .width(320.dp)
            .height(48.dp)
            .fillMaxSize(),
    ) {
        Image(
            provider = ImageProvider(bitmap),
            contentDescription = "Nimbule lock line",
            modifier = GlanceModifier.fillMaxSize(),
        )
    }
}

class LockLineReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LockLineWidget()

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_SCREEN_ON,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            -> {
                ClockTicker.scope.launch {
                    LockLineWidget().updateAll(context.applicationContext)
                }
            }
        }
    }
}
