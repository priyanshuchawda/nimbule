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
        val w = (320 * density).toInt().coerceIn(360, 1000)
        val h = (92 * density).toInt().coerceIn(180, 380)
        val corner = 24 * density
        val bg = WidgetSurfaceFactory.glassCard(tones.glass, tones.glassBorder, w, h, corner)
        val artRound = art?.let { roundCorners(it, (52 * density).toInt(), 12 * density) }

        val title = track?.let { MusicFormatter.line1(it) } ?: "Nothing playing"
        val artist = when {
            track == null -> "Play Spotube / YT Music"
            track.artist.isNotBlank() -> track.artist
            else -> MusicFormatter.friendlyAppLabel(track.appLabel)
        }
        val titleBmp = WidgetType.label(
            context, title, 15.5f * density, tones.ink, mediumWeight = true, maxWidthPx = (w * 0.48f).toInt(),
        )
        val artistBmp = WidgetType.label(
            context, artist, 12f * density, tones.inkMuted, mediumWeight = false, maxWidthPx = (w * 0.42f).toInt(),
        )

        provideContent {
            GlanceTheme {
                MusicCardContent(
                    track = track,
                    background = bg,
                    art = artRound,
                    titleBmp = titleBmp,
                    artistBmp = artistBmp,
                    tones = tones,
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
    titleBmp: Bitmap,
    artistBmp: Bitmap,
    tones: WallpaperTone.Tones,
) {
    val chip = track?.let { MusicFormatter.chipLabel(it) } ?: "Music"
    val playIcon = if (track?.isPlaying == true) R.drawable.ic_media_pause else R.drawable.ic_media_play

    // Narrower than capsule (~88% width feel)
    Box(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(100.dp)
            .padding(start = 14.dp, end = 28.dp, top = 2.dp, bottom = 2.dp),
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(24.dp)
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
                        modifier = GlanceModifier.size(56.dp).cornerRadius(12.dp),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(
                        modifier = GlanceModifier
                            .size(56.dp)
                            .cornerRadius(12.dp)
                            .background(ImageProvider(R.drawable.bg_art_rounded)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "♪",
                            style = TextStyle(
                                color = ColorProvider(day = Color(tones.accent), night = Color(tones.accent)),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Medium,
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
                            modifier = GlanceModifier
                                .size(32.dp)
                                .clickable(actionRunCallback<MusicPrevAction>()),
                        )
                        Spacer(modifier = GlanceModifier.width(4.dp))
                        Image(
                            provider = ImageProvider(playIcon),
                            contentDescription = "Play pause",
                            modifier = GlanceModifier
                                .size(34.dp)
                                .clickable(actionRunCallback<MusicPlayPauseAction>()),
                        )
                        Spacer(modifier = GlanceModifier.width(4.dp))
                        Image(
                            provider = ImageProvider(R.drawable.ic_media_next),
                            contentDescription = "Next",
                            modifier = GlanceModifier
                                .size(32.dp)
                                .clickable(actionRunCallback<MusicNextAction>()),
                        )
                    }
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
