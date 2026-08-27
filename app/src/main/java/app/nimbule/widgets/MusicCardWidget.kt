package app.nimbule.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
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
import app.nimbule.data.ConnectedAudioDevice
import app.nimbule.data.MusicArtStore
import app.nimbule.data.MusicFormatter
import app.nimbule.data.MusicNowPlaying
import app.nimbule.data.MusicRepository
import app.nimbule.data.MusicSessionReader
import app.nimbule.data.MusicTransport
import app.nimbule.ui.WallpaperTone

/**
 * Music when playing; when idle, utilizes space with connected buds / headphones.
 */
class MusicCardWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val stored = MusicRepository(context).latest()
        val playing = stored?.takeIf { it.isPlaying }
        val device = if (playing == null) AudioDeviceReader.connectedHeadset(context) else null
        val art = if (playing != null) MusicArtStore.load(context) else null
        val tones = WallpaperTone.resolve(context)
        val density = context.resources.displayMetrics.density
        val w = (320 * density).toInt().coerceIn(360, 1000)
        val h = (92 * density).toInt().coerceIn(180, 380)
        val corner = 28 * density
        val bg = WidgetSurfaceFactory.glassCard(tones.glass, tones.glassBorder, w, h, corner)
        val artRound = art?.let { roundCorners(it, (52 * density).toInt(), 12 * density) }

        val mode = when {
            playing != null -> MusicCardMode.Playing(playing)
            device != null -> MusicCardMode.Device(device)
            else -> MusicCardMode.Idle
        }

        val titleText = when (mode) {
            is MusicCardMode.Playing -> MusicFormatter.line1(mode.track)
            is MusicCardMode.Device -> mode.device.headline()
            MusicCardMode.Idle -> "Ready when you are"
        }
        val subText = when (mode) {
            is MusicCardMode.Playing -> mode.track.artist.ifBlank {
                MusicFormatter.friendlyAppLabel(mode.track.appLabel)
            }
            is MusicCardMode.Device -> mode.device.detailLine()
            MusicCardMode.Idle -> "Connect buds or play Spotube"
        }
        val titleBmp = WidgetType.label(
            context, titleText, 15.5f * density, tones.ink, mediumWeight = true, maxWidthPx = (w * 0.72f).toInt(),
        )
        val artistBmp = WidgetType.label(
            context, subText, 12f * density, tones.inkMuted, mediumWeight = false, maxWidthPx = (w * 0.72f).toInt(),
        )

        provideContent {
            GlanceTheme {
                when (mode) {
                    is MusicCardMode.Playing -> MusicPlayingContent(
                        track = mode.track,
                        background = bg,
                        art = artRound,
                        titleBmp = titleBmp,
                        artistBmp = artistBmp,
                        tones = tones,
                    )
                    is MusicCardMode.Device -> MusicDeviceContent(
                        background = bg,
                        titleBmp = titleBmp,
                        detailBmp = artistBmp,
                        tones = tones,
                        battery = mode.device.batteryPercent,
                    )
                    MusicCardMode.Idle -> MusicIdleContent(
                        background = bg,
                        titleBmp = titleBmp,
                        detailBmp = artistBmp,
                        tones = tones,
                    )
                }
            }
        }
    }
}

private sealed class MusicCardMode {
    data class Playing(val track: MusicNowPlaying) : MusicCardMode()
    data class Device(val device: ConnectedAudioDevice) : MusicCardMode()
    data object Idle : MusicCardMode()
}

