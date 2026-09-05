package app.nimbule.widgets

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.size
import app.nimbule.data.PhoneBatteryReader
import app.nimbule.ui.WallpaperTone
import kotlinx.coroutines.launch

class ChargingFlowerWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val density = context.resources.displayMetrics.density
        val sizePx = (148f * density).toInt().coerceIn(280, 640)
        val model = PhoneBatteryReader.read(context)
        val tones = WallpaperTone.resolve(context)
        val bitmap = ChargingFlowerRenderer.render(
            context = context,
            model = model,
            sizePx = sizePx,
            faceArgb = tones.clockFace,
            ringArgb = tones.clockRing,
            fillArgb = tones.accent,
            inkArgb = tones.onClock,
        )
        provideContent {
            GlanceTheme {
                ChargingFlowerContent(bitmap)
            }
        }
    }
}

@Composable
private fun ChargingFlowerContent(bitmap: android.graphics.Bitmap) {
    Box(modifier = GlanceModifier.size(140.dp).fillMaxSize()) {
        Image(
            provider = ImageProvider(bitmap),
            contentDescription = "Battery flower",
            modifier = GlanceModifier.fillMaxSize(),
        )
    }
}

class ChargingFlowerReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ChargingFlowerWidget()

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_POWER_CONNECTED,
            Intent.ACTION_POWER_DISCONNECTED,
            Intent.ACTION_BATTERY_OKAY,
            Intent.ACTION_BATTERY_LOW,
            Intent.ACTION_SCREEN_ON,
            BatteryManager.ACTION_CHARGING,
            BatteryManager.ACTION_DISCHARGING,
            -> {
                ClockTicker.scope.launch {
                    ChargingFlowerWidget().updateAll(context.applicationContext)
                }
            }
        }
    }
}
