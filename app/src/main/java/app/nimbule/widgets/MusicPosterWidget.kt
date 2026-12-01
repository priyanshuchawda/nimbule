package app.nimbule.widgets

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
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
import app.nimbule.R
import app.nimbule.data.AlbumArtPalette
import app.nimbule.data.MusicArtStore
import app.nimbule.data.MusicPublisher
import app.nimbule.ui.WallpaperTone
import kotlinx.coroutines.launch

/**
 * Full-bleed album poster — main song. Left tap previous, right tap next, pause on top.
 */
class MusicPosterWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        MusicPublisher.writeStateFor(context, id)

        val tones = WallpaperTone.resolve(context)
        val density = context.resources.displayMetrics.density
        val idleCopy = loadMusicIdleCopy(context)

        provideContent {
            val prefs = currentState<Preferences>()
            val mode = prefs[MusicPublisher.modeKey] ?: "bare"
            val pkg = prefs[MusicPublisher.packageKey].orEmpty()
            @Suppress("UNUSED_VARIABLE")
            val artHash = prefs[MusicPublisher.artHashKey].orEmpty()
            val title = prefs[MusicPublisher.titleKey].orEmpty()
val resolvedArt = MusicArtStore.load(
                context,
                setOfNotNull(
                    prefs[MusicPublisher.artIdentityKey],
                    prefs[MusicPublisher.artFallbackIdentityKey],
                ),
            )
            val palette = AlbumArtPalette.from(resolvedArt)
            val artist = prefs[MusicPublisher.artistKey].orEmpty()
            val playing = prefs[MusicPublisher.playingKey] ?: false
            val deviceName = prefs[MusicPublisher.deviceNameKey].orEmpty()
            val deviceBattery = prefs[MusicPublisher.deviceBatteryKey]
            @Suppress("UNUSED_VARIABLE")
            val revision = prefs[MusicPublisher.revisionKey] ?: 0

            val musicMode = mode == "playing" || mode == "paused"
            val isIdle = !musicMode
            val outputChip = WidgetSurfaceFactory.limeHeadsetChip(
                context = context,
                name = deviceName,
                batteryPercent = deviceBattery,
                density = density,
                heightDp = 24f,
                maxWidthDp = 180f,
            )
            val w = (920 * density).toInt().coerceIn(640, 1080)
            val h = (148 * density).toInt().coerceIn(280, 560)
            val corner = 26 * density
            val posterArt = if (musicMode) resolvedArt else null
            val posterBg = when {
                musicMode -> WidgetSurfaceFactory.musicPosterCard(
                    art = posterArt,
                    palette = palette,
                    width = w,
                    height = h,
                    cornerPx = corner,
                )
                else -> WidgetSurfaceFactory.glassCard(
                    fillArgb = tones.glass,
                    borderArgb = tones.glassBorder,
                    width = w,
                    height = h,
                    cornerPx = corner,
                )
            }

            val titleText = if (isIdle) idleCopy.title else title.ifBlank { "Music" }
            val subText = when (mode) {
                "playing" -> artist.ifBlank { "Now playing" }
                "paused" -> artist.ifBlank { "Paused" }
                else -> idleCopy.subtitle
            }
            val ink = if (musicMode) 0xFFF8FAFC.toInt() else tones.ink
            val inkMuted = if (musicMode) 0xE6F8FAFC.toInt() else tones.inkMuted
            val shadow = if (isIdle) null else 0x88000000.toInt()
            val maxLabel = (w * 0.78f).toInt()
            val titleBmp = WidgetType.label(
                context, titleText,
                sizePx = if (isIdle) 28f * density else 20f * density,
                colorArgb = ink,
                mediumWeight = true,
                maxWidthPx = maxLabel,
                shadowArgb = shadow,
            )
            val subBmp = WidgetType.label(
                context, subText,
                sizePx = if (isIdle) 14f * density else 13.5f * density,
                colorArgb = inkMuted,
                mediumWeight = false,
                maxWidthPx = maxLabel,
                shadowArgb = shadow,
            )
            val playIcon = if (playing) R.drawable.ic_media_pause else R.drawable.ic_media_play
            val controlBmp = if (musicMode) {
                WidgetIcons.tinted(context, playIcon, 0xF2FFFFFF.toInt(), (36 * density).toInt())
            } else {
                null
            }

            GlanceTheme {
                MusicPosterSurface(
                    background = posterBg,
                    titleBmp = titleBmp,
                    subtitleBmp = subBmp,
                    controlBmp = controlBmp,
                    outputChip = outputChip,
                    showControl = musicMode,
                    idle = isIdle,
                    tapIntent = if (isIdle) auxioIntent(context) else null,
                )
            }
        }
    }
}

