package app.nimbule.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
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
import androidx.glance.action.clickable
import androidx.glance.LocalContext
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.size
import androidx.glance.layout.Box
import app.nimbule.data.BusPlaceStore
import app.nimbule.data.NimbuleTime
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
        ClockTicker.attach(context)
        ClockTicker.showNow(context)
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
            Intent.ACTION_SCREEN_ON,
            ClockTicker.ACTION_TICK,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            -> {
                ClockTicker.showNow(context)
                ClockTicker.schedule(context)
            }
        }
    }
}

object ClockTicker {
    const val ACTION_TICK = "app.nimbule.action.CLOCK_TICK"
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var screenWatch: BroadcastReceiver? = null
    @Volatile private var pulseContext: Context? = null
    private val pulse = object : Runnable {
        override fun run() {
            val app = pulseContext ?: return
            if (!isScreenInteractive(app)) return
            showNow(app)
            schedule(app)
            handler.postDelayed(this, msUntilNextMinute())
        }
    }

    fun attach(context: Context) {
        val app = context.applicationContext
        if (screenWatch == null) {
            val watch = object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) {
                    when (intent.action) {
                        Intent.ACTION_SCREEN_OFF -> {
                            cancel(c)
                            PolaroidUnlock.onScreenOff(c)
                        }
                        Intent.ACTION_SCREEN_ON,
                        Intent.ACTION_USER_PRESENT,
                        -> {
                            showNow(c)
                            schedule(c)
                            PolaroidUnlock.onUnlocked(c)
                        }
                    }
                }
            }
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(watch, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                app.registerReceiver(watch, filter)
            }
            screenWatch = watch
        }
        showNow(app)
        schedule(app)
    }

    fun showNow(context: Context) {
        ScallopClockFastPush.show(context)
        BusLineFastPush.show(context, BusPlaceStore.get(context))
    }

    fun schedule(context: Context) {
        val app = context.applicationContext
        pulseContext = app
        handler.removeCallbacks(pulse)
        if (!isScreenInteractive(app)) return
        val am = app.getSystemService(AlarmManager::class.java)
        val at = NimbuleTime.nextMinuteEpochMs()
        if (am != null) {
            val pi = pending(app)
            try {
                if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                    am.setExact(AlarmManager.RTC, at, pi)
                } else {
                    am.setWindow(AlarmManager.RTC, at, 20_000L, pi)
                }
            } catch (_: SecurityException) {
                am.setWindow(AlarmManager.RTC, at, 20_000L, pi)
            }
        }
        handler.postDelayed(pulse, msUntilNextMinute())
    }

    fun cancel(context: Context) {
        handler.removeCallbacks(pulse)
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

    private fun msUntilNextMinute(): Long =
        (NimbuleTime.nextMinuteEpochMs() - System.currentTimeMillis())
            .coerceIn(250L, 60_000L)

    private fun isScreenInteractive(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isInteractive == true
}
