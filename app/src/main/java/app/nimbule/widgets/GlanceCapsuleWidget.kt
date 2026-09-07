package app.nimbule.widgets

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import kotlin.math.roundToInt

/** Pixel At a Glance pill — ranked next-thing: WhatsApp, calendar, greeting + weather chip. */
class GlanceCapsuleWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val model = loadAtAGlance(context)
        val density = context.resources.displayMetrics.density

        provideContent {
            val size = LocalSize.current
            val w = (size.width.value * density).roundToInt().coerceIn(200, 1200)
            val h = (size.height.value * density).roundToInt().coerceIn(56, 400)
            val pill = AtAGlanceRenderer.render(
                context = context,
                width = w,
                height = h,
                title = model.title,
                timeLine = model.timeLine,
                tempLabel = model.tempLabel,
                weatherCode = model.weatherCode,
                glance = model.glance,
                kind = model.kind,
            )
            GlanceTheme {
                AtAGlanceSurface(pill, model.kind)
            }
        }
    }
}

class GlanceCapsuleReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlanceCapsuleWidget()
}

class GlanceNextPageAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        GlanceCapsuleWidget().updateAll(context)
    }
}
