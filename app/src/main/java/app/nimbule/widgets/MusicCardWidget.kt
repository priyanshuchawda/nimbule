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
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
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
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.nimbule.R
import app.nimbule.data.AlbumArtPalette
import app.nimbule.data.MusicArtStore
import app.nimbule.data.MusicPublisher
import app.nimbule.data.MusicSessionReader
import app.nimbule.data.MusicTransport
import app.nimbule.ui.WallpaperTone
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Morphing home surface: HyperOS controller when music plays, Pixel greeting when idle.
 */
class MusicCardWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        MusicPublisher.writeStateFor(context, id)

        val tones = WallpaperTone.resolve(context)
        val density = context.resources.displayMetrics.density
        val idle = loadMusicIdleCopy(context)

        provideContent {
            val prefs = currentState<Preferences>()
            val mode = prefs[MusicPublisher.modeKey] ?: "bare"
            val pkg = prefs[MusicPublisher.packageKey].orEmpty()
            @Suppress("UNUSED_VARIABLE")
            val artHash = prefs[MusicPublisher.artHashKey].orEmpty()
            val title = prefs[MusicPublisher.titleKey].orEmpty()
val art = MusicArtStore.load(
                context,
                setOfNotNull(
                    prefs[MusicPublisher.artIdentityKey],
                    prefs[MusicPublisher.artFallbackIdentityKey],
                ),
            )
            val artist = prefs[MusicPublisher.artistKey].orEmpty()
            val playing = prefs[MusicPublisher.playingKey] ?: false
            val deviceName = prefs[MusicPublisher.deviceNameKey].orEmpty()
            val deviceBattery = prefs[MusicPublisher.deviceBatteryKey]
            @Suppress("UNUSED_VARIABLE")
            val revision = prefs[MusicPublisher.revisionKey] ?: 0
            val palette = AlbumArtPalette.from(art)
            val musicMode = mode == "playing" || mode == "paused"
            val box = LocalSize.current
            val w = (box.width.value * density).roundToInt().coerceIn(200, 1200)
            val h = (box.height.value * density).roundToInt().coerceIn(72, 400)
            val thumbPx = (h * 0.72f).toInt().coerceIn(36, 96)
            val artThumb = art?.let {
                MusicArtThumb.squareGlow(
                    src = it,
                    sizePx = thumbPx,
                    radiusPx = h * 0.12f,
                    glowArgb = palette.vibrant,
                )
            }

            val widthKind = when (mode) {
                "playing", "paused" -> ContextWidth.Music
                else -> ContextWidth.Greeting
            }
            val corner = if (musicMode) h / 2f else (h * 0.22f).coerceIn(16f, 32f)
            val bg = when {
                musicMode -> WidgetSurfaceFactory.musicGlassCard(
                    glassStart = tones.glass,
                    glassEnd = tones.glass,
                    borderArgb = tones.glassBorder,
                    width = w,
                    height = h,
                    cornerPx = corner,
                    vibrantArgb = palette.vibrant,
                )
                else -> WidgetSurfaceFactory.glassCard(tones.glass, tones.glassBorder, w, h, corner)
            }

            val titleText = if (musicMode) title.ifBlank { "Music" } else idle.title
            val subText = when (mode) {
                "playing" -> artist.ifBlank { "Now playing" }
                "paused" -> artist.ifBlank { "Paused" }
                else -> idle.subtitle
            }
            val maxLabel = (w * 0.72f).toInt()
            val ink = tones.ink
            val inkMuted = tones.inkMuted
            val titleBmp = WidgetType.label(
                context, titleText,
                sizePx = if (musicMode) {
                    (h * 0.17f).coerceAtMost(16.5f * density)
                } else {
                    (h * 0.25f).coerceAtMost(18f * density)
                },
                colorArgb = ink,
                mediumWeight = true,
                maxWidthPx = maxLabel,
            )
            val subBmp = WidgetType.label(
                context, subText,
                sizePx = if (musicMode) {
                    (h * 0.13f).coerceAtMost(12.5f * density)
                } else {
                    (h * 0.18f).coerceAtMost(13f * density)
                },
                colorArgb = inkMuted,
                mediumWeight = false,
                maxWidthPx = maxLabel,
            )
            val controlColor = tones.ink
            val glyphPx = (h * 0.23f).toInt().coerceIn(16, 28)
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
            val outputChip = if (musicMode) {
                WidgetSurfaceFactory.limeHeadsetChip(
                    context = context,
                    name = deviceName,
                    batteryPercent = deviceBattery,
                    density = density,
                    heightDp = (box.height.value * 0.21f).coerceIn(14f, 22f),
                    maxWidthDp = (box.width.value * 0.28f).coerceIn(90f, 148f),
                )
            } else {
                null
            }
            val artDp = (box.height.value * 0.62f).coerceIn(36f, 80f).dp
            val glyphDp = (box.height.value * 0.25f).coerceIn(18f, 28f).dp
            val lineGap = (box.height.value * 0.04f).coerceIn(2f, 5f).dp

            GlanceTheme {
                when {
                    musicMode && prevBmp != null && controlBmp != null && nextBmp != null -> MusicEditorialCapsule(
                        background = bg,
                        art = artThumb,
                        titleBmp = titleBmp,
                        subtitleBmp = subBmp,
                        prevBmp = prevBmp,
                        controlBmp = controlBmp,
                        nextBmp = nextBmp,
                        outputChip = outputChip,
                        widthKind = widthKind,
                        palette = palette,
                        artDp = artDp,
                        glyphDp = glyphDp,
                        lineGap = lineGap,
                    )
                    else -> AsymmetricGlass(
                        background = bg,
                        widthKind = widthKind,
                        tapIntent = auxioIntent(context),
                    ) {
                        Column(
                            modifier = GlanceModifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Image(provider = ImageProvider(titleBmp), contentDescription = "Greeting")
                            Spacer(GlanceModifier.height(lineGap))
                            Image(provider = ImageProvider(subBmp), contentDescription = "Idle line")
                        }
                    }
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
    artDp: androidx.compose.ui.unit.Dp,
    glyphDp: androidx.compose.ui.unit.Dp,
    lineGap: androidx.compose.ui.unit.Dp,
) {
    AsymmetricGlass(
        background,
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
                    modifier = GlanceModifier.size(artDp),
                )
            } else {
                Box(
                    modifier = GlanceModifier
                        .size(artDp)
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
                Spacer(GlanceModifier.height(lineGap))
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
                    Spacer(GlanceModifier.height(lineGap))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        provider = ImageProvider(prevBmp),
                        contentDescription = "Previous",
                        modifier = GlanceModifier
                            .size(glyphDp)
                            .clickable(actionRunCallback<MusicPrevAction>()),
                    )
                    Spacer(GlanceModifier.width(10.dp))
                    Image(
                        provider = ImageProvider(controlBmp),
                        contentDescription = "Play pause",
                        modifier = GlanceModifier
                            .size(glyphDp)
                            .clickable(actionRunCallback<MusicPlayPauseAction>()),
                    )
                    Spacer(GlanceModifier.width(10.dp))
                    Image(
                        provider = ImageProvider(nextBmp),
                        contentDescription = "Next",
                        modifier = GlanceModifier
                            .size(glyphDp)
                            .clickable(actionRunCallback<MusicNextAction>()),
                    )
                }
            }
            Spacer(GlanceModifier.width(4.dp))
        }
    }
}

