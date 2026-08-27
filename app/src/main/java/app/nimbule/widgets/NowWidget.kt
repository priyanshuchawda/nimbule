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
import androidx.glance.layout.ContentScale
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
import app.nimbule.data.AudioDeviceReader
import app.nimbule.data.CalendarRepository
import app.nimbule.data.ContextualCopy
import app.nimbule.data.MusicArtStore
import app.nimbule.data.MusicFormatter
import app.nimbule.data.MusicRepository
import app.nimbule.data.MusicTransport
import app.nimbule.data.NowMoment
import app.nimbule.data.NowMomentPicker
import app.nimbule.data.WeatherFormatter
import app.nimbule.data.WeatherRepository
import app.nimbule.data.WhatsAppPreviewParser
import app.nimbule.data.WhatsAppRepository
import app.nimbule.ui.WallpaperTone
import java.util.Calendar

/**
 * Nimbule Context — one morphing card: idle / music / message / next / device / briefing.
 * Left-aligned Pixel At-a-Glance energy + glass when content needs a surface.
 */
class NowWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val track = MusicRepository(context).latest()
        val whatsappRaw = WhatsAppRepository(context).latest()
        if (whatsappRaw != null && WhatsAppPreviewParser.isOwnMessage(whatsappRaw.sender, whatsappRaw.body)) {
            WhatsAppRepository(context).clear()
        }
        val whatsapp = whatsappRaw?.takeUnless {
            WhatsAppPreviewParser.isOwnMessage(it.sender, it.body)
        }
        val calendar = CalendarRepository(context).latestItems()
        val weather = WeatherRepository(context).latest()
        val device = AudioDeviceReader.connectedHeadset(context)
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val moment = NowMomentPicker.pick(
            track = track,
            whatsapp = whatsapp,
            calendarItems = calendar,
            nowEpochMs = System.currentTimeMillis(),
            hour24 = hour,
            device = device,
        )
        val tones = WallpaperTone.resolve(context)
        val density = context.resources.displayMetrics.density
        val weatherTemp = weather?.let { WeatherFormatter.tempLabel(it.temperatureC) }
        val weatherGlyph = when (val code = weather?.weatherCode) {
            null -> "·"
            in 0..1 -> "☀"
            in 2..3 -> "☁"
            else -> if (code in 51..67 || code in 80..82) "🌧" else "🌤"
        }
        val art = MusicArtStore.load(context)

        // Taller for music / briefing; compact for idle / message / next
        val tall = moment is NowMoment.Music || moment is NowMoment.Briefing
        val w = (320 * density).toInt().coerceIn(340, 1000)
        val h = ((if (tall) 110 else 78) * density).toInt().coerceIn(150, 420)
        val corner = 28 * density
        val bg = WidgetSurfaceFactory.glassCard(tones.glass, tones.glassBorder, w, h, corner)
        val weatherDisc = WidgetSurfaceFactory.weatherGlassDisc(
            size = (48 * density).toInt(),
            fillArgb = tones.weatherGlass,
            borderArgb = tones.glassBorder,
            accentArgb = tones.accent,
        )

        provideContent {
            GlanceTheme {
                when (moment) {
                    is NowMoment.Music -> ContextMusic(moment, bg, tones, art)
                    is NowMoment.Message -> ContextMessage(moment, bg, tones)
                    is NowMoment.Next -> ContextNext(moment, bg, tones, weatherDisc, weatherTemp, weatherGlyph)
                    is NowMoment.Device -> ContextDevice(moment, bg, tones)
                    is NowMoment.Briefing -> ContextBriefing(moment, bg, tones)
                    is NowMoment.Idle -> ContextIdle(moment, bg, tones, weatherDisc, weatherTemp, weatherGlyph)
                }
            }
        }
    }
}

@Composable
private fun ContextIdle(
    moment: NowMoment.Idle,
    background: Bitmap,
    tones: WallpaperTone.Tones,
    weatherDisc: Bitmap,
    weatherTemp: String?,
    weatherGlyph: String,
) {
    GlanceRowCard(background, height = 76.dp) {
        Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                Title(moment.title, tones)
                Spacer(GlanceModifier.height(4.dp))
                Sub(moment.subtitle, tones)
            }
            WeatherChip(weatherDisc, weatherTemp, weatherGlyph, tones)
        }
    }
}

@Composable
private fun ContextNext(
    moment: NowMoment.Next,
    background: Bitmap,
    tones: WallpaperTone.Tones,
    weatherDisc: Bitmap,
    weatherTemp: String?,
    weatherGlyph: String,
) {
    val now = System.currentTimeMillis()
    GlanceRowCard(background, height = 76.dp) {
        Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                Meta(moment.urgencyLabel, tones)
                Spacer(GlanceModifier.height(3.dp))
                Title(moment.item.title, tones)
                Spacer(GlanceModifier.height(3.dp))
                Sub(ContextualCopy.nextSubtitle(moment.item, now), tones)
            }
            WeatherChip(weatherDisc, weatherTemp, weatherGlyph, tones)
        }
    }
}

