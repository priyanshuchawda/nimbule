package app.nimbule.widgets

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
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
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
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
import app.nimbule.data.AlbumArtPalette
import app.nimbule.data.MusicArtLoader
import app.nimbule.data.MusicArtStore
import app.nimbule.data.MusicPublisher
import app.nimbule.data.MusicSessionReader
import app.nimbule.data.MusicTransport
import app.nimbule.data.NimbuleTime
import app.nimbule.ui.WallpaperTone
import kotlinx.coroutines.launch

/**
 * Morphing home surface: HyperOS controller when music plays, clock when idle.
 */
class MusicCardWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        MusicPublisher.writeStateFor(context, id)

        val tones = WallpaperTone.resolve(context)
        val density = context.resources.displayMetrics.density
        val deviceDisc = WidgetSurfaceFactory.accentDisc(
            size = (44 * density).toInt(),
            fillArgb = tones.glass,
            accentArgb = ContextLayout.DEVICE_ACCENT,
            borderArgb = tones.glassBorder,
        )

        provideContent {
            val prefs = currentState<Preferences>()
            val mode = prefs[MusicPublisher.modeKey] ?: "bare"
            val pkg = prefs[MusicPublisher.packageKey].orEmpty()
            @Suppress("UNUSED_VARIABLE")
            val artHash = prefs[MusicPublisher.artHashKey].orEmpty()
            val title = prefs[MusicPublisher.titleKey].orEmpty()
            val art = MusicArtStore.load(context, expectedTitle = title.takeIf { it.isNotBlank() })
            val artist = prefs[MusicPublisher.artistKey].orEmpty()
            val playing = prefs[MusicPublisher.playingKey] ?: false
            val deviceName = prefs[MusicPublisher.deviceNameKey].orEmpty()
            @Suppress("UNUSED_VARIABLE")
            val revision = prefs[MusicPublisher.revisionKey] ?: 0
            val palette = AlbumArtPalette.from(art)
            val thumbPx = (72 * density).toInt()
            val artThumb = art?.let {
                MusicArtThumb.squareGlow(
                    src = it,
                    sizePx = thumbPx,
                    radiusPx = 12 * density,
                    glowArgb = palette.vibrant,
                )
            }

            val widthKind = when (mode) {
                "playing", "paused" -> ContextWidth.Music
                "device" -> ContextWidth.Device
                else -> ContextWidth.Bare
            }
            val musicMode = mode == "playing" || mode == "paused"
            val w = (920 * density).toInt().coerceIn(640, 1080)
            val h = ((if (musicMode) 96 else 72) * density).toInt().coerceIn(130, 360)
            val corner = if (musicMode) h / 2f else 24 * density
            val bg = when (mode) {
                "bare" -> null
                "device" -> WidgetSurfaceFactory.glassCard(tones.glass, tones.glassBorder, w, h, corner)
                else -> WidgetSurfaceFactory.musicGlassCard(
                    glassStart = tones.glass,
                    glassEnd = tones.glass,
                    borderArgb = tones.glassBorder,
                    width = w,
                    height = h,
                    cornerPx = corner,
                    vibrantArgb = palette.vibrant,
                )
            }

            val titleText = when (mode) {
                "bare" -> NimbuleTime.clockTime()
                else -> title.ifBlank { "Music" }
            }
            val subText = when (mode) {
                "playing" -> artist.ifBlank { "Now playing" }
                "paused" -> artist.ifBlank { "Paused" }
                "device" -> artist.ifBlank { "Connected" }
                else -> NimbuleTime.clockDayLine()
            }
            val maxLabel = (w * 0.42f).toInt()
            val bareShadow = if (tones.lightWallpaper) 0x33000000 else null
            val ink = tones.ink
            val inkMuted = tones.inkMuted
            val titleBmp = WidgetType.label(
                context, titleText,
                sizePx = when (mode) {
                    "bare" -> 30f * density
                    "playing", "paused" -> 16.5f * density
                    else -> 15f * density
                },
                colorArgb = if (mode == "bare") tones.bareInk else ink,
                mediumWeight = true,
                maxWidthPx = maxLabel,
                shadowArgb = if (mode == "bare") bareShadow else null,
            )
            val subBmp = WidgetType.label(
                context, subText,
                sizePx = when (mode) {
                    "bare" -> 12f * density
                    "playing", "paused" -> 12.5f * density
                    else -> 12f * density
                },
                colorArgb = if (mode == "bare") tones.bareInkMuted else inkMuted,
                mediumWeight = false,
                maxWidthPx = maxLabel,
                shadowArgb = if (mode == "bare") bareShadow else null,
            )
            val controlColor = tones.ink
            val glyphPx = (22 * density).toInt()
            val playIcon = if (playing) R.drawable.ic_media_pause else R.drawable.ic_media_play
            val controlBmp = if (musicMode) {
                WidgetIcons.tinted(context, playIcon, controlColor, glyphPx)
            } else {
                null
            }
            val prevBmp = if (musicMode) {
                WidgetIcons.tinted(context, R.drawable.ic_media_prev, controlColor, glyphPx)
            } else {
                null
            }
            val nextBmp = if (musicMode) {
                WidgetIcons.tinted(context, R.drawable.ic_media_next, controlColor, glyphPx)
            } else {
                null
            }
            val outputChip = if (musicMode && deviceName.isNotBlank()) {
                val chipFill = palette.vibrant
                val chipInk = AlbumArtPalette.inkOn(chipFill)
                val headset = WidgetIcons.tinted(
                    context,
                    R.drawable.ic_headset,
                    chipInk,
                    (12 * density).toInt(),
                )
                WidgetSurfaceFactory.outputChip(
                    context = context,
                    label = deviceName,
                    fillArgb = chipFill,
                    inkArgb = chipInk,
                    heightPx = (22 * density).toInt(),
                    maxWidthPx = (148 * density).toInt(),
                    headset = headset,
                )
            } else {
                null
            }

            GlanceTheme {
                when (mode) {
                    "playing", "paused" -> MusicEditorialCapsule(
                        background = bg!!,
                        art = artThumb,
                        titleBmp = titleBmp,
                        subtitleBmp = subBmp,
                        prevBmp = prevBmp!!,
                        controlBmp = controlBmp!!,
                        nextBmp = nextBmp!!,
                        outputChip = outputChip,
                        widthKind = widthKind,
                        palette = palette,
                    )
                    "device" -> MusicDeviceCapsule(
                        background = bg!!,
                        titleBmp = titleBmp,
                        detailBmp = subBmp,
                        tones = tones,
                        glyphDisc = deviceDisc,
                        widthKind = widthKind,
                    )
                    else -> BareTimeSurface(
                        timeBmp = titleBmp,
                        dayBmp = subBmp,
                        widthKind = widthKind,
                    )
                }
            }
        }
    }
}

