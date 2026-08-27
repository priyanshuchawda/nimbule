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
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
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
import app.nimbule.data.ContextualCopy
import app.nimbule.data.MusicArtStore
import app.nimbule.data.MusicFormatter
import app.nimbule.data.MusicRepository
import app.nimbule.data.MusicTransport
import app.nimbule.data.NowMoment
import app.nimbule.data.NowMomentPicker
import app.nimbule.data.WhatsAppRepository
import app.nimbule.ui.WallpaperTone
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.layout.ContentScale

/**
 * Signature "Now" card — morphs between music / message / next event / calm empty.
 */
class NowWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val track = MusicRepository(context).latest()
        val whatsapp = WhatsAppRepository(context).latest()
        val calendar = CalendarRepository(context).latestItems()
        val moment = NowMomentPicker.pick(track, whatsapp, calendar, System.currentTimeMillis())
        val tones = WallpaperTone.resolve(context)
        val density = context.resources.displayMetrics.density
        val w = (300 * density).toInt().coerceIn(320, 900)
        val h = (88 * density).toInt().coerceIn(160, 360)
        val bg = WidgetSurfaceFactory.glassCard(tones.glass, tones.glassBorder, w, h, 24 * density)
        val art = MusicArtStore.load(context)

        provideContent {
            GlanceTheme {
                when (moment) {
                    is NowMoment.Music -> NowMusic(
                        moment = moment,
                        background = bg,
                        tones = tones,
                        art = art,
                    )
                    is NowMoment.Message -> NowMessage(moment, bg, tones)
                    is NowMoment.Next -> NowNext(moment, bg, tones)
                    NowMoment.Calm -> NowCalm(bg, tones)
                }
            }
        }
    }
}

@Composable
private fun NowMusic(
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
            .height(92.dp)
            .padding(start = 10.dp, end = 22.dp)
            .cornerRadius(24.dp)
            .background(ImageProvider(background))
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxSize()) {
            if (art != null) {
                Image(
                    provider = ImageProvider(art),
                    contentDescription = "Art",
                    modifier = GlanceModifier.size(52.dp).cornerRadius(12.dp),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Text(
                    text = "🎵",
                    style = TextStyle(fontSize = 22.sp),
                    modifier = GlanceModifier.padding(end = 4.dp),
                )
            }
            Spacer(GlanceModifier.width(10.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = "NOW PLAYING",
                    style = TextStyle(
                        color = ColorProvider(Color(tones.inkMuted), Color(tones.inkMuted)),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                )
                Text(
                    text = MusicFormatter.line1(track),
                    style = TextStyle(
                        color = ColorProvider(Color(tones.ink), Color(tones.ink)),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = track.artist.ifBlank { MusicFormatter.friendlyAppLabel(track.appLabel) },
                    style = TextStyle(
                        color = ColorProvider(Color(tones.inkMuted), Color(tones.inkMuted)),
                        fontSize = 12.sp,
                    ),
                    maxLines = 1,
                )
            }
            Image(
                provider = ImageProvider(playIcon),
                contentDescription = "Play",
                modifier = GlanceModifier
                    .size(36.dp)
                    .clickable(actionRunCallback<MusicPlayPauseAction>()),
            )
        }
    }
}

@Composable
private fun NowMessage(moment: NowMoment.Message, background: Bitmap, tones: WallpaperTone.Tones) {
    val p = moment.preview
    val now = System.currentTimeMillis()
    Box(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(92.dp)
            .padding(start = 10.dp, end = 22.dp)
            .cornerRadius(24.dp)
            .background(ImageProvider(background))
            .padding(14.dp),
    ) {
        Column(modifier = GlanceModifier.fillMaxSize()) {
            Text(
                text = p.sender.uppercase(),
                style = TextStyle(
                    color = ColorProvider(Color(tones.inkMuted), Color(tones.inkMuted)),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
            Spacer(GlanceModifier.height(4.dp))
            Text(
                text = p.body,
                style = TextStyle(
                    color = ColorProvider(Color(tones.ink), Color(tones.ink)),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
            Spacer(GlanceModifier.height(4.dp))
            Text(
                text = "💬 WhatsApp · ${ContextualCopy.relativeAgo(p.postedAtEpochMs, now)}",
                style = TextStyle(
                    color = ColorProvider(Color(tones.inkMuted), Color(tones.inkMuted)),
                    fontSize = 11.sp,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun NowNext(moment: NowMoment.Next, background: Bitmap, tones: WallpaperTone.Tones) {
    val item = moment.item
    val now = System.currentTimeMillis()
    Box(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(92.dp)
            .padding(start = 10.dp, end = 22.dp)
            .cornerRadius(24.dp)
            .background(ImageProvider(background))
            .padding(14.dp),
    ) {
        Column(modifier = GlanceModifier.fillMaxSize()) {
            Text(
                text = "NEXT",
                style = TextStyle(
                    color = ColorProvider(Color(tones.accent), Color(tones.accent)),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
            Spacer(GlanceModifier.height(4.dp))
            Text(
                text = item.title,
                style = TextStyle(
                    color = ColorProvider(Color(tones.ink), Color(tones.ink)),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
            Spacer(GlanceModifier.height(4.dp))
            Text(
                text = ContextualCopy.nextSubtitle(item, now),
                style = TextStyle(
                    color = ColorProvider(Color(tones.inkMuted), Color(tones.inkMuted)),
                    fontSize = 12.sp,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun NowCalm(background: Bitmap, tones: WallpaperTone.Tones) {
    // Nearly empty — intentional breathing room
    Box(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(start = 18.dp, end = 40.dp)
            .cornerRadius(20.dp)
            .background(ImageProvider(background))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = "Nothing right now",
            style = TextStyle(
                color = ColorProvider(Color(tones.inkMuted), Color(tones.inkMuted)),
                fontSize = 13.sp,
            ),
        )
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