@Composable
private fun AsymmetricGlass(
    background: Bitmap,
    widthKind: ContextWidth,
    tapIntent: Intent? = null,
    horizontalPad: androidx.compose.ui.unit.Dp = 12.dp,
    corner: androidx.compose.ui.unit.Dp = ContextLayout.corner(),
    content: @Composable () -> Unit,
) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .padding(
                start = ContextLayout.startPad(widthKind),
                end = ContextLayout.endPad(widthKind),
                top = 2.dp,
                bottom = 2.dp,
            )
            .let { modifier ->
                tapIntent?.let { modifier.clickable(actionStartActivity(it)) } ?: modifier
            },
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(corner)
                .background(ImageProvider(background))
                .padding(horizontal = horizontalPad, vertical = 8.dp),
        ) {
            content()
        }
    }
}

private fun auxioIntent(context: Context): Intent = Intent(Intent.ACTION_MAIN).apply {
    setClassName("org.oxycblt.auxio", "org.oxycblt.auxio.MainActivity")
    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

class MusicCardReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MusicCardWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        MusicTicker.onWidgetPlacementChanged(context)
        MusicTicker.scope.launch { MusicPublisher.pushNow(context, force = true) }
    }

    override fun onDisabled(context: Context) {
        MusicTicker.onWidgetPlacementChanged(context)
        super.onDisabled(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == MusicTicker.ACTION_TICK) {
            MusicTicker.scope.launch {
                MusicPublisher.pushNow(context.applicationContext)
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
