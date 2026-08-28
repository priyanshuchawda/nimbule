package app.nimbule.widgets

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import app.nimbule.R
import app.nimbule.data.AlbumArtPalette
import app.nimbule.data.MusicArtLoader
import app.nimbule.data.MusicArtStore
import app.nimbule.data.MusicPublisher
import app.nimbule.data.NimbuleTime
import app.nimbule.ui.WallpaperTone
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Vinyl stage — still circular cover, rotating grooves, album-color bloom, waveform.
 * Declared 4×2 so HyperOS does not lock a 4×4 blue box.
 */
class MusicHeroWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        MusicPublisher.writeStateFor(context, id)

        val tones = WallpaperTone.resolve(context)
        val density = context.resources.displayMetrics.density

        provideContent {
            val prefs = currentState<Preferences>()
            val mode = prefs[MusicPublisher.modeKey] ?: "bare"
            val pkg = prefs[MusicPublisher.packageKey].orEmpty()
            @Suppress("UNUSED_VARIABLE")
            val artHash = prefs[MusicPublisher.artHashKey].orEmpty()
            val resolvedArt = MusicArtStore.load(context)
                ?: pkg.takeIf { it.isNotBlank() }?.let { MusicArtLoader.appIcon(context, it) }
            val palette = AlbumArtPalette.from(resolvedArt)
            val title = prefs[MusicPublisher.titleKey].orEmpty()
            val artist = prefs[MusicPublisher.artistKey].orEmpty()
            val playing = prefs[MusicPublisher.playingKey] ?: false
            @Suppress("UNUSED_VARIABLE")
            val revision = prefs[MusicPublisher.revisionKey] ?: 0

            val musicMode = mode == "playing" || mode == "paused"
            val size = LocalSize.current
            val w = (size.width.value * density).roundToInt().coerceIn(200, 1200)
            val h = (size.height.value * density).roundToInt().coerceIn(80, 900)
            val corner = 22 * density
            val heroArt = if (musicMode) resolvedArt else null
            val heroBg = if (musicMode) {
                MusicVinylRenderer.stage(
                    art = heroArt,
                    palette = palette,
                    width = w,
                    height = h,
                    cornerPx = corner,
                    playing = playing,
                )
            } else {
                WidgetSurfaceFactory.musicHeroCard(
                    art = null,
                    palette = palette,
                    width = w,
                    height = h,
                    cornerPx = corner,
                )
            }

            val titleText = when (mode) {
                "bare" -> NimbuleTime.clockTime()
                else -> title.ifBlank { if (mode == "device") "Headphones" else "Music" }
            }
            val subText = when (mode) {
                "playing" -> artist.ifBlank { "Now playing" }
                "paused" -> artist.ifBlank { "Paused" }
                "device" -> artist.ifBlank { "Connected" }
                else -> NimbuleTime.clockDayLine()
            }
            val ink = if (musicMode || mode == "device") 0xFFF8FAFC.toInt() else tones.bareInk
            val inkMuted = if (musicMode || mode == "device") 0xCCE5E7EB.toInt() else tones.bareInkMuted
            val shadow = if (mode == "bare" && tones.lightWallpaper) 0x44000000 else 0x66000000
            val maxLabel = (w * 0.88f).toInt()
            val titleBmp = WidgetType.label(
                context, titleText,
                sizePx = if (mode == "bare") 34f * density else 18f * density,
                colorArgb = ink,
                mediumWeight = true,
                maxWidthPx = maxLabel,
                shadowArgb = shadow,
            )
            val subBmp = WidgetType.label(
                context, subText,
                sizePx = if (mode == "bare") 12f * density else 13f * density,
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
                MusicHeroSurface(
                    background = heroBg,
                    titleBmp = titleBmp,
                    subtitleBmp = subBmp,
                    controlBmp = controlBmp,
                    showControl = musicMode,
                )
            }
        }
    }
}

@Composable
private fun MusicHeroSurface(
    background: android.graphics.Bitmap,
    titleBmp: android.graphics.Bitmap,
    subtitleBmp: android.graphics.Bitmap,
    controlBmp: android.graphics.Bitmap?,
    showControl: Boolean,
) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .padding(start = 4.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(22.dp)
                .background(ImageProvider(background))
                .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        ) {
            if (showControl && controlBmp != null) {
                Box(
                    modifier = GlanceModifier.fillMaxSize(),
                    contentAlignment = Alignment.TopEnd,
                ) {
                    Image(
                        provider = ImageProvider(controlBmp),
                        contentDescription = "Play pause",
                        modifier = GlanceModifier
                            .size(38.dp)
                            .clickable(actionRunCallback<MusicPlayPauseAction>()),
                    )
                }
            }
            Box(
                modifier = GlanceModifier.fillMaxSize(),
                contentAlignment = Alignment.BottomStart,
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
        }
    }
}

class MusicHeroReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MusicHeroWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        MusicTicker.scope.launch { MusicPublisher.pushNow(context, force = true) }
    }

    override fun onDisabled(context: Context) {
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