@Composable
private fun MusicPosterSurface(
    background: android.graphics.Bitmap,
    titleBmp: android.graphics.Bitmap,
    subtitleBmp: android.graphics.Bitmap,
    controlBmp: android.graphics.Bitmap?,
    outputChip: android.graphics.Bitmap?,
    showControl: Boolean,
    idle: Boolean,
    tapIntent: Intent?,
) {
    Box(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(148.dp)
            .padding(start = 10.dp, end = 22.dp, top = 4.dp, bottom = 4.dp),
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(26.dp)
                .background(ImageProvider(background))
                .let { modifier ->
                    tapIntent?.let { modifier.clickable(actionStartActivity(it)) } ?: modifier
                },
        ) {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .padding(
                        start = 22.dp,
                        end = 22.dp,
                        bottom = if (idle) 0.dp else 14.dp,
                        top = if (idle) 0.dp else 44.dp,
                    ),
                contentAlignment = if (idle) Alignment.CenterStart else Alignment.BottomStart,
            ) {
                Column {
                    Image(
                        provider = ImageProvider(titleBmp),
                        contentDescription = "Title",
                        modifier = GlanceModifier.fillMaxWidth(),
                    )
                    Spacer(GlanceModifier.height(4.dp))
                    Image(
                        provider = ImageProvider(subtitleBmp),
                        contentDescription = "Subtitle",
                        modifier = GlanceModifier.fillMaxWidth(),
                    )
                }
            }
            if (showControl) {
                val ghost = ColorProvider(Color(0x01000000), Color(0x01000000))
                Row(modifier = GlanceModifier.fillMaxSize()) {
                    Box(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .fillMaxHeight()
                            .background(ghost)
                            .clickable(actionRunCallback<MusicPrevAction>()),
                    ) {
                        Spacer(GlanceModifier.fillMaxSize())
                    }
                    Box(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .fillMaxHeight()
                            .background(ghost)
                            .clickable(actionRunCallback<MusicNextAction>()),
                    ) {
                        Spacer(GlanceModifier.fillMaxSize())
                    }
                }
            }
            if (showControl && controlBmp != null) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .padding(top = 8.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Image(
                        provider = ImageProvider(controlBmp),
                        contentDescription = "Play pause",
                        modifier = GlanceModifier
                            .size(40.dp)
                            .clickable(actionRunCallback<MusicPlayPauseAction>()),
                    )
                }
            }
            if (outputChip != null) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .padding(top = 10.dp, end = 12.dp),
                    contentAlignment = Alignment.TopEnd,
                ) {
                    Image(
                        provider = ImageProvider(outputChip),
                        contentDescription = "Headphones",
                        modifier = if (showControl) {
                            GlanceModifier.clickable(actionRunCallback<MusicNextAction>())
                        } else {
                            GlanceModifier
                        },
                    )
                }
            }
        }
    }
}

private fun auxioIntent(context: Context): Intent = Intent(Intent.ACTION_MAIN).apply {
    setClassName("org.oxycblt.auxio", "org.oxycblt.auxio.MainActivity")
    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

class MusicPosterReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MusicPosterWidget()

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
