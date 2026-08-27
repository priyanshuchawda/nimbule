package app.nimbule.widgets

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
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
import app.nimbule.data.GlanceCarouselStore
import app.nimbule.data.GlancePage
import app.nimbule.data.GlancePageAssembler
import app.nimbule.data.GlancePageKind
import app.nimbule.data.GlancePageRanker
import app.nimbule.data.WeatherRepository
import app.nimbule.data.WhatsAppRepository
import app.nimbule.ui.WallpaperTone
import java.util.Calendar

class GlanceCapsuleWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val weather = WeatherRepository(context).latest()
        val whatsapp = WhatsAppRepository(context).latest()
        val calendarRepo = CalendarRepository(context)
        val pages = GlancePageAssembler.assemble(
            displayName = "Priyanshu",
            hour24 = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
            weather = weather,
            whatsapp = whatsapp,
            nowEpochMs = System.currentTimeMillis(),
            eventCount = calendarRepo.todayCount(),
            calendarItems = calendarRepo.latestItems(),
        )
        val page = GlanceCarouselStore(context).pick(pages)
        val pageCount = GlancePageRanker.orderedForCarousel(pages).size
        val tones = WallpaperTone.resolve(context)
        val density = context.resources.displayMetrics.density
        val w = (360 * density).toInt().coerceIn(400, 1200)
        val h = (80 * density).toInt().coerceIn(180, 360)
        val bg = WidgetSurfaceFactory.glassPill(tones.glass, tones.glassBorder, w, h, 40 * density)
        provideContent {
            GlanceTheme {
                CapsuleContent(
                    page = page,
                    background = bg,
                    tones = tones,
                    pageCount = pageCount,
                )
            }
        }
    }
}

@Composable
private fun CapsuleContent(
    page: GlancePage,
    background: Bitmap,
    tones: WallpaperTone.Tones,
    pageCount: Int,
) {
    val badge = page.weatherTempLabel ?: "—°"
    val glyph = when (page.kind) {
        GlancePageKind.WHATSAPP -> "💬"
        GlancePageKind.BIRTHDAY -> "🎂"
        GlancePageKind.REMINDER -> "📅"
        GlancePageKind.WEATHER -> "🌤"
        GlancePageKind.GREETING -> "✨"
        GlancePageKind.FALLBACK -> "•"
    }
    val ink = Color(tones.ink)
    val muted = Color(tones.inkMuted)

    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(80.dp)
            .cornerRadius(40.dp)
            .background(ImageProvider(background))
            .padding(start = 18.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)
            .clickable(actionRunCallback<CycleGlancePageAction>()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = page.title,
                style = TextStyle(
                    color = ColorProvider(day = ink, night = ink),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
            Spacer(modifier = GlanceModifier.height(3.dp))
            Text(
                text = "$glyph  ${page.subtitle}",
                style = TextStyle(
                    color = ColorProvider(day = muted, night = muted),
                    fontSize = 12.sp,
                ),
                maxLines = 1,
            )
        }
        if (pageCount > 1) {
            Image(
                provider = ImageProvider(R.drawable.ic_more_vert),
                contentDescription = "Next glance page",
                modifier = GlanceModifier
                    .size(28.dp)
                    .clickable(actionRunCallback<CycleGlancePageAction>()),
            )
        }
        Spacer(modifier = GlanceModifier.width(4.dp))
        Box(
            modifier = GlanceModifier.size(58.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                provider = ImageProvider(R.drawable.bg_scallop_badge),
                contentDescription = "Weather",
                modifier = GlanceModifier.fillMaxSize(),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "☀",
                    style = TextStyle(
                        color = ColorProvider(day = Color(tones.onAccent), night = Color(tones.onAccent)),
                        fontSize = 10.sp,
                    ),
                )
                Text(
                    text = badge,
                    style = TextStyle(
                        color = ColorProvider(day = Color(tones.onAccent), night = Color(tones.onAccent)),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }
    }
}

class GlanceCapsuleReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlanceCapsuleWidget()
}

class CycleGlancePageAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val weather = WeatherRepository(context).latest()
        val whatsapp = WhatsAppRepository(context).latest()
        val calendarRepo = CalendarRepository(context)
        val pages = GlancePageAssembler.assemble(
            displayName = "Priyanshu",
            hour24 = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
            weather = weather,
            whatsapp = whatsapp,
            nowEpochMs = System.currentTimeMillis(),
            eventCount = calendarRepo.todayCount(),
            calendarItems = calendarRepo.latestItems(),
        )
        val count = GlancePageRanker.orderedForCarousel(pages).size
        GlanceCarouselStore(context).cycle(count)
        GlanceCapsuleWidget().updateAll(context)
    }
}
