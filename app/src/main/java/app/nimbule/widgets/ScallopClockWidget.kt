package app.nimbule.widgets

import app.nimbule.M1Trace
import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
import app.nimbule.data.NimbuleTime
import java.util.Calendar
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
            ClockTicker.ACTION_TICK,
            Intent.ACTION_SCREEN_ON,
            -> {
                ClockTicker.showNow(context)
                ClockTicker.schedule(context)
            }
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            -> {
                AnalogScallopClockRenderer.invalidate()
                ClockTicker.showNow(context, force = true)
                ClockTicker.schedule(context)
            }
        }
    }
}

class ClockTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        M1Trace.section("ClockTickReceiver.onReceive") {
            if (intent.action != ClockTicker.ACTION_TICK) return@section
            ClockTicker.showNow(context)
            ClockTicker.showBusNow(context)
            ClockTicker.schedule(context)
        }
    }
}

object ClockTicker {
    const val ACTION_TICK = "app.nimbule.action.CLOCK_TICK"
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val appContext = java.util.concurrent.atomic.AtomicReference<Context?>()

    private val handler = Handler(Looper.getMainLooper())
    private val schedulingLock = Any()
    private val minuteLock = Any()
    private val busMinuteLock = Any()
    @Volatile private var screenWatch: BroadcastReceiver? = null
    @Volatile private var lastShownMinute: Int = -1
    @Volatile private var lastBusShownMinute: Int = -1
    private val pulse = object : Runnable {
        override fun run() {
            val app = appContext.get() ?: return
            if (!isScreenInteractive(app) || (!hasClock(app) && !hasBus(app))) {
                cancel(app)
                return
            }
            if (hasClock(app)) showNow(app)
            showBusNow(app)
            schedule(app)
        }
    }

    fun attach(context: Context) {
        val app = context.applicationContext
        appContext.set(app)
        if (screenWatch == null) {
            val watch = object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) {
                    M1Trace.section("ClockTicker.screenEvent") {
                        M1Trace.benchEvent(c, "screen_receiver", intent.action.orEmpty())
                        when (intent.action) {
                            Intent.ACTION_SCREEN_OFF -> cancel(c)
                            Intent.ACTION_SCREEN_ON -> {
                                showNow(c)
                                schedule(c)
                                PolaroidUnlock.onScreenOn(c)
                                showBusNow(c, force = true)
                            }
                            Intent.ACTION_USER_PRESENT -> PolaroidUnlock.onUnlocked(c)
                        }
                    }
                }
            }
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            app.registerReceiver(watch, filter, Context.RECEIVER_EXPORTED)
            screenWatch = watch
        }
        showNow(app)
        schedule(app)
        if (isScreenInteractive(app)) showBusNow(app, force = true)
    }

    fun showNow(context: Context, force: Boolean = false) {
        val app = context.applicationContext
        if (!claimMinuteForDisplay(app, force)) return
        scope.launch { ScallopClockFastPush.show(app) }
    }

    fun showBusNow(context: Context, force: Boolean = false) {
        val app = context.applicationContext
        if (!hasBus(app)) return
        val stamp = currentMinuteStamp()
        val shouldShow = synchronized(busMinuteLock) {
            if (!force && stamp == lastBusShownMinute) false else {
                lastBusShownMinute = stamp
                true
            }
        }
        if (shouldShow) scope.launch { BusLineFastPush.show(app) }
    }

    /** Synchronous publication used by bounded goAsync refresh batches. */
    fun showNowAndWait(context: Context, force: Boolean = false) {
        val app = context.applicationContext
        if (!claimMinuteForDisplay(app, force)) return
        ScallopClockFastPush.show(app)
    }

    private fun claimMinuteForDisplay(context: Context, force: Boolean): Boolean {
        if (!hasClock(context)) return false
        val stamp = currentMinuteStamp()
        return synchronized(minuteLock) {
            if (!force && stamp == lastShownMinute) {
                false
            } else {
                lastShownMinute = stamp
                true
            }
        }
    }

    private fun currentMinuteStamp(): Int {
        val cal = NimbuleTime.calendar()
        return cal.get(Calendar.YEAR) * 366 * 24 * 60 +
            cal.get(Calendar.DAY_OF_YEAR) * 24 * 60 +
            cal.get(Calendar.HOUR_OF_DAY) * 60 +
            cal.get(Calendar.MINUTE)
    }

    fun schedule(context: Context) {
        val app = context.applicationContext
        synchronized(schedulingLock) {
            appContext.set(app)
            handler.removeCallbacks(pulse)
            val clockPlaced = hasClock(app)
            val busPlaced = hasBus(app)
            if ((!clockPlaced && !busPlaced) || !isScreenInteractive(app)) {
                app.getSystemService(AlarmManager::class.java)?.cancel(pending(app))
                return
            }
            val am = app.getSystemService(AlarmManager::class.java)
            if (clockPlaced && am != null) {
                val at = NimbuleTime.nextMinuteEpochMs()
                val pi = pending(app)
                try {
                    if (am.canScheduleExactAlarms()) {
                        am.setExact(AlarmManager.RTC, at, pi)
                    } else {
                        am.setWindow(AlarmManager.RTC, at, 20_000L, pi)
                    }
                } catch (_: SecurityException) {
                    am.setWindow(AlarmManager.RTC, at, 20_000L, pi)
                }
            } else {
                am?.cancel(pending(app))
            }
            handler.postDelayed(pulse, msUntilNextMinute())
        }
    }

    fun cancel(context: Context) {
        synchronized(schedulingLock) {
            handler.removeCallbacks(pulse)
            context.getSystemService(AlarmManager::class.java)?.cancel(pending(context))
        }
    }

    private fun pending(context: Context): PendingIntent {
        val intent = Intent(context, ClockTickReceiver::class.java).setAction(ACTION_TICK)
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

    private fun hasClock(context: Context): Boolean =
        hasWidget(context, ScallopClockReceiver::class.java)

    private fun hasBus(context: Context): Boolean =
        hasWidget(context, BusLineReceiver::class.java)

    private fun hasWidget(context: Context, receiver: Class<out BroadcastReceiver>): Boolean {
        val mgr = AppWidgetManager.getInstance(context.applicationContext)
        return mgr.getAppWidgetIds(ComponentName(context.applicationContext, receiver)).isNotEmpty()
    }
}
