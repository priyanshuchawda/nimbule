package app.nimbule.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.size
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.nimbule.data.WeatherFormatter
import app.nimbule.data.WeatherRepository

/** Tiny floating weather disc — environmental detail, not a hero widget. */
class WeatherBubbleWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val weather = WeatherRepository(context).latest()
        val temp = weather?.let { WeatherFormatter.tempLabel(it.temperatureC) } ?: "—°"
        val code = weather?.weatherCode
        provideContent {
            GlanceTheme {
                WeatherBubbleContent(temp, weatherGlyph(code))
            }
        }
    }
}

@Composable
private fun WeatherBubbleContent(
    temp: String,
    glyph: String,
) {
    val surface = ColorProvider(Color(0xFFB8CCD8), Color(0xFF344653))
    val ink = ColorProvider(Color(0xFF233947), Color(0xFFD8E8F0))
    Box(
        modifier = GlanceModifier.size(64.dp)
            .cornerRadius(32.dp)
            .background(surface)
            .padding(5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = GlanceModifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = glyph,
                style = TextStyle(
                    color = ink,
                    fontSize = 21.sp,
                ),
            )
            Text(
                text = temp,
                style = TextStyle(
                    color = ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
        }
    }
}

private fun weatherGlyph(code: Int?): String = when {
    code == null -> "·"
    code == 0 -> "☼"
    code == 1 -> "◔"
    code in 2..3 -> "☁"
    code in 51..67 || code in 80..82 -> "☂"
    code in 95..99 -> "ϟ"
    else -> "☁"
}

class WeatherBubbleReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeatherBubbleWidget()
}