@Composable
private fun MusicPlayingContent(
    track: MusicNowPlaying,
    background: Bitmap,
    art: Bitmap?,
    titleBmp: Bitmap,
    artistBmp: Bitmap,
    tones: WallpaperTone.Tones,
) {
    val chip = MusicFormatter.chipLabel(track)
    val playIcon = if (track.isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play
    GlassCard(background) {
        Row(
            modifier = GlanceModifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (art != null) {
                Image(
                    provider = ImageProvider(art),
                    contentDescription = "Album art",
                    modifier = GlanceModifier.size(56.dp).cornerRadius(12.dp),
                    contentScale = ContentScale.Crop,
                )
            } else {
                GlyphBox(tones, "♪")
            }
            Spacer(modifier = GlanceModifier.width(12.dp))
            Column(
                modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        provider = ImageProvider(titleBmp),
                        contentDescription = "Title",
                        modifier = GlanceModifier.defaultWeight(),
                    )
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    Text(
                        text = "🎧 $chip",
                        style = TextStyle(
                            color = ColorProvider(day = Color(0xFF102410), night = Color(0xFF102410)),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                        modifier = GlanceModifier
                            .cornerRadius(999.dp)
                            .background(ImageProvider(R.drawable.bg_device_chip))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Spacer(modifier = GlanceModifier.height(6.dp))
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        provider = ImageProvider(artistBmp),
                        contentDescription = "Artist",
                        modifier = GlanceModifier.defaultWeight(),
                    )
                    Image(
                        provider = ImageProvider(R.drawable.ic_media_prev),
                        contentDescription = "Previous",
                        modifier = GlanceModifier.size(32.dp).clickable(actionRunCallback<MusicPrevAction>()),
                    )
                    Spacer(modifier = GlanceModifier.width(4.dp))
                    Image(
                        provider = ImageProvider(playIcon),
                        contentDescription = "Play pause",
                        modifier = GlanceModifier.size(34.dp).clickable(actionRunCallback<MusicPlayPauseAction>()),
                    )
                    Spacer(modifier = GlanceModifier.width(4.dp))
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
private fun MusicDeviceContent(
    background: Bitmap,
    titleBmp: Bitmap,
    detailBmp: Bitmap,
    tones: WallpaperTone.Tones,
    battery: Int?,
) {
    GlassCard(background) {
        Row(
            modifier = GlanceModifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphBox(tones, "🎧")
            Spacer(modifier = GlanceModifier.width(12.dp))
            Column(
                modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(provider = ImageProvider(titleBmp), contentDescription = "Device", modifier = GlanceModifier.fillMaxWidth())
                Spacer(modifier = GlanceModifier.height(6.dp))
                Image(provider = ImageProvider(detailBmp), contentDescription = "Status", modifier = GlanceModifier.fillMaxWidth())
            }
            if (battery != null) {
                Text(
                    text = "$battery%",
                    style = TextStyle(
                        color = ColorProvider(Color(tones.accent), Color(tones.accent)),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                )
            }
        }
    }
}

@Composable
private fun MusicIdleContent(
    background: Bitmap,
    titleBmp: Bitmap,
    detailBmp: Bitmap,
    tones: WallpaperTone.Tones,
) {
    GlassCard(background) {
        Row(
            modifier = GlanceModifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphBox(tones, "♪")
            Spacer(modifier = GlanceModifier.width(12.dp))
            Column(
                modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(provider = ImageProvider(titleBmp), contentDescription = "Idle", modifier = GlanceModifier.fillMaxWidth())
                Spacer(modifier = GlanceModifier.height(6.dp))
                Image(provider = ImageProvider(detailBmp), contentDescription = "Hint", modifier = GlanceModifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun GlassCard(background: Bitmap, content: @Composable () -> Unit) {
    Box(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(100.dp)
            .padding(start = 10.dp, end = 22.dp, top = 2.dp, bottom = 2.dp),
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(28.dp)
                .background(ImageProvider(background))
                .padding(12.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun GlyphBox(tones: WallpaperTone.Tones, glyph: String) {
    Box(
        modifier = GlanceModifier
            .size(56.dp)
            .cornerRadius(12.dp)
            .background(ImageProvider(R.drawable.bg_art_rounded)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = glyph,
            style = TextStyle(
                color = ColorProvider(day = Color(tones.accent), night = Color(tones.accent)),
                fontSize = 22.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

class MusicCardReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MusicCardWidget()
}

class MusicPlayPauseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        MusicTransport.togglePlayPause(context)
        val track = MusicSessionReader.readActive(context)
        if (track == null || !track.isPlaying) {
            MusicRepository(context).clear()
            MusicArtStore.clear(context)
        } else {
            MusicRepository(context).save(track)
        }
        MusicCardWidget().updateAll(context)
        NowWidget().updateAll(context)
    }
}

class MusicPrevAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        MusicTransport.skipPrevious(context)
        MusicSessionReader.readActive(context)?.let { MusicRepository(context).save(it) }
        MusicCardWidget().updateAll(context)
        NowWidget().updateAll(context)
    }
}

class MusicNextAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        MusicTransport.skipNext(context)
        MusicSessionReader.readActive(context)?.let { MusicRepository(context).save(it) }
        MusicCardWidget().updateAll(context)
        NowWidget().updateAll(context)
    }
}

private fun roundCorners(src: Bitmap, size: Int, radius: Float): Bitmap {
    val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val path = Path().apply {
        addRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), radius, radius, Path.Direction.CW)
    }
    canvas.clipPath(path)
    val scale = maxOf(size.toFloat() / src.width, size.toFloat() / src.height)
    val dw = src.width * scale
    val dh = src.height * scale
    val left = (size - dw) / 2f
    val top = (size - dh) / 2f
    canvas.drawBitmap(src, null, RectF(left, top, left + dw, top + dh), Paint(Paint.FILTER_BITMAP_FLAG))
    return out
}
