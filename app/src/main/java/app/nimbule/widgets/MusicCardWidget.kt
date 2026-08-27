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
import app.nimbule.data.MusicArtStore
import app.nimbule.data.MusicFormatter
import app.nimbule.data.MusicNowPlaying
import app.nimbule.data.MusicRepository
import app.nimbule.data.MusicSessionReader
import app.nimbule.data.MusicTransport
import app.nimbule.ui.WallpaperTone

class MusicCardWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val track = MusicRepository(context).latest()
        val art = MusicArtStore.load(context)
        val tones = WallpaperTone.resolve(context)
        val density = context.resources.displayMetrics.density
        val w = (360 * density).toInt().coerceIn(400, 1200)
        val h = (96 * density).toInt().coerceIn(200, 400)
        val corner = 36 * density
        val bg = WidgetSurfaceFactory.roundedRect(tones.surface, w, h, corner)
        val artRound = art?.let { roundCorners(it, (56 * density).toInt(), 14 * density) }
        val onLight = true
        provideContent {
            GlanceTheme {
                MusicCardContent(
                    track = track,
                    background = bg,
                    art = artRound,
                    tones = tones,
                    onLight = onLight,
                )
            }
        }
    }
}

@Composable
private fun MusicCardContent(
    track: MusicNowPlaying?,
    background: Bitmap,
    art: Bitmap?,
    tones: WallpaperTone.Tones,
    onLight: Boolean,
) {
    val title = track?.let { MusicFormatter.line1(it) } ?: "Nothing playing"
    val artist = when {
        track == null -> "Play Spotube / YT Music"
        track.artist.isNotBlank() -> track.artist
        else -> track.appLabel.ifBlank { "Now playing" }
    }
    val chip = (track?.appLabel ?: "Music").take(14)
    val titleColor = if (onLight) Color(tones.ink) else Color(0xFFF8FAFC)
    val subColor = if (onLight) Color(tones.inkMuted) else Color(0xFFCBD5E1)
    val playIcon = if (track?.isPlaying == true) R.drawable.ic_media_pause else R.drawable.ic_media_play

    Box(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(96.dp)
            .cornerRadius(36.dp)
            .background(ImageProvider(background))
            .padding(12.dp),
    ) {
        Row(
            modifier = GlanceModifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (art != null) {
                Image(
                    provider = ImageProvider(art),
                    contentDescription = "Album art",
                    modifier = GlanceModifier.size(64.dp).cornerRadius(14.dp),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    modifier = GlanceModifier
                        .size(64.dp)
                        .cornerRadius(14.dp)
                        .background(ImageProvider(R.drawable.bg_art_rounded)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "♪",
                        style = TextStyle(
                            color = ColorProvider(day = Color(tones.accent), night = Color(tones.accent)),
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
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
                    Text(
                        text = title,
                        style = TextStyle(
                            color = ColorProvider(day = titleColor, night = titleColor),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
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
                Spacer(modifier = GlanceModifier.height(4.dp))
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = artist,
                        style = TextStyle(
                            color = ColorProvider(day = subColor, night = subColor),
                            fontSize = 12.sp,
                        ),
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight(),
                    )
                    Image(
                        provider = ImageProvider(R.drawable.ic_media_prev),
                        contentDescription = "Previous",
                        modifier = GlanceModifier
                            .size(28.dp)
                            .clickable(actionRunCallback<MusicPrevAction>()),
                    )
                    Spacer(modifier = GlanceModifier.width(4.dp))
                    Image(
                        provider = ImageProvider(playIcon),
                        contentDescription = "Play pause",
                        modifier = GlanceModifier
                            .size(30.dp)
                            .clickable(actionRunCallback<MusicPlayPauseAction>()),
                    )
                    Spacer(modifier = GlanceModifier.width(4.dp))
                    Image(
                        provider = ImageProvider(R.drawable.ic_media_next),
                        contentDescription = "Next",
                        modifier = GlanceModifier
                            .size(28.dp)
                            .clickable(actionRunCallback<MusicNextAction>()),
                    )
                }
            }
        }
    }
}

class MusicCardReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MusicCardWidget()
}

class MusicPlayPauseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        MusicTransport.togglePlayPause(context)
        val track = MusicSessionReader.readActive(context)
        if (track == null) {
            MusicRepository(context).clear()
            MusicArtStore.clear(context)
        } else {
            MusicRepository(context).save(track)
        }
        MusicCardWidget().updateAll(context)
    }
}

class MusicPrevAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        MusicTransport.skipPrevious(context)
        MusicSessionReader.readActive(context)?.let { MusicRepository(context).save(it) }
        MusicCardWidget().updateAll(context)
    }
}

class MusicNextAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        MusicTransport.skipNext(context)
        MusicSessionReader.readActive(context)?.let { MusicRepository(context).save(it) }
        MusicCardWidget().updateAll(context)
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
