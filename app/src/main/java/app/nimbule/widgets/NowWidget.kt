package app.nimbule.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViews.RemoteCollectionItems
import app.nimbule.R
import app.nimbule.data.GlancePage
import app.nimbule.data.GlancePageKind
import app.nimbule.data.SmartGlanceState
import app.nimbule.ui.GlanceControlsActivity
import app.nimbule.ui.WeatherDetailsActivity
import app.nimbule.ui.WallpaperTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pre-renders ranked cards into a host-advanced RemoteViews collection. Rotation does no app work. */
class NowWidget {
    suspend fun updateAll(context: Context) = withContext(Dispatchers.Default) {
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app)
        val component = ComponentName(app, NowWidgetReceiver::class.java)
        val ids = manager.getAppWidgetIds(component)
        if (ids.isEmpty()) return@withContext

        val all = loadAtAGlancePages(app)
        val pages = all.ifEmpty {
            listOf(
                AtAGlanceModel(
                    title = "Nimbule",
                    timeLine = "Nothing needs your attention",
                    tempLabel = "—°C",
                    weatherCode = null,
                    glance = WallpaperTone.resolve(app).glance,
                    kind = GlancePageKind.FALLBACK,
                ),
            )
        }
        val glancePages = pages.map { it.asGlancePage() }
        val selected = SmartGlanceState.currentPage(app, glancePages, System.currentTimeMillis())
        val urgent = pages.firstOrNull { it.priority >= HOLD_PRIORITY }
        val visiblePages = if (urgent != null) listOf(urgent) else pages.take(MAX_CARDS)
        val selectedIndex = visiblePages.indexOfFirst { it.pageId == selected.id }.let { if (it >= 0) it else 0 }
        val density = app.resources.displayMetrics.density
        val widthPx = (app.resources.displayMetrics.widthPixels - 32 * density).toInt().coerceAtLeast(240)
        val bitmapScale = 0.65f
        val itemViews = visiblePages.mapIndexed { index, model ->
            val bmp = AtAGlanceRenderer.render(
                context = app,
                width = (widthPx * bitmapScale).toInt().coerceAtLeast(200),
                height = (CARD_HEIGHT_DP * density * bitmapScale).toInt().coerceAtLeast(56),
                title = model.title,
                timeLine = model.timeLine,
                tempLabel = model.tempLabel,
                weatherCode = model.weatherCode,
                glance = model.glance,
                kind = model.kind,
            )
            RemoteViews(app.packageName, R.layout.widget_now_card).apply {
                setImageViewBitmap(R.id.now_card_image, bmp)
                setViewVisibility(R.id.now_pager, if (visiblePages.size > 1) android.view.View.VISIBLE else android.view.View.GONE)
                setViewVisibility(R.id.now_previous, if (visiblePages.size > 1) android.view.View.VISIBLE else android.view.View.GONE)
                setViewVisibility(R.id.now_next, if (visiblePages.size > 1) android.view.View.VISIBLE else android.view.View.GONE)
                setTextViewText(R.id.now_previous, "‹")
                setTextViewText(R.id.now_next, "›")
                for (dotIndex in 0 until MAX_CARDS) {
                    val dotId = DOT_IDS[dotIndex]
                    val exists = dotIndex < visiblePages.size
                    setViewVisibility(dotId, if (exists) android.view.View.VISIBLE else android.view.View.GONE)
                    if (exists) {
                        setTextViewText(dotId, if (dotIndex == index) "━" else "•")
                        setTextColor(dotId, if (dotIndex == index) 0xFFE8DDF8.toInt() else 0xFF81849B.toInt())
                        setOnClickFillInIntent(dotId, navigationIntent(visiblePages[dotIndex], dotIndex))
                    }
                }
                setOnClickFillInIntent(R.id.now_card_image, openIntent(model))
                setOnClickFillInIntent(R.id.now_previous, navigationIntent(visiblePages[(index - 1 + visiblePages.size) % visiblePages.size], (index - 1 + visiblePages.size) % visiblePages.size))
                setOnClickFillInIntent(R.id.now_next, navigationIntent(visiblePages[(index + 1) % visiblePages.size], (index + 1) % visiblePages.size))
                setOnClickFillInIntent(R.id.now_menu, actionIntent(ACTION_MENU))
                setOnClickFillInIntent(R.id.now_weather, actionIntent(ACTION_WEATHER))
            }
        }
        val collection = RemoteCollectionItems.Builder().apply {
            setHasStableIds(true)
            setViewTypeCount(1)
            itemViews.forEachIndexed { index, views -> addItem(index.toLong(), views) }
        }.build()
        val templateIntent = Intent(app, NowWidgetReceiver::class.java).setAction(ACTION_CLICK)
        val template = PendingIntent.getBroadcast(
            app,
            0,
            templateIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        val root = RemoteViews(app.packageName, R.layout.widget_now_carousel).apply {
            setRemoteAdapter(R.id.now_carousel, collection)
            setPendingIntentTemplate(R.id.now_carousel, template)
            setDisplayedChild(R.id.now_carousel, selectedIndex)
        }
        ids.forEach { id -> manager.updateAppWidget(id, root) }
    }

