package app.nimbule.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.nimbule.data.WeatherFormatter
import app.nimbule.data.WeatherRepository
import app.nimbule.ui.WallpaperTone

/** Tiny floating weather disc — environmental detail, not a hero widget. */
class WeatherBubbleWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val weather = WeatherRepository(context).latest()
        val tones = WallpaperTone.resolve(context)
        val density = context.resources.displayMetrics.density
        val size = (64 * density).toInt()
        val disc = WidgetSurfaceFactory.weatherGlassDisc(
            size = size,
            fillArgb = tones.weatherGlass,
            borderArgb = tones.glassBorder,
            accentArgb = tones.accent,
        )
        val temp = weather?.let { WeatherFormatter.tempLabel(it.temperatureC) } ?: "—°"
        val code = weather?.weatherCode
        val glyph = when {
            code == null -> "·"
            code in 0..1 -> "☀"
            code in 2..3 -> "☁"
            code in 51..67 || code in 80..82 -> "🌧"
            else -> "🌤"
        }
        provideContent {
            GlanceTheme {
                WeatherBubbleContent(disc, temp, glyph, tones)
            }
        }
    }
}

@Composable
private fun WeatherBubbleContent(
    disc: android.graphics.Bitmap,
    temp: String,
    glyph: String,
    tones: WallpaperTone.Tones,
) {
    Box(
        modifier = GlanceModifier.size(64.dp),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(disc),
            contentDescription = "Weather",
            modifier = GlanceModifier.fillMaxSize(),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = glyph,
                style = TextStyle(
                    color = ColorProvider(Color(tones.ink), Color(tones.ink)),
                    fontSize = 11.sp,
                ),
            )
            Text(
                text = temp,
                style = TextStyle(
                    color = ColorProvider(Color(tones.ink), Color(tones.ink)),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
        }
    }
}

class WeatherBubbleReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeatherBubbleWidget()
}
