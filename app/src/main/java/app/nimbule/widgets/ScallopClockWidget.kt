package app.nimbule.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.action.clickable
import androidx.glance.LocalContext
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.size
import androidx.glance.layout.Box
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ScallopClockWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val density = context.resources.displayMetrics.density
        val sizePx = (148f * density).toInt().coerceIn(280, 640)
        val bitmap = AnalogScallopClockRenderer.render(context, sizePx = sizePx)
        provideContent {
            GlanceTheme {
                ScallopClockContent(bitmap)
            }
        }
    }
}

@Composable
private fun ScallopClockContent(bitmap: android.graphics.Bitmap) {
    val clockIntent = clockAppIntent(LocalContext.current)
    val imageModifier = GlanceModifier
        .size(140.dp)
        .fillMaxSize()
        .clickable(actionStartActivity(clockIntent))

    Box(modifier = imageModifier) {
        Image(
            provider = ImageProvider(bitmap),
            contentDescription = "Scallop analog clock",
            modifier = GlanceModifier.fillMaxSize(),
        )
    }
}

private fun clockAppIntent(context: Context): Intent {
    val packageManager = context.packageManager
    val knownClockPackages = listOf(
        "com.google.android.deskclock",
        "com.android.deskclock",
    )

    val launchIntent = knownClockPackages
        .asSequence()
        .mapNotNull(packageManager::getLaunchIntentForPackage)
        .firstOrNull()

    return (launchIntent ?: Intent(Intent.ACTION_MAIN).setClassName(
        "com.android.deskclock",
        "com.android.deskclock.DeskClockTabActivity",
    )).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

class ScallopClockReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ScallopClockWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        ClockTicker.schedule(context)
    }

    override fun onDisabled(context: Context) {
        ClockTicker.cancel(context)
        super.onDisabled(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_SCREEN_OFF -> ClockTicker.cancel(context)
            Intent.ACTION_SCREEN_ON -> {
                ClockTicker.scope.launch {
                    ScallopClockWidget().updateAll(context.applicationContext)
                    BusLineWidget().updateAll(context.applicationContext)
                }
                ClockTicker.schedule(context)
            }
            ClockTicker.ACTION_TICK,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            -> {
                ClockTicker.scope.launch {
                    ScallopClockWidget().updateAll(context.applicationContext)
                    BusLineWidget().updateAll(context.applicationContext)
                }
                ClockTicker.schedule(context)
            }
        }
    }
}

object ClockTicker {
    const val ACTION_TICK = "app.nimbule.action.CLOCK_TICK"
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun schedule(context: Context) {
        if (!isScreenInteractive(context)) return
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        // RTC (not WAKEUP): fire at the next minute only while the phone is already awake.
        am.set(AlarmManager.RTC, app.nimbule.data.NimbuleTime.nextMinuteEpochMs(), pending(context))
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(context))
    }

    private fun pending(context: Context): PendingIntent {
        val intent = Intent(context, ScallopClockReceiver::class.java).setAction(ACTION_TICK)
        return PendingIntent.getBroadcast(
            context,
            42,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun isScreenInteractive(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isInteractive == true
}
