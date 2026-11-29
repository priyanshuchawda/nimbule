package app.nimbule.widgets

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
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
import androidx.glance.appwidget.action.actionSendBroadcast
import app.nimbule.M1Trace
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import app.nimbule.data.BusPlaceStore
import app.nimbule.data.BusPlaces
import app.nimbule.ui.Bus165Activity
import kotlin.math.roundToInt

class BusLineWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) =
        M1Trace.asyncSpan("BusLineWidget.provideGlance") {
        val density = context.resources.displayMetrics.density
        val tap = Intent(context, Bus165Activity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val cycle = Intent(context, BusLineCycleReceiver::class.java).setAction(BusLineReceiver.ACTION_CYCLE)
        provideContent {
            val size = LocalSize.current
            val w = (size.width.value * density).roundToInt()
            val h = (size.height.value * density).roundToInt()
            val glance = BusPlaces.glance(BusPlaceStore.get(context))
            val face = BusLineCache.face(context, glance, w, h)
            val chipPx = BusLineRenderer.chipPx(h)
            BusLineCache.prefetchAll(context, w, h)
            GlanceTheme {
                BusLineContent(
                    face = face,
                    chipDp = (chipPx / density),
                    insetDp = (BusLineRenderer.chipInset(h) / density),
                    tap = tap,
                    cycle = cycle,
                )
            }
        }
    }
}

@Composable
private fun BusLineContent(
    face: android.graphics.Bitmap,
    chipDp: Float,
    insetDp: Float,
    tap: Intent,
    cycle: Intent,
) {
    val ghost = ColorProvider(Color(0x01000000), Color(0x01000000))
    Box(modifier = GlanceModifier.fillMaxSize()) {
        Image(
            provider = ImageProvider(face),
            contentDescription = "Next bus. Tap times for the list.",
            modifier = GlanceModifier.fillMaxSize(),
        )
        Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = GlanceModifier
                    .defaultWeight()
                    .fillMaxHeight()
                    .background(ghost)
                    .clickable(actionStartActivity(tap)),
            ) {}
            Box(
                modifier = GlanceModifier
                    .padding(end = insetDp.dp)
                    .size(chipDp.dp)
                    .background(ghost)
                    .clickable(actionSendBroadcast(cycle)),
            ) {}
        }
    }
}

class BusLineReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BusLineWidget()

    companion object {
        const val ACTION_CYCLE = "app.nimbule.action.BUS_CYCLE"
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        BusLineFastPush.show(context, BusPlaceStore.get(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_SCREEN_ON,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            -> BusLineFastPush.show(context, BusPlaceStore.get(context))
        }
    }
}

class BusLineCycleReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BusLineReceiver.ACTION_CYCLE) return
        M1Trace.section("BusLineCycleReceiver.onReceive") {
            val next = BusPlaceStore.cycle(context)
            BusLineFastPush.show(context, next)
        }
    }
}
