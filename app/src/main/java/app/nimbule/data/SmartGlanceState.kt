package app.nimbule.data

import android.content.Context
import java.util.Calendar

enum class SmartGlancePalette(val label: String, val background: Int, val foreground: Int, val badge: Int) {
    WARM_SAND("Warm sand", 0xFFF0E1CF.toInt(), 0xFF694B32.toInt(), 0xFF8B6948.toInt()),
    SOFT_LAVENDER("Soft lavender", 0xFFE9E0F5.toInt(), 0xFF513B79.toInt(), 0xFF74559A.toInt()),
    GLACIER_BLUE("Glacier blue", 0xFFDDE8F7.toInt(), 0xFF385879.toInt(), 0xFF4A6B91.toInt()),
    SAGE_GREEN("Sage green", 0xFFE2E9D7.toInt(), 0xFF354B36.toInt(), 0xFF586D45.toInt()),
    DARK_GRAPHITE("Dark graphite", 0xFF252D3F.toInt(), 0xFFF2F4F8.toInt(), 0xFF465674.toInt()),
    DUSTY_PEACH("Dusty peach", 0xFFF3DDE7.toInt(), 0xFF783E59.toInt(), 0xFF985C77.toInt()),
}

/** Small local preference store for Smart Glance interactions and an optional commute window. */
object SmartGlanceState {
    private const val PREFS = "smart_glance_state"
    private const val KEY_SELECTED = "selected_page_id"
    private const val KEY_SELECTED_UNTIL = "selected_page_until"
    private const val KEY_PINNED = "pinned_page_id"
    private const val KEY_DISMISSED = "dismissed_page_ids"
    private const val KEY_CALENDAR = "show_calendar_cards"
    private const val KEY_WHATSAPP = "show_whatsapp_cards"
    private const val KEY_MISSED_CALLS = "show_missed_call_cards"
    private const val KEY_COMMUTE = "commute_enabled"
    private const val KEY_COMMUTE_DAYS = "commute_days_mask"
    private const val KEY_COMMUTE_START = "commute_start_minutes"
    private const val KEY_COMMUTE_END = "commute_end_minutes"
    private const val KEY_COMMUTE_BUS = "commute_bus_enabled"
    private const val KEY_COMMUTE_METRO = "commute_metro_enabled"
    private const val KEY_MANUAL_COMMUTE_UNTIL = "manual_commute_until"
    private const val KEY_PALETTE = "glance_palette"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun palette(context: Context): SmartGlancePalette =
        prefs(context).getString(KEY_PALETTE, null)?.let { stored ->
            SmartGlancePalette.entries.firstOrNull { it.name == stored }
        } ?: SmartGlancePalette.SOFT_LAVENDER

    fun setPalette(context: Context, palette: SmartGlancePalette) {
        prefs(context).edit().putString(KEY_PALETTE, palette.name).apply()
    }

    fun visiblePages(context: Context, pages: List<GlancePage>, nowEpochMs: Long): List<GlancePage> {
        val p = prefs(context)
        val dismissed = p.getStringSet(KEY_DISMISSED, emptySet()).orEmpty()
        val activeDismissals = DismissedCardLedger.activeIds(dismissed, nowEpochMs)
        val retainedDismissals = DismissedCardLedger.pruneExpired(dismissed, nowEpochMs)
        if (retainedDismissals != dismissed) p.edit().putStringSet(KEY_DISMISSED, retainedDismissals).apply()
        return pages.filter { page ->
            page.id !in activeDismissals && when (page.kind) {
                GlancePageKind.REMINDER, GlancePageKind.BIRTHDAY -> p.getBoolean(KEY_CALENDAR, true)
                GlancePageKind.WHATSAPP -> p.getBoolean(KEY_WHATSAPP, true)
                GlancePageKind.COMMUTE -> commuteActive(context, nowEpochMs)
                else -> true
            }
        }
    }