    private fun AtAGlanceModel.asGlancePage() = GlancePage(
        kind = kind,
        title = title,
        subtitle = timeLine,
        id = pageId,
        priority = priority,
    )

    private fun navigationIntent(model: AtAGlanceModel, index: Int) = Intent().apply {
        putExtra(EXTRA_ACTION, ACTION_NAVIGATE)
        putExtra(EXTRA_INDEX, index)
        putExtra(EXTRA_PAGE_ID, model.pageId)
    }

    private fun openIntent(model: AtAGlanceModel) = Intent().apply {
        putExtra(EXTRA_ACTION, ACTION_OPEN)
        putExtra(EXTRA_KIND, model.kind.name)
        putExtra(EXTRA_PAGE_ID, model.pageId)
    }

    private fun actionIntent(action: String) = Intent().putExtra(EXTRA_ACTION, action)

    companion object {
        const val ACTION_CLICK = "app.nimbule.action.NOW_WIDGET_CLICK"
        const val EXTRA_ACTION = "action"
        const val EXTRA_INDEX = "index"
        const val EXTRA_PAGE_ID = "page_id"
        const val EXTRA_KIND = "kind"
        const val HOLD_PRIORITY = 85
        const val MAX_CARDS = 5
        const val CARD_HEIGHT_DP = 44
        const val ACTION_NAVIGATE = "navigate"
        const val ACTION_OPEN = "open"
        const val ACTION_MENU = "menu"
        const val ACTION_WEATHER = "weather"
        private val DOT_IDS = intArrayOf(R.id.now_dot_0, R.id.now_dot_1, R.id.now_dot_2, R.id.now_dot_3, R.id.now_dot_4)
    }
}

class NowWidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try { NowWidget().updateAll(context) } finally { pending.finish() }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != NowWidget.ACTION_CLICK) return
        when (intent.getStringExtra(NowWidget.EXTRA_ACTION)) {
            NowWidget.ACTION_NAVIGATE -> {
                val pageId = intent.getStringExtra(NowWidget.EXTRA_PAGE_ID).orEmpty()
                if (pageId.isNotEmpty()) SmartGlanceState.select(context, pageId)
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                val index = intent.getIntExtra(NowWidget.EXTRA_INDEX, 0)
                val update = RemoteViews(context.packageName, R.layout.widget_now_carousel).apply {
                    setDisplayedChild(R.id.now_carousel, index)
                }
                val manager = AppWidgetManager.getInstance(context)
                if (id != AppWidgetManager.INVALID_APPWIDGET_ID) manager.partiallyUpdateAppWidget(id, update)
                else manager.partiallyUpdateAppWidget(
                    manager.getAppWidgetIds(ComponentName(context, NowWidgetReceiver::class.java)),
                    update,
                )
            }
            NowWidget.ACTION_MENU -> context.startActivity(Intent(context, GlanceControlsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            NowWidget.ACTION_WEATHER -> context.startActivity(Intent(context, WeatherDetailsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            NowWidget.ACTION_OPEN -> {
                val kind = runCatching { GlancePageKind.valueOf(intent.getStringExtra(NowWidget.EXTRA_KIND).orEmpty()) }.getOrDefault(GlancePageKind.FALLBACK)
                val pageId = intent.getStringExtra(NowWidget.EXTRA_PAGE_ID).orEmpty()
                context.startActivity(glanceTapIntent(context, kind, pageId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}

internal fun glanceTapIntent(context: Context, kind: GlancePageKind, pageId: String = ""): Intent {
    if (kind == GlancePageKind.WEATHER) return Intent(context, WeatherDetailsActivity::class.java)
    if (kind == GlancePageKind.MISSED_CALL) {
        return Intent(Intent.ACTION_VIEW, android.provider.CallLog.Calls.CONTENT_URI)
    }
    if (kind == GlancePageKind.WHATSAPP) {
        context.packageManager.getLaunchIntentForPackage("com.whatsapp")?.let { return it }
        context.packageManager.getLaunchIntentForPackage("com.whatsapp.w4b")?.let { return it }
    }
    if (kind == GlancePageKind.COMMUTE) {
        val destination = if (pageId.endsWith(":metro", ignoreCase = true)) {
            app.nimbule.ui.MetroMapActivity::class.java
        } else {
            app.nimbule.ui.PmpmlBusMapActivity::class.java
        }
        return Intent(context, destination)
    }
    if (kind == GlancePageKind.GREETING || kind == GlancePageKind.FALLBACK) {
        return Intent(context, app.nimbule.ui.MainActivity::class.java)
    }
    val calendar = context.packageManager.getLaunchIntentForPackage("com.google.android.calendar")
        ?: Intent(Intent.ACTION_VIEW).apply { data = android.provider.CalendarContract.CONTENT_URI }
    return calendar
}
