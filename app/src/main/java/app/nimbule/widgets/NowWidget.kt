package app.nimbule.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.util.TypedValue
import android.view.View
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

/** Supplies ranked native RemoteViews cards to a host-advanced collection. Rotation does no app work. */
class NowWidget {
    suspend fun updateAll(context: Context, onlyWidgetIds: IntArray? = null) = withContext(Dispatchers.Default) {
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app)
        val component = ComponentName(app, NowWidgetReceiver::class.java)
        val installedIds = manager.getAppWidgetIds(component)
        val ids = onlyWidgetIds?.filter { it in installedIds }?.toIntArray() ?: installedIds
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
        val templateIntent = Intent(app, NowWidgetReceiver::class.java).setAction(ACTION_CLICK)
        val template = PendingIntent.getBroadcast(
            app,
            0,
            templateIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        ids.forEach { id ->
            val options = manager.getAppWidgetOptions(id)
            val widthDp = widgetWidthDp(options)
            val heightDp = widgetHeightDp(options)
            // Use the host-assigned area. HyperOS may retain a taller allocation than the
            // provider's minimum; filling it avoids a small pill floating in blank space.
            val cardHeightDp = (heightDp - OUTER_INSET_DP * 2).coerceAtLeast(MIN_CARD_HEIGHT_DP)
            val tall = cardHeightDp >= TALL_PAGER_THRESHOLD_DP
            val badgeHeightDp = (cardHeightDp - BADGE_VERTICAL_INSET_DP).coerceAtLeast(40)
            val badgeWidthDp = (badgeHeightDp * BADGE_WIDTH_RATIO)
                .toInt().coerceIn(44, minOf(MAX_BADGE_WIDTH_DP, (widthDp * 0.36f).toInt().coerceAtLeast(44)))
            val titleSp = (cardHeightDp * 0.18f).coerceIn(16f, 34f)
            val subtitleSp = (cardHeightDp * 0.125f).coerceIn(12f, 24f)
            val itemViews = visiblePages.mapIndexed { index, model ->
                RemoteViews(app.packageName, R.layout.widget_now_card).apply {
                    setTextViewText(R.id.now_title, model.title)
                    setTextViewText(R.id.now_subtitle, model.timeLine)
                    setTextViewText(R.id.now_weather_icon, weatherGlyph(model.weatherCode))
                    setTextViewText(R.id.now_temperature, model.tempLabel)
                    setTextColor(R.id.now_title, model.glance.ink)
                    setTextColor(R.id.now_subtitle, model.glance.inkMuted)
                    setTextColor(R.id.now_weather_icon, model.glance.onChip)
                    setTextColor(R.id.now_temperature, model.glance.onChip)
                    setColorStateList(R.id.now_capsule, "setBackgroundTintList", ColorStateList.valueOf(model.glance.pill))
                    setColorStateList(R.id.now_weather, "setBackgroundTintList", ColorStateList.valueOf(model.glance.chip))
                    setTextViewTextSize(R.id.now_title, TypedValue.COMPLEX_UNIT_SP, minOf(titleSp, if (widthDp in 1..220) 22f else titleSp))
                    setTextViewTextSize(R.id.now_subtitle, TypedValue.COMPLEX_UNIT_SP, minOf(subtitleSp, if (widthDp in 1..220) 16f else subtitleSp))
                    // Size the collection item itself. Root RemoteViews actions cannot resize
                    // children supplied by a RemoteCollectionItems adapter.
                    setViewLayoutHeight(R.id.now_capsule, cardHeightDp.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
                    setViewLayoutHeight(R.id.now_weather, badgeHeightDp.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
                    setViewLayoutWidth(R.id.now_weather, badgeWidthDp.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
                    val iconHeightDp = (badgeHeightDp * 0.55f).toInt()
                    setViewLayoutHeight(R.id.now_weather_icon, iconHeightDp.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
                    setViewLayoutHeight(R.id.now_temperature, (badgeHeightDp - iconHeightDp).toFloat(), TypedValue.COMPLEX_UNIT_DIP)
                    setTextViewTextSize(R.id.now_weather_icon, TypedValue.COMPLEX_UNIT_SP, (badgeHeightDp * 0.28f).coerceIn(17f, 42f))
                    setTextViewTextSize(R.id.now_temperature, TypedValue.COMPLEX_UNIT_SP, (badgeHeightDp * 0.19f).coerceIn(11f, 28f))
                    setViewLayoutWidth(R.id.now_menu, if (tall) 44f else 28f, TypedValue.COMPLEX_UNIT_DIP)
                    setTextViewTextSize(R.id.now_menu, TypedValue.COMPLEX_UNIT_SP, if (tall) 28f else 19f)
                    val showPager = visiblePages.size > 1
                    setViewVisibility(R.id.now_pager, if (showPager && !tall) View.VISIBLE else View.GONE)
                    setViewVisibility(R.id.now_pager_tall, if (showPager && tall) View.VISIBLE else View.GONE)
                    setViewLayoutWidth(
                        R.id.now_pager,
                        (40 + 14 * visiblePages.size).toFloat(),
                        TypedValue.COMPLEX_UNIT_DIP,
                    )
                    setViewLayoutWidth(R.id.now_pager_tall, 32f, TypedValue.COMPLEX_UNIT_DIP)
                    setViewVisibility(R.id.now_previous, if (showPager && !tall) View.VISIBLE else View.GONE)
                    setViewVisibility(R.id.now_next, if (showPager && !tall) View.VISIBLE else View.GONE)
                    setViewVisibility(R.id.now_previous_tall, if (showPager && tall) View.VISIBLE else View.GONE)
                    setViewVisibility(R.id.now_next_tall, if (showPager && tall) View.VISIBLE else View.GONE)
                    setViewLayoutWidth(R.id.now_previous, 20f, TypedValue.COMPLEX_UNIT_DIP)
                    setViewLayoutHeight(R.id.now_previous, cardHeightDp.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
                    setViewLayoutWidth(R.id.now_next, 20f, TypedValue.COMPLEX_UNIT_DIP)
                    setViewLayoutHeight(R.id.now_next, cardHeightDp.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
                    setTextViewText(R.id.now_previous, "‹")
                    setTextViewText(R.id.now_next, "›")
                    for (dotIndex in 0 until MAX_CARDS) {
                        val dotId = DOT_IDS[dotIndex]
                        val tallDotId = TALL_DOT_IDS[dotIndex]
                        val exists = dotIndex < visiblePages.size
                        setViewVisibility(dotId, if (exists && !tall) View.VISIBLE else View.GONE)
                        setViewVisibility(tallDotId, if (exists && tall) View.VISIBLE else View.GONE)
                        setViewLayoutWidth(dotId, 14f, TypedValue.COMPLEX_UNIT_DIP)
                        setViewLayoutHeight(dotId, cardHeightDp.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
                        setViewLayoutWidth(tallDotId, 24f, TypedValue.COMPLEX_UNIT_DIP)
                        setViewLayoutHeight(tallDotId, 16f, TypedValue.COMPLEX_UNIT_DIP)
                        if (exists) {
                            setTextViewText(dotId, if (dotIndex == index) "━" else "•")
                            setTextViewText(tallDotId, if (dotIndex == index) "━" else "•")
                            setTextColor(dotId, if (dotIndex == index) model.glance.ink else model.glance.inkMuted)
                            setTextColor(tallDotId, if (dotIndex == index) model.glance.ink else model.glance.inkMuted)
                            setOnClickFillInIntent(dotId, navigationIntent(visiblePages[dotIndex], dotIndex))
                            setOnClickFillInIntent(tallDotId, navigationIntent(visiblePages[dotIndex], dotIndex))
                        }
                    }
                    setOnClickFillInIntent(R.id.now_content, openIntent(model))
                    setOnClickFillInIntent(R.id.now_previous, navigationIntent(visiblePages[(index - 1 + visiblePages.size) % visiblePages.size], (index - 1 + visiblePages.size) % visiblePages.size))
                    setOnClickFillInIntent(R.id.now_next, navigationIntent(visiblePages[(index + 1) % visiblePages.size], (index + 1) % visiblePages.size))
                    setOnClickFillInIntent(R.id.now_previous_tall, navigationIntent(visiblePages[(index - 1 + visiblePages.size) % visiblePages.size], (index - 1 + visiblePages.size) % visiblePages.size))
                    setOnClickFillInIntent(R.id.now_next_tall, navigationIntent(visiblePages[(index + 1) % visiblePages.size], (index + 1) % visiblePages.size))
                    setOnClickFillInIntent(R.id.now_menu, actionIntent(ACTION_MENU))
                    setOnClickFillInIntent(R.id.now_weather, actionIntent(ACTION_WEATHER))
                }
            }
            val collection = RemoteCollectionItems.Builder().apply {
                setHasStableIds(true)
                setViewTypeCount(1)
                itemViews.forEachIndexed { index, views -> addItem(index.toLong(), views) }
            }.build()
            val root = RemoteViews(app.packageName, R.layout.widget_now_carousel).apply {
                setRemoteAdapter(R.id.now_carousel, collection)
                setPendingIntentTemplate(R.id.now_carousel, template)
                setDisplayedChild(R.id.now_carousel, selectedIndex)
            }
            manager.updateAppWidget(id, root)
        }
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

    private fun widgetWidthDp(options: Bundle): Int {
        val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val maxWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
        return maxOf(minWidth, maxWidth)
    }

    private fun widgetHeightDp(options: Bundle): Int {
        val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
        val maxHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        return maxOf(minHeight, maxHeight)
    }

    private fun weatherGlyph(code: Int?): String = when (code) {
        null -> "☼"
        0, 1 -> "☀"
        2, 3 -> "☁"
        45, 48 -> "≋"
        in 51..67, in 80..82 -> "☂"
        in 71..77, 85, 86 -> "❄"
        in 95..99 -> "ϟ"
        else -> "☼"
    }

    companion object {
        const val ACTION_CLICK = "app.nimbule.action.NOW_WIDGET_CLICK"
        const val EXTRA_ACTION = "action"
        const val EXTRA_INDEX = "index"
        const val EXTRA_PAGE_ID = "page_id"
        const val EXTRA_KIND = "kind"
        const val HOLD_PRIORITY = 85
        const val MAX_CARDS = 5
        const val OUTER_INSET_DP = 4
        const val MIN_CARD_HEIGHT_DP = 48
        const val BADGE_VERTICAL_INSET_DP = 12
        const val MAX_BADGE_WIDTH_DP = 132
        const val BADGE_WIDTH_RATIO = 0.72f
        const val TALL_PAGER_THRESHOLD_DP = 124
        const val ACTION_NAVIGATE = "navigate"
        const val ACTION_OPEN = "open"
        const val ACTION_MENU = "menu"
        const val ACTION_WEATHER = "weather"
        private val DOT_IDS = intArrayOf(R.id.now_dot_0, R.id.now_dot_1, R.id.now_dot_2, R.id.now_dot_3, R.id.now_dot_4)
        private val TALL_DOT_IDS = intArrayOf(R.id.now_tall_dot_0, R.id.now_tall_dot_1, R.id.now_tall_dot_2, R.id.now_tall_dot_3, R.id.now_tall_dot_4)
    }
}

class NowWidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try { NowWidget().updateAll(context) } finally { pending.finish() }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                NowWidget().updateAll(context, intArrayOf(appWidgetId))
            } finally {
                pending.finish()
            }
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
