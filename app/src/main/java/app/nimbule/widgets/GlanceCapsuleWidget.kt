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
import app.nimbule.data.NimbuleTime
import app.nimbule.data.WeatherRepository
import app.nimbule.data.WhatsAppPreviewParser
import app.nimbule.data.WhatsAppRepository
import app.nimbule.ui.WallpaperTone

/** Contextual glance capsule — momentary greeting / next / messages. */
class GlanceCapsuleWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val weather = WeatherRepository(context).latest()
        val whatsappRaw = WhatsAppRepository(context).latest()
        if (whatsappRaw != null && WhatsAppPreviewParser.isOwnMessage(whatsappRaw.sender, whatsappRaw.body)) {
            WhatsAppRepository(context).clear()
        }
        val whatsapp = whatsappRaw?.takeUnless {
            WhatsAppPreviewParser.isOwnMessage(it.sender, it.body)
        }
        val calendarRepo = CalendarRepository(context)
        val pages = GlancePageAssembler.assemble(
            displayName = "Priyanshu",
            hour24 = NimbuleTime.hour24(),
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
        val widthKind = widthFor(page.kind)
        val w = (300 * density).toInt().coerceIn(320, 1000)
        val h = (68 * density).toInt().coerceIn(130, 280)
        val corner = 22 * density
        val bg = WidgetSurfaceFactory.glassCard(tones.glass, tones.glassBorder, w, h, corner)
        val accent = accentFor(page.kind, tones)
        val glyphDisc = WidgetSurfaceFactory.accentDisc(
            size = (40 * density).toInt(),
            fillArgb = tones.glass,
            accentArgb = accent,
            borderArgb = tones.glassBorder,
        )
        val titleBmp = WidgetType.label(
            context = context,
            text = page.title,
            sizePx = 16.5f * density,
            colorArgb = tones.ink,
            mediumWeight = true,
            maxWidthPx = (w * 0.72f).toInt(),
        )
        val subBmp = WidgetType.label(
            context = context,
            text = page.subtitle,
            sizePx = 12f * density,
            colorArgb = tones.inkMuted,
            mediumWeight = false,
            maxWidthPx = (w * 0.72f).toInt(),
        )
        provideContent {
            GlanceTheme {
                CapsuleContent(
                    page = page,
                    background = bg,
                    titleBmp = titleBmp,
                    subBmp = subBmp,
                    pageCount = pageCount,
                    glyphDisc = glyphDisc,
                    glyph = glyphFor(page.kind),
                    tones = tones,
                    widthKind = widthKind,
                )
            }
        }
    }
}

private fun widthFor(kind: GlancePageKind): ContextWidth = when (kind) {
    GlancePageKind.GREETING, GlancePageKind.FALLBACK -> ContextWidth.Greeting
    GlancePageKind.WHATSAPP -> ContextWidth.Message
    GlancePageKind.REMINDER, GlancePageKind.BIRTHDAY -> ContextWidth.Now
    GlancePageKind.WEATHER -> ContextWidth.Now
}

private fun accentFor(kind: GlancePageKind, tones: WallpaperTone.Tones): Int = when (kind) {
    GlancePageKind.WHATSAPP -> ContextLayout.WHATSAPP_ACCENT
    GlancePageKind.REMINDER, GlancePageKind.BIRTHDAY -> ContextLayout.CALENDAR_ACCENT
    GlancePageKind.WEATHER -> tones.accent
    else -> tones.accentSoft
}

private fun glyphFor(kind: GlancePageKind): String? = when (kind) {
    GlancePageKind.WHATSAPP -> "💬"
    GlancePageKind.REMINDER, GlancePageKind.BIRTHDAY -> "📅"
    GlancePageKind.WEATHER -> "🌤"
    else -> null
}

@Composable
private fun CapsuleContent(
    page: GlancePage,
    background: Bitmap,
    titleBmp: Bitmap,
    subBmp: Bitmap,
    pageCount: Int,
    glyphDisc: Bitmap,
    glyph: String?,
    tones: WallpaperTone.Tones,
    widthKind: ContextWidth,
) {
    Box(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(72.dp)
            .padding(
                start = ContextLayout.startPad(widthKind),
                end = ContextLayout.endPad(widthKind),
                top = 4.dp,
                bottom = 2.dp,
            ),
    ) {
        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(ContextLayout.corner())
                .background(ImageProvider(background))
                .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)
                .clickable(actionRunCallback<CycleGlancePageAction>()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (glyph != null) {
                Box(modifier = GlanceModifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Image(provider = ImageProvider(glyphDisc), contentDescription = null, modifier = GlanceModifier.fillMaxSize())
                    Text(
                        glyph,
                        style = TextStyle(
                            fontSize = 14.sp,
                            color = ColorProvider(Color(tones.ink), Color(tones.ink)),
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                }
                Spacer(GlanceModifier.width(10.dp))
            }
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
                        .size(22.dp)
                        .clickable(actionRunCallback<CycleGlancePageAction>()),
                )
            }
            Spacer(modifier = GlanceModifier.width(2.dp))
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
            hour24 = NimbuleTime.hour24(),
            weather = weather,
            whatsapp = whatsapp,
            nowEpochMs = System.currentTimeMillis(),
            eventCount = calendarRepo.todayCount(),
            calendarItems = calendarRepo.latestItems(),
        )
        val count = GlancePageRanker.orderedForCarousel(pages).size
        GlanceCarouselStore(context).cycle(count)
        GlanceCapsuleWidget().updateAll(context)
        NowWidget().updateAll(context)
    }
}