/** HyperOS-style controller: art · title/artist · output chip + prev/pause/next. */
@Composable
private fun MusicEditorialCapsule(
    background: Bitmap,
    art: Bitmap?,
    titleBmp: Bitmap,
    subtitleBmp: Bitmap,
    prevBmp: Bitmap,
    controlBmp: Bitmap,
    nextBmp: Bitmap,
    outputChip: Bitmap?,
    widthKind: ContextWidth,
    palette: AlbumArtPalette.Colors,
) {
    AsymmetricGlass(
        background,
        height = 96.dp,
        widthKind = widthKind,
        horizontalPad = 10.dp,
        corner = 32.dp,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (art != null) {
                Image(
                    provider = ImageProvider(art),
                    contentDescription = "Album art",
                    modifier = GlanceModifier.size(68.dp),
                )
            } else {
                Box(
                    modifier = GlanceModifier
                        .size(56.dp)
                        .cornerRadius(16.dp)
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
            Spacer(GlanceModifier.width(10.dp))
            Column(
                modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    provider = ImageProvider(titleBmp),
                    contentDescription = "Title",
                )
                Spacer(GlanceModifier.height(3.dp))
                Image(
                    provider = ImageProvider(subtitleBmp),
                    contentDescription = "Artist",
                )
            }
            Spacer(GlanceModifier.width(6.dp))
            Column(
                modifier = GlanceModifier.fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.End,
            ) {
                if (outputChip != null) {
                    Image(
                        provider = ImageProvider(outputChip),
                        contentDescription = "Output",
                    )
                    Spacer(GlanceModifier.height(8.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        provider = ImageProvider(prevBmp),
                        contentDescription = "Previous",
                        modifier = GlanceModifier
                            .size(24.dp)
                            .clickable(actionRunCallback<MusicPrevAction>()),
                    )
                    Spacer(GlanceModifier.width(10.dp))
                    Image(
                        provider = ImageProvider(controlBmp),
                        contentDescription = "Play pause",
                        modifier = GlanceModifier
                            .size(24.dp)
                            .clickable(actionRunCallback<MusicPlayPauseAction>()),
                    )
                    Spacer(GlanceModifier.width(10.dp))
                    Image(
                        provider = ImageProvider(nextBmp),
                        contentDescription = "Next",
                        modifier = GlanceModifier
                            .size(24.dp)
                            .clickable(actionRunCallback<MusicNextAction>()),
                    )
                }
            }
            Spacer(GlanceModifier.width(4.dp))
        }
    }
}

@Composable
private fun MusicDeviceCapsule(
    background: Bitmap,
    titleBmp: Bitmap,
    detailBmp: Bitmap,
    tones: WallpaperTone.Tones,
    glyphDisc: Bitmap,
    widthKind: ContextWidth,
) {
    AsymmetricGlass(background, height = 68.dp, widthKind = widthKind) {
        Row(
            modifier = GlanceModifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AccentGlyph(glyphDisc, "🎧", tones)
            Spacer(GlanceModifier.width(10.dp))
            Column(
                modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(provider = ImageProvider(titleBmp), contentDescription = "Device", modifier = GlanceModifier.fillMaxWidth())
                Spacer(GlanceModifier.height(3.dp))
                Image(provider = ImageProvider(detailBmp), contentDescription = "Status", modifier = GlanceModifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun BareTimeSurface(
    timeBmp: Bitmap,
    dayBmp: Bitmap,
    widthKind: ContextWidth,
) {
    Box(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(76.dp)
            .padding(
                start = ContextLayout.startPad(widthKind),
                end = ContextLayout.endPad(widthKind),
                top = 6.dp,
                bottom = 4.dp,
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Column(verticalAlignment = Alignment.CenterVertically) {
            Image(provider = ImageProvider(timeBmp), contentDescription = "Time")
            Spacer(GlanceModifier.height(4.dp))
            Image(provider = ImageProvider(dayBmp), contentDescription = "Date")
        }
    }
}

@Composable
private fun AsymmetricGlass(
    background: Bitmap,
    height: androidx.compose.ui.unit.Dp,
    widthKind: ContextWidth,
    horizontalPad: androidx.compose.ui.unit.Dp = 12.dp,
    corner: androidx.compose.ui.unit.Dp = ContextLayout.corner(),
    content: @Composable () -> Unit,
) {
    Box(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(height)
            .padding(
                start = ContextLayout.startPad(widthKind),
                end = ContextLayout.endPad(widthKind),
                top = 2.dp,
                bottom = 2.dp,
            ),
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(corner)
                .background(ImageProvider(background))
                .padding(horizontal = horizontalPad, vertical = 10.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun AccentGlyph(disc: Bitmap, glyph: String, tones: WallpaperTone.Tones) {
    Box(modifier = GlanceModifier.size(44.dp), contentAlignment = Alignment.Center) {
        Image(provider = ImageProvider(disc), contentDescription = null, modifier = GlanceModifier.fillMaxSize())
        Text(
            text = glyph,
            style = TextStyle(
                color = ColorProvider(Color(tones.ink), Color(tones.ink)),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

class MusicCardReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MusicCardWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        MusicTicker.scope.launch { MusicPublisher.pushNow(context, force = true) }
    }

    override fun onDisabled(context: Context) {
        MusicTicker.cancel(context)
        super.onDisabled(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == MusicTicker.ACTION_TICK) {
            MusicTicker.scope.launch {
                MusicPublisher.pushNow(context.applicationContext, force = true)
            }
        }
    }
}

class MusicPlayPauseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val before = MusicSessionReader.readActive(context)
        val wasPlaying = before != null && before.isPlaying
        if (before != null) {
            MusicPublisher.pushOptimistic(context, before, isPlaying = !wasPlaying)
        }
        MusicTransport.togglePlayPause(context)
        MusicTransport.awaitSession(context, expectPlaying = !wasPlaying)
        MusicPublisher.pushNow(context, force = true)
        MusicTransport.awaitSession(context, expectPlaying = !wasPlaying, attempts = 6, delayMs = 120L)
        MusicPublisher.pushNow(context, force = true)
    }
}

class MusicPrevAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val before = MusicSessionReader.readActive(context)
        MusicTransport.skipPrevious(context)
        MusicTransport.awaitSkipSettled(
            context,
            previousTitle = before?.title,
            previousArtHash = before?.artHash,
        )
        MusicPublisher.pushNow(context, force = true)
        MusicPublisher.burstRefresh(context)
    }
}

class MusicNextAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val before = MusicSessionReader.readActive(context)
        MusicTransport.skipNext(context)
        MusicTransport.awaitSkipSettled(
            context,
            previousTitle = before?.title,
            previousArtHash = before?.artHash,
        )
        MusicPublisher.pushNow(context, force = true)
        MusicPublisher.burstRefresh(context)
    }
}
