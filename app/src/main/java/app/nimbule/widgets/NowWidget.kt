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
import app.nimbule.data.AlbumArtPalette
import app.nimbule.data.AudioDeviceReader
import app.nimbule.data.CalendarRepository
import app.nimbule.data.ContextualCopy
import app.nimbule.data.MusicArtStore
import app.nimbule.data.MusicFormatter
import app.nimbule.data.MusicRepository
import app.nimbule.data.NowMoment
import app.nimbule.data.NowMomentPicker
import app.nimbule.data.WhatsAppPreviewParser
import app.nimbule.data.WhatsAppRepository
import app.nimbule.ui.WallpaperTone

/**
 * Nimbule Context — one morphing editorial surface (not a fat notification).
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
        val device = AudioDeviceReader.connectedHeadset(context)
        val hour = app.nimbule.data.NimbuleTime.hour24()
        val skipMusic = WidgetPlacements.hasDedicatedMusicWidget(context)
        val moment = NowMomentPicker.pick(
            track = track,
            whatsapp = whatsapp,
            calendarItems = calendar,
            nowEpochMs = System.currentTimeMillis(),
            hour24 = hour,
            device = device,
            skipMusic = skipMusic,
        )
        val tones = WallpaperTone.resolve(context)
        val density = context.resources.displayMetrics.density
        val art = MusicArtStore.load(context)

        val widthKind = when (moment) {
            is NowMoment.Idle, is NowMoment.Briefing -> ContextWidth.Greeting
            is NowMoment.Message -> ContextWidth.Message
            is NowMoment.Next -> ContextWidth.Now
            is NowMoment.Device -> ContextWidth.Device
            is NowMoment.Music -> ContextWidth.Music
        }
        val tall = moment is NowMoment.Briefing
        val w = ((if (moment is NowMoment.Music) 300 else if (tall) 300 else 280) * density).toInt().coerceIn(300, 1000)
        val h = when (moment) {
            is NowMoment.Music -> (80 * density).toInt().coerceIn(140, 320)
            else -> ((if (tall) 96 else 68) * density).toInt().coerceIn(140, 400)
        }
        val corner = 24 * density
        val musicPalette = if (moment is NowMoment.Music) AlbumArtPalette.from(art) else null
        val bg = when (moment) {
            is NowMoment.Music -> WidgetSurfaceFactory.musicGlassCard(
                glassStart = musicPalette!!.glassStart,
                glassEnd = musicPalette.glassEnd,
                borderArgb = musicPalette.border,
                width = w,
                height = h,
                cornerPx = corner,
                vibrantArgb = musicPalette.vibrant,
            )
            else -> WidgetSurfaceFactory.glassCard(tones.glass, tones.glassBorder, w, h, corner)
        }
        val accentArgb = when (moment) {
            is NowMoment.Message -> ContextLayout.WHATSAPP_ACCENT
            is NowMoment.Next -> ContextLayout.CALENDAR_ACCENT
            is NowMoment.Device -> ContextLayout.DEVICE_ACCENT
            is NowMoment.Music -> ContextLayout.MUSIC_ACCENT
            else -> tones.accentSoft
        }
        val glyphDisc = WidgetSurfaceFactory.accentDisc(
            size = (40 * density).toInt(),
            fillArgb = tones.glass,
            accentArgb = accentArgb,
            borderArgb = tones.glassBorder,
        )

        provideContent {
            GlanceTheme {
                when (moment) {
                    is NowMoment.Music -> ContextMusic(moment, bg, musicPalette!!, art, widthKind, density, context)
                    is NowMoment.Message -> ContextMessage(moment, bg, tones, glyphDisc, widthKind)
                    is NowMoment.Next -> ContextNext(moment, bg, tones, glyphDisc, widthKind)
                    is NowMoment.Device -> ContextDevice(moment, bg, tones, glyphDisc, widthKind)
                    is NowMoment.Briefing -> ContextBriefing(moment, bg, tones, widthKind)
                    is NowMoment.Idle -> ContextIdle(moment, bg, tones, widthKind)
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
    widthKind: ContextWidth,
) {
    GlanceRowCard(background, height = 68.dp, widthKind = widthKind) {
        Column(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Title(moment.title, tones)
            Spacer(GlanceModifier.height(3.dp))
            Sub(moment.subtitle, tones)
        }
    }
}

@Composable
private fun ContextNext(
    moment: NowMoment.Next,
    background: Bitmap,
    tones: WallpaperTone.Tones,
    glyphDisc: Bitmap,
    widthKind: ContextWidth,
) {
    val now = System.currentTimeMillis()
    GlanceRowCard(background, height = 68.dp, widthKind = widthKind) {
        Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            AccentGlyph(glyphDisc, "📅", tones)
            Spacer(GlanceModifier.width(10.dp))
            Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                Meta(moment.urgencyLabel, tones)
                Spacer(GlanceModifier.height(2.dp))
                Title(moment.item.title, tones)
                Spacer(GlanceModifier.height(2.dp))
                Sub(ContextualCopy.nextSubtitle(moment.item, now), tones)
            }
        }
    }
}

@Composable
private fun ContextMessage(
    moment: NowMoment.Message,
    background: Bitmap,
    tones: WallpaperTone.Tones,
    glyphDisc: Bitmap,
    widthKind: ContextWidth,
) {
    val p = moment.preview
    val now = System.currentTimeMillis()
    GlanceRowCard(background, height = 70.dp, widthKind = widthKind) {
        Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            AccentGlyph(glyphDisc, "💬", tones)
            Spacer(GlanceModifier.width(10.dp))
            Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                Title(p.sender, tones)
                Spacer(GlanceModifier.height(3.dp))
                Sub(p.body, tones)
                Spacer(GlanceModifier.height(2.dp))
                Meta("WhatsApp · ${ContextualCopy.relativeAgo(p.postedAtEpochMs, now)}", tones)
            }
        }
    }
}

@Composable
private fun ContextDevice(
    moment: NowMoment.Device,
    background: Bitmap,
    tones: WallpaperTone.Tones,
    glyphDisc: Bitmap,
    widthKind: ContextWidth,
) {
    GlanceRowCard(background, height = 64.dp, widthKind = widthKind) {
        Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            AccentGlyph(glyphDisc, "🎧", tones)
            Spacer(GlanceModifier.width(10.dp))
            Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                Title(moment.device.headline(), tones)
                Spacer(GlanceModifier.height(3.dp))
                Sub(moment.device.detailLine(), tones)
            }
        }
    }
}

@Composable
private fun ContextBriefing(moment: NowMoment.Briefing, background: Bitmap, tones: WallpaperTone.Tones, widthKind: ContextWidth) {
    GlanceRowCard(background, height = 96.dp, widthKind = widthKind) {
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
    palette: AlbumArtPalette.Colors,
    art: Bitmap?,
    widthKind: ContextWidth,
    density: Float,
    context: Context,
) {
    val track = moment.track
    val playIcon = if (track.isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play
    val artThumb = art?.let {
        val size = (52 * density).toInt()
        roundArt(it, size, 14 * density)
    }
    val maxLabel = (280 * density * 0.62f).toInt()
    val titleBmp = WidgetType.label(
        context,
        MusicFormatter.line1(track),
        16.5f * density,
        palette.ink,
        mediumWeight = true,
        maxWidthPx = maxLabel,
    )
    val subBmp = WidgetType.label(
        context,
        track.artist.ifBlank { MusicFormatter.friendlyAppLabel(track.appLabel) },
        12.5f * density,
        palette.inkMuted,
        mediumWeight = false,
        maxWidthPx = maxLabel,
    )
    val controlBmp = WidgetIcons.tinted(context, playIcon, palette.control, (34 * density).toInt())

    Box(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(80.dp)
            .padding(
                start = ContextLayout.startPad(widthKind),
                end = ContextLayout.endPad(widthKind),
            )
            .cornerRadius(ContextLayout.corner())
            .background(ImageProvider(background))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            if (artThumb != null) {
                Image(
                    provider = ImageProvider(artThumb),
                    contentDescription = "Art",
                    modifier = GlanceModifier
                        .size(52.dp)
                        .cornerRadius(14.dp)
                        .clickable(actionRunCallback<MusicPrevAction>()),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    modifier = GlanceModifier.size(52.dp).cornerRadius(14.dp)
                        .background(ImageProvider(R.drawable.bg_art_rounded)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "♪",
                        style = TextStyle(
                            fontSize = 22.sp,
                            color = ColorProvider(Color(palette.vibrant), Color(palette.vibrant)),
                        ),
                    )
                }
            }
            Spacer(GlanceModifier.width(12.dp))
            Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                Image(provider = ImageProvider(titleBmp), contentDescription = "Title", modifier = GlanceModifier.fillMaxWidth())
                Spacer(GlanceModifier.height(3.dp))
                Image(provider = ImageProvider(subBmp), contentDescription = "Artist", modifier = GlanceModifier.fillMaxWidth())
            }
            Spacer(GlanceModifier.width(8.dp))
            Image(
                provider = ImageProvider(controlBmp),
                contentDescription = "Play",
                modifier = GlanceModifier
                    .size(36.dp)
                    .clickable(actionRunCallback<MusicPlayPauseAction>()),
            )
        }
    }
}

private fun roundArt(src: Bitmap, size: Int, radius: Float): Bitmap =
    MusicArtThumb.square(src, size, radius)

@Composable
private fun GlanceRowCard(
    background: Bitmap,
    height: androidx.compose.ui.unit.Dp,
    widthKind: ContextWidth,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(height)
            .padding(
                start = ContextLayout.startPad(widthKind),
                end = ContextLayout.endPad(widthKind),
            )
            .cornerRadius(ContextLayout.corner())
            .background(ImageProvider(background))
            .padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
    ) {
        content()
    }
}

@Composable
private fun AccentGlyph(disc: Bitmap, glyph: String, tones: WallpaperTone.Tones) {
    Box(modifier = GlanceModifier.size(40.dp), contentAlignment = Alignment.Center) {
        Image(provider = ImageProvider(disc), contentDescription = null, modifier = GlanceModifier.fillMaxSize())
        Text(
            text = glyph,
            style = TextStyle(
                color = ColorProvider(Color(tones.ink), Color(tones.ink)),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

@Composable
private fun Title(text: String, tones: WallpaperTone.Tones) {
    Text(
        text = text,
        maxLines = 1,
        style = TextStyle(
            color = ColorProvider(Color(tones.ink), Color(tones.ink)),
            fontSize = 15.sp,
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

class NowWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NowWidget()
}

class NowRefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        NowWidget().updateAll(context)
    }
}
