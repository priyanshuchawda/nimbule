package app.nimbule.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.nimbule.R
import app.nimbule.data.CalendarRepository
import app.nimbule.data.GlancePage
import app.nimbule.data.GlancePageAssembler
import app.nimbule.data.GlancePageRanker
import app.nimbule.data.WeatherRepository
import app.nimbule.data.WhatsAppRepository
import app.nimbule.ui.NimbulePalette
import java.util.Calendar

class GlanceCapsuleWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val weather = WeatherRepository(context).latest()
        val whatsapp = WhatsAppRepository(context).latest()
        val calendarRepo = CalendarRepository(context)
        val calendarItems = calendarRepo.latestItems()
        val eventCount = calendarRepo.todayCount()
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val pages = GlancePageAssembler.assemble(
            displayName = "Priyanshu",
            hour24 = hour,
            weather = weather,
            whatsapp = whatsapp,
            nowEpochMs = System.currentTimeMillis(),
            eventCount = eventCount,
            calendarItems = calendarItems,
        )
        val primary = GlancePageRanker.pickPrimary(pages)
        provideContent {
            GlanceTheme {
                CapsuleContent(page = primary)
            }
        }
    }
}

@Composable
private fun CapsuleContent(page: GlancePage) {
    val badge = page.weatherTempLabel ?: "—°"

    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(72.dp)
            .cornerRadius(36.dp)
            .background(ImageProvider(R.drawable.bg_capsule))
            .padding(start = 18.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = page.title,
                style = TextStyle(
                    // Fixed ink for day+night — light capsule stays readable on dark MIUI wallpapers
                    color = ColorProvider(day = NimbulePalette.ink, night = NimbulePalette.ink),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
            Spacer(modifier = GlanceModifier.height(2.dp))
            Text(
                text = page.subtitle,
                style = TextStyle(
                    color = ColorProvider(day = NimbulePalette.inkMuted, night = NimbulePalette.inkMuted),
                    fontSize = 12.sp,
                ),
                maxLines = 1,
            )
        }
        Spacer(modifier = GlanceModifier.width(8.dp))
        Box(
            modifier = GlanceModifier.size(52.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                provider = ImageProvider(R.drawable.bg_scallop_badge),
                contentDescription = "Weather badge",
                modifier = GlanceModifier.fillMaxSize(),
            )
            Text(
                text = badge,
                style = TextStyle(
                    color = ColorProvider(day = NimbulePalette.onTeal, night = NimbulePalette.onTeal),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
    }
}

class GlanceCapsuleReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlanceCapsuleWidget()
}
