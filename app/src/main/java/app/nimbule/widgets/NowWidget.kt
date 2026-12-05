package app.nimbule.widgets

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.color.ColorProvider
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Alignment
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.nimbule.data.GlancePageKind

/**
 * Pixel At a Glance — next Google Calendar event + live weather chip.
 * Cream pill; weather squircle follows wallpaper colors.
 */
class NowWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val model = loadAtAGlance(context)
        provideContent {
            GlanceTheme {
                AtAGlanceSurface(model, model.kind)
            }
        }
    }
}

@Composable
internal fun AtAGlanceSurface(model: AtAGlanceModel, kind: GlancePageKind) {
    val tap = glanceTapIntent(LocalContext.current, kind)
    val card = ColorProvider(Color(0xFF232833), Color(0xFF171A21))
    val ink = ColorProvider(Color(0xFFF4EFE7), Color(0xFFF4EFE7))
    val muted = ColorProvider(Color(0xFFC3C6D0), Color(0xFFC3C6D0))
    val chip = ColorProvider(Color(0xFFB8CCD8), Color(0xFF344653))
    val chipInk = ColorProvider(Color(0xFF233947), Color(0xFFD8E8F0))
    val widgetSize = LocalSize.current
    val compact = widgetSize.height < 64.dp
    val chipSize = (widgetSize.height - 12.dp).coerceIn(30.dp, 48.dp)
    val titleWidth = (widgetSize.width - chipSize - 40.dp).coerceAtLeast(36.dp)
    val contentVerticalPadding = if (compact) 2.dp else 4.dp
    val titleFontSize = if (compact) 12.sp else 15.sp
    val subtitleFontSize = if (compact) 10.sp else 12.sp
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .cornerRadius(24.dp)
            .background(card)
            .clickable(actionStartActivity(tap))
            .padding(horizontal = 12.dp, vertical = contentVerticalPadding),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = GlanceModifier.width(titleWidth)) {
                Text(
                    text = model.title,
                    maxLines = 1,
                    style = TextStyle(color = ink, fontSize = titleFontSize, fontWeight = FontWeight.Medium),
                )
                Text(
                    text = model.timeLine,
                    maxLines = 1,
                    style = TextStyle(color = muted, fontSize = subtitleFontSize),
                )
            }
            Spacer(GlanceModifier.width(8.dp))
            Column(
                modifier = GlanceModifier.size(chipSize).cornerRadius(14.dp).background(chip).padding(3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = weatherGlyph(model.weatherCode),
                    style = TextStyle(color = chipInk, fontSize = if (compact) 8.sp else 10.sp),
                )
                Text(
                    text = model.tempLabel,
                    maxLines = 1,
                    style = TextStyle(color = chipInk, fontSize = if (compact) 10.sp else 11.sp, fontWeight = FontWeight.Medium),
                )
            }
        }
    }
}

private fun weatherGlyph(code: Int?): String = when {
    code == null -> "·"
    code in 0..1 -> "☼"
    code in 51..67 || code in 80..82 || code in 95..99 -> "☂"
    else -> "☁"
}

internal fun glanceTapIntent(context: Context, kind: GlancePageKind): Intent {
    if (kind == GlancePageKind.WHATSAPP) {
        val wa = context.packageManager.getLaunchIntentForPackage("com.whatsapp")
            ?: context.packageManager.getLaunchIntentForPackage("com.whatsapp.w4b")
        if (wa != null) {
            wa.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return wa
        }
    }
    val calendar = context.packageManager.getLaunchIntentForPackage("com.google.android.calendar")
        ?: Intent(Intent.ACTION_VIEW).apply { data = CalendarContract.CONTENT_URI }
    return calendar.apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
}

class NowWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NowWidget()
}

class NowRefreshAction : androidx.glance.appwidget.action.ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: androidx.glance.action.ActionParameters,
    ) {
        NowWidget().updateAll(context)
    }
}
