package app.nimbule.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.nimbule.R
import app.nimbule.data.MusicFormatter
import app.nimbule.data.MusicNowPlaying
import app.nimbule.data.MusicRepository
import app.nimbule.ui.NimbulePalette

class MusicCardWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val track = MusicRepository(context).latest()
        provideContent {
            GlanceTheme {
                MusicCardContent(track)
            }
        }
    }
}

@Composable
private fun MusicCardContent(track: MusicNowPlaying?) {
    val title = track?.let { MusicFormatter.line1(it) } ?: "Nothing playing"
    val subtitle = track?.let { MusicFormatter.line2(it) } ?: "Play something — Spotube, YT Music…"
    val glyph = when {
        track == null -> "♪"
        track.isPlaying -> "▶"
        else -> "❚❚"
    }

    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(88.dp)
            .cornerRadius(28.dp)
            .background(ImageProvider(R.drawable.bg_music_card))
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = glyph,
            style = TextStyle(
                color = ColorProvider(day = NimbulePalette.teal, night = NimbulePalette.teal),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
        Spacer(modifier = GlanceModifier.width(14.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = title,
                style = TextStyle(
                    color = ColorProvider(day = NimbulePalette.ink, night = NimbulePalette.ink),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
            Spacer(modifier = GlanceModifier.height(3.dp))
            Text(
                text = subtitle,
                style = TextStyle(
                    color = ColorProvider(day = NimbulePalette.inkMuted, night = NimbulePalette.inkMuted),
                    fontSize = 12.sp,
                ),
                maxLines = 1,
            )
        }
    }
}

class MusicCardReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MusicCardWidget()
}