    fun currentPage(context: Context, pages: List<GlancePage>, nowEpochMs: Long): GlancePage {
        val visible = visiblePages(context, pages, nowEpochMs)
        if (visible.isEmpty()) return GlancePage(GlancePageKind.FALLBACK, "Nimbule", "Your day at a glance")
        val p = prefs(context)
        val automatic = GlancePageRanker.pickPrimary(visible)
        val pinned = p.getString(KEY_PINNED, null)
        val selected = p.getString(KEY_SELECTED, null)
        val pinnedPage = visible.firstOrNull { it.id == pinned }
        if (pinnedPage != null && automatic.priority < 95) return pinnedPage
        val selectedPage = visible.firstOrNull { it.id == selected }
        val selectedUntil = p.getLong(KEY_SELECTED_UNTIL, 0L)
        if (selectedPage != null && selectedUntil > nowEpochMs && automatic.priority < 95) return selectedPage
        if (selectedPage != null || selectedUntil <= nowEpochMs) {
            p.edit().remove(KEY_SELECTED).remove(KEY_SELECTED_UNTIL).apply()
        }
        return automatic
    }

    fun select(context: Context, pageId: String) {
        prefs(context).edit()
            .putString(KEY_SELECTED, pageId)
            .putLong(KEY_SELECTED_UNTIL, System.currentTimeMillis() + MANUAL_SELECTION_MS)
            .apply()
    }

    fun next(context: Context, pages: List<GlancePage>, nowEpochMs: Long): GlancePage? {
        val visible = visiblePages(context, pages, nowEpochMs)
        if (visible.isEmpty()) return null
        val ordered = GlancePageRanker.orderedForCarousel(visible)
        val current = currentPage(context, pages, nowEpochMs)
        val index = ordered.indexOfFirst { it.id == current.id }.let { if (it < 0) -1 else it }
        val next = ordered[(index + 1).mod(ordered.size)]
        prefs(context).edit().remove(KEY_PINNED)
            .putString(KEY_SELECTED, next.id)
            .putLong(KEY_SELECTED_UNTIL, nowEpochMs + MANUAL_SELECTION_MS)
            .apply()
        return next
    }

    fun togglePinned(context: Context, page: GlancePage) {
        val p = prefs(context)
        if (p.getString(KEY_PINNED, null) == page.id) {
            p.edit().remove(KEY_PINNED).remove(KEY_SELECTED).remove(KEY_SELECTED_UNTIL).apply()
        } else {
            p.edit().putString(KEY_PINNED, page.id).putString(KEY_SELECTED, page.id)
                .putLong(KEY_SELECTED_UNTIL, Long.MAX_VALUE).apply()
        }
    }

    fun isPinned(context: Context, page: GlancePage): Boolean =
        prefs(context).getString(KEY_PINNED, null) == page.id

    fun pinnedPageId(context: Context): String? = prefs(context).getString(KEY_PINNED, null)

    fun selectedPageId(context: Context): String? = prefs(context).getString(KEY_SELECTED, null)

    fun dismiss(context: Context, page: GlancePage) {
        val p = prefs(context)
        val dismissed = DismissedCardLedger.dismiss(
            encoded = p.getStringSet(KEY_DISMISSED, emptySet()).orEmpty(),
            id = page.id,
            nowEpochMs = System.currentTimeMillis(),
            ttlMs = dismissalTtl(page.kind),
        )
        p.edit()
            .putStringSet(KEY_DISMISSED, dismissed)
            .remove(KEY_SELECTED)
            .remove(KEY_PINNED)
            .remove(KEY_SELECTED_UNTIL)
            .apply()
    }

    private fun dismissalTtl(kind: GlancePageKind): Long = when (kind) {
        GlancePageKind.WHATSAPP -> 6L * 60 * 60_000L
        GlancePageKind.MISSED_CALL -> 12L * 60 * 60_000L
        GlancePageKind.REMINDER, GlancePageKind.BIRTHDAY -> 7L * 24 * 60 * 60_000L
        GlancePageKind.WEATHER -> 6L * 60 * 60_000L
        GlancePageKind.COMMUTE -> 90L * 60_000L
        GlancePageKind.GREETING, GlancePageKind.FALLBACK -> 12L * 60 * 60_000L
    }

