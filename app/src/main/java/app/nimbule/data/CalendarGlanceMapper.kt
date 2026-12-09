package app.nimbule.data

import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class CalendarItem(
    val title: String,
    val beginEpochMs: Long,
    val allDay: Boolean,
    val isBirthday: Boolean,
    val calendarName: String = "",
    val isHoliday: Boolean = false,
    val endEpochMs: Long = 0L,
)

object CalendarGlanceMapper {
    fun detectBirthday(title: String): Boolean {
        val t = title.lowercase()
        return "birthday" in t || "b'day" in t || "bday" in t
    }

    fun detectHoliday(title: String, calendarName: String): Boolean {
        val cal = calendarName.lowercase()
        return "holiday" in cal || "holidays" in cal
    }

    /** All-day Android events are midnight UTC of that calendar day. */
    fun allDayCivilDate(beginUtcMs: Long): Triple<Int, Int, Int> {
        val c = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = beginUtcMs }
        return Triple(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))
    }

    fun localCivilDate(nowEpochMs: Long, tz: TimeZone = NimbuleTime.IST): Triple<Int, Int, Int> {
        val c = Calendar.getInstance(tz).apply { timeInMillis = nowEpochMs }
        return Triple(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))
    }

    fun whenLabel(item: CalendarItem, nowEpochMs: Long): String {
        if (item.allDay) {
            val event = allDayCivilDate(item.beginEpochMs)
            val today = localCivilDate(nowEpochMs)
            val tomorrow = localCivilDate(nowEpochMs + TimeUnit.DAYS.toMillis(1))
            return when (event) {
                today -> "Today"
                tomorrow -> "Tomorrow"
                else -> {
                    val c = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                        timeInMillis = item.beginEpochMs
                    }
                    java.text.SimpleDateFormat("MMM d", java.util.Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }.format(c.time).uppercase(java.util.Locale.US)
                }
            }
        }
        val delta = item.beginEpochMs - nowEpochMs
        return when {
            delta < 0 -> "Now"
            delta < 60 * 60 * 1000L -> "In ${delta / 60_000L} min"
            delta < 24 * 60 * 60 * 1000L -> "In ${delta / 3_600_000L} hr"
            delta < 48 * 60 * 60 * 1000L -> "Tomorrow"
            else -> "Upcoming"
        }
    }

    @Deprecated("Use ContextualCopy.nextSubtitle", ReplaceWith("ContextualCopy.nextSubtitle(item, nowEpochMs)"))
    fun subtitle(item: CalendarItem, nowEpochMs: Long): String = ContextualCopy.nextSubtitle(item, nowEpochMs)

    fun priorityFor(item: CalendarItem, nowEpochMs: Long): Int {
        if (item.isBirthday && whenLabel(item, nowEpochMs) == "Today") return 90
        if (!item.allDay) {
            val delta = item.beginEpochMs - nowEpochMs
            return when {
                delta in -15 * 60_000L..30 * 60_000L -> 95
                delta in 0..NowMomentPicker.EVENT_SOON_MS -> 88
                delta in 0..24L * 60 * 60_000L -> 72
                else -> 50
            }
        }
        return when (whenLabel(item, nowEpochMs)) {
            "Today" -> if (item.isHoliday) 68 else 60
            "Tomorrow" -> if (item.isHoliday) 52 else 40
            else -> 30
        }
    }

    fun toPages(
        items: List<CalendarItem>,
        nowEpochMs: Long,
        weatherTempLabel: String?,
    ): List<GlancePage> {
        return items.map { item ->
            GlancePage(
                kind = if (item.isBirthday) GlancePageKind.BIRTHDAY else GlancePageKind.REMINDER,
                title = if (item.isBirthday) {
                    if (item.title.contains("birthday", ignoreCase = true)) item.title
                    else "${item.title}'s birthday"
                } else item.title,
                subtitle = ContextualCopy.nextSubtitle(item, nowEpochMs),
                weatherTempLabel = weatherTempLabel,
                priority = priorityFor(item, nowEpochMs),
                id = "calendar:${item.beginEpochMs}:${item.title.hashCode()}",
            )
        }
    }
}