@Composable
private fun ContextMessage(moment: NowMoment.Message, background: Bitmap, tones: WallpaperTone.Tones) {
    val p = moment.preview
    val now = System.currentTimeMillis()
    GlanceRowCard(background, height = 78.dp) {
        Column(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Title(p.sender, tones)
            Spacer(GlanceModifier.height(4.dp))
            Sub("💬 ${p.body}", tones)
            Spacer(GlanceModifier.height(3.dp))
            Meta("WhatsApp · ${ContextualCopy.relativeAgo(p.postedAtEpochMs, now)}", tones)
        }
    }
}

@Composable
private fun ContextDevice(moment: NowMoment.Device, background: Bitmap, tones: WallpaperTone.Tones) {
    GlanceRowCard(background, height = 72.dp) {
        Column(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Title(moment.device.headline(), tones)
            Spacer(GlanceModifier.height(4.dp))
            Sub(moment.device.detailLine(), tones)
        }
    }
}

@Composable
private fun ContextBriefing(moment: NowMoment.Briefing, background: Bitmap, tones: WallpaperTone.Tones) {
    GlanceRowCard(background, height = 108.dp) {
        Column(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Title(moment.title, tones)
            Spacer(GlanceModifier.height(3.dp))
            Sub(moment.subtitle, tones)
            moment.lines.take(2).forEach { line ->
                Spacer(GlanceModifier.height(2.dp))
                Meta(line, tones)
            }
        }
    }
}

@Composable
private fun ContextMusic(
    moment: NowMoment.Music,
    background: Bitmap,
    tones: WallpaperTone.Tones,
    art: Bitmap?,
) {
    val track = moment.track
    val playIcon = if (track.isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play
    Box(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(112.dp)
            .padding(start = 8.dp, end = 20.dp)
            .cornerRadius(28.dp)
            .background(ImageProvider(background))
            .padding(12.dp),
    ) {
        Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            if (art != null) {
                Image(
                    provider = ImageProvider(art),
                    contentDescription = "Art",
                    modifier = GlanceModifier.size(72.dp).cornerRadius(16.dp),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    modifier = GlanceModifier.size(72.dp).cornerRadius(16.dp)
                        .background(ImageProvider(R.drawable.bg_art_rounded)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("♪", style = TextStyle(fontSize = 28.sp, color = ColorProvider(Color(tones.accent), Color(tones.accent))))
                }
            }
            Spacer(GlanceModifier.width(12.dp))
            Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                Title(MusicFormatter.line1(track), tones)
                Spacer(GlanceModifier.height(3.dp))
                Sub(
                    track.artist.ifBlank { MusicFormatter.friendlyAppLabel(track.appLabel) },
                    tones,
                )
                Spacer(GlanceModifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_media_prev),
                        contentDescription = "Prev",
                        modifier = GlanceModifier.size(32.dp).clickable(actionRunCallback<MusicPrevAction>()),
                    )
                    Spacer(GlanceModifier.width(8.dp))
                    Image(
                        provider = ImageProvider(playIcon),
                        contentDescription = "Play",
                        modifier = GlanceModifier.size(36.dp).clickable(actionRunCallback<MusicPlayPauseAction>()),
                    )
                    Spacer(GlanceModifier.width(8.dp))
                    Image(
                        provider = ImageProvider(R.drawable.ic_media_next),
                        contentDescription = "Next",
                        modifier = GlanceModifier.size(32.dp).clickable(actionRunCallback<MusicNextAction>()),
                    )
                }
            }
        }
    }
}

@Composable
private fun GlanceRowCard(
    background: Bitmap,
    height: androidx.compose.ui.unit.Dp,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(height)
            .padding(start = 6.dp, end = 14.dp)
            .cornerRadius(28.dp)
            .background(ImageProvider(background))
            .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
    ) {
        content()
    }
}

@Composable
private fun Title(text: String, tones: WallpaperTone.Tones) {
    Text(
        text = text,
        maxLines = 1,
        style = TextStyle(
            color = ColorProvider(Color(tones.ink), Color(tones.ink)),
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
        ),
    )
}

@Composable
private fun Sub(text: String, tones: WallpaperTone.Tones) {
    Text(
        text = text,
        maxLines = 1,
        style = TextStyle(
            color = ColorProvider(Color(tones.inkMuted), Color(tones.inkMuted)),
            fontSize = 12.sp,
        ),
    )
}

@Composable
private fun Meta(text: String, tones: WallpaperTone.Tones) {
    Text(
        text = text,
        maxLines = 1,
        style = TextStyle(
            color = ColorProvider(Color(tones.accent), Color(tones.accent)),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
        ),
    )
}

@Composable
private fun WeatherChip(
    weatherDisc: Bitmap,
    weatherTemp: String?,
    weatherGlyph: String,
    tones: WallpaperTone.Tones,
) {
    Box(modifier = GlanceModifier.size(48.dp), contentAlignment = Alignment.Center) {
        Image(provider = ImageProvider(weatherDisc), contentDescription = "Weather", modifier = GlanceModifier.fillMaxSize())
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(weatherGlyph, style = TextStyle(fontSize = 9.sp, color = ColorProvider(Color(tones.ink), Color(tones.ink))))
            Text(
                weatherTemp ?: "—°",
                style = TextStyle(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = ColorProvider(Color(tones.ink), Color(tones.ink)),
                ),
            )
        }
    }
}

class NowWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NowWidget()
}

class NowRefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        NowWidget().updateAll(context)
    }
}