    fun notificationsPaused(context: Context): Boolean =
        !prefs(context).getBoolean(KEY_WHATSAPP, true)

    fun setNotificationsPaused(context: Context, paused: Boolean) {
        prefs(context).edit().putBoolean(KEY_WHATSAPP, !paused).apply()
    }

    fun calendarCardsEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_CALENDAR, true)
    fun setCalendarCardsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_CALENDAR, enabled).apply()
    }

    fun whatsappCardsEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_WHATSAPP, true)
    fun setWhatsappCardsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_WHATSAPP, enabled).apply()
    }

    fun missedCallCardsEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_MISSED_CALLS, true)
    fun setMissedCallCardsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_MISSED_CALLS, enabled).apply()
    }

    fun commuteEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_COMMUTE, false)
    fun setCommuteEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_COMMUTE, enabled).apply()
    }

    fun commuteStart(context: Context): Int? = prefs(context).getInt(KEY_COMMUTE_START, -1).takeIf { it >= 0 }
    fun commuteEnd(context: Context): Int? = prefs(context).getInt(KEY_COMMUTE_END, -1).takeIf { it >= 0 }
    fun commuteDays(context: Context): Int = prefs(context).getInt(KEY_COMMUTE_DAYS, WEEKDAYS_MASK)
    fun setCommuteWindow(context: Context, start: Int, end: Int, daysMask: Int) {
        prefs(context).edit()
            .putInt(KEY_COMMUTE_START, start.coerceIn(0, 1439))
            .putInt(KEY_COMMUTE_END, end.coerceIn(0, 1439))
            .putInt(KEY_COMMUTE_DAYS, daysMask)
            .apply()
    }
    fun busCommuteEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_COMMUTE_BUS, true)
    fun setBusCommuteEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_COMMUTE_BUS, enabled).apply()
    }
    fun metroCommuteEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_COMMUTE_METRO, true)
    fun setMetroCommuteEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_COMMUTE_METRO, enabled).apply()
    }

    fun toggleManualCommute(context: Context, nowEpochMs: Long): Boolean {
        val p = prefs(context)
        val wasActive = p.getLong(KEY_MANUAL_COMMUTE_UNTIL, 0L) > nowEpochMs
        p.edit().putLong(KEY_MANUAL_COMMUTE_UNTIL, if (wasActive) 0L else nowEpochMs + MANUAL_COMMUTE_MS).apply()
        return !wasActive
    }

    fun manualCommuteActive(context: Context, nowEpochMs: Long): Boolean =
        prefs(context).getLong(KEY_MANUAL_COMMUTE_UNTIL, 0L) > nowEpochMs

    fun commuteActive(context: Context, nowEpochMs: Long): Boolean {
        val p = prefs(context)
        if (p.getLong(KEY_MANUAL_COMMUTE_UNTIL, 0L) > nowEpochMs) return true
        if (!p.getBoolean(KEY_COMMUTE, false)) return false
        val start = commuteStart(context) ?: return false
        val end = commuteEnd(context) ?: return false
        val cal = Calendar.getInstance().apply { timeInMillis = nowEpochMs }
        val minute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val days = p.getInt(KEY_COMMUTE_DAYS, WEEKDAYS_MASK)
        val day = cal.get(Calendar.DAY_OF_WEEK)
        val todayAllowed = days and (1 shl day) != 0
        return if (start <= end) {
            todayAllowed && minute in start..end
        } else {
            val previousDay = if (day == Calendar.SUNDAY) Calendar.SATURDAY else day - 1
            val previousAllowed = days and (1 shl previousDay) != 0
            (todayAllowed && minute >= start) || (previousAllowed && minute <= end)
        }
    }

    private const val MANUAL_COMMUTE_MS = 90L * 60_000L
    private const val MANUAL_SELECTION_MS = 30L * 60_000L
    private val WEEKDAYS_MASK = (1 shl Calendar.MONDAY) or (1 shl Calendar.TUESDAY) or
        (1 shl Calendar.WEDNESDAY) or (1 shl Calendar.THURSDAY) or (1 shl Calendar.FRIDAY)
}
