package app.nimbule.widgets

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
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
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import kotlin.math.roundToInt

/**
 * Pixel At a Glance — next Google Calendar event + live weather chip.
 * Cream pill; weather squircle follows wallpaper colors.
 */
class NowWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val model = loadAtAGlance(context)
        val density = context.resources.displayMetrics.density

        provideContent {
            val size = LocalSize.current
            val w = (size.width.value * density).roundToInt().coerceIn(200, 1200)
            val h = (size.height.value * density).roundToInt().coerceIn(80, 400)
            val pill = AtAGlanceRenderer.render(
                context = context,
                width = w,
                height = h,
                title = model.title,
                timeLine = model.timeLine,
                tempLabel = model.tempLabel,
                weatherCode = model.weatherCode,
                glance = model.glance,
            )
            GlanceTheme {
                AtAGlanceSurface(pill)
            }
        }
    }
}

@Composable
internal fun AtAGlanceSurface(pill: android.graphics.Bitmap) {
    val openCalendar = Intent(Intent.ACTION_VIEW).apply {
        data = CalendarContract.CONTENT_URI
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .padding(start = 4.dp, end = 8.dp, top = 2.dp, bottom = 2.dp)
            .clickable(actionStartActivity(openCalendar)),
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(100.dp)
                .background(ImageProvider(pill)),
        ) {
            Image(
                provider = ImageProvider(pill),
                contentDescription = "At a Glance",
                modifier = GlanceModifier.fillMaxSize(),
            )
        }
    }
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
