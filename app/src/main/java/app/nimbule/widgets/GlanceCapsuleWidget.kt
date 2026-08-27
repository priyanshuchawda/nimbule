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
        val w = (340 * density).toInt().coerceIn(380, 1100)
        val h = (78 * density).toInt().coerceIn(160, 340)
        val corner = 26 * density
        val bg = WidgetSurfaceFactory.glassCard(tones.glass, tones.glassBorder, w, h, corner)
        val titleBmp = WidgetType.label(
            context = context,
            text = page.title,
            sizePx = 17.5f * density, // Inter Medium — geometric, not rounded system UI
            colorArgb = tones.ink,
            mediumWeight = true,
            maxWidthPx = (w * 0.62f).toInt(),
        )
        val glyph = when (page.kind) {
            GlancePageKind.WHATSAPP -> "💬"
            GlancePageKind.BIRTHDAY -> "🎂"
            GlancePageKind.REMINDER -> "📅"
            GlancePageKind.WEATHER -> "🌤"
            GlancePageKind.GREETING -> "✨"
            GlancePageKind.FALLBACK -> "•"
        }
        val subBmp = WidgetType.label(
            context = context,
            text = "$glyph  ${page.subtitle}",
            sizePx = 12.5f * density,
            colorArgb = tones.inkMuted,
            mediumWeight = false,
            maxWidthPx = (w * 0.62f).toInt(),
        )
        val weatherDisc = WidgetSurfaceFactory.weatherGlassDisc(
            size = (52 * density).toInt(),
            fillArgb = tones.weatherGlass,
            borderArgb = tones.glassBorder,
            accentArgb = tones.accent,
        )
        provideContent {
            GlanceTheme {
                CapsuleContent(
                    page = page,
                    background = bg,
                    titleBmp = titleBmp,
                    subBmp = subBmp,
                    weatherDisc = weatherDisc,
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
    titleBmp: Bitmap,
    subBmp: Bitmap,
    weatherDisc: Bitmap,
    tones: WallpaperTone.Tones,
    pageCount: Int,
) {
    val badge = page.weatherTempLabel ?: "—°"

    // Outer inset ≈ 92% width feel inside a 4-wide cell
    Box(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(84.dp)
            .padding(start = 6.dp, end = 10.dp, top = 4.dp, bottom = 2.dp),
    ) {
        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(26.dp)
                .background(ImageProvider(background))
                .padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp)
                .clickable(actionRunCallback<CycleGlancePageAction>()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    provider = ImageProvider(titleBmp),
                    contentDescription = page.title,
                    modifier = GlanceModifier.fillMaxWidth(),
                )
                Spacer(modifier = GlanceModifier.height(4.dp))
                Image(
                    provider = ImageProvider(subBmp),
                    contentDescription = page.subtitle,
                    modifier = GlanceModifier.fillMaxWidth(),
                )
            }
            if (pageCount > 1) {
                Image(
                    provider = ImageProvider(R.drawable.ic_more_vert),
                    contentDescription = "Next glance page",
                    modifier = GlanceModifier
                        .size(26.dp)
                        .clickable(actionRunCallback<CycleGlancePageAction>()),
                )
            }
            Spacer(modifier = GlanceModifier.width(6.dp))
            Box(
                modifier = GlanceModifier.size(52.dp),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(weatherDisc),
                    contentDescription = "Weather",
                    modifier = GlanceModifier.fillMaxSize(),
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "☀",
                        style = TextStyle(
                            color = ColorProvider(day = Color(tones.onAccent), night = Color(tones.onAccent)),
                            fontSize = 9.sp,
                        ),
                    )
                    Text(
                        text = badge,
                        style = TextStyle(
                            color = ColorProvider(day = Color(tones.ink), night = Color(tones.ink)),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                }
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
