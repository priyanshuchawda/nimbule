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
        val event = title.lowercase()
        return "holiday" in cal || "holidays" in cal ||
            listOf("diwali", "christmas", "eid", "ganesh chaturthi", "independence day", "republic day").any(event::contains)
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
            delta < 0 && item.endEpochMs > nowEpochMs -> "Now"
            delta < 0 -> "Ended"
            delta < 60 * 60 * 1000L -> "In ${delta / 60_000L} min"
            delta < 24 * 60 * 60 * 1000L -> "In ${delta / 3_600_000L} hr"
            delta < 48 * 60 * 60 * 1000L -> "Tomorrow"
            else -> "Upcoming"
        }
    }

    @Deprecated("Use ContextualCopy.nextSubtitle", ReplaceWith("ContextualCopy.nextSubtitle(item, nowEpochMs)"))
    fun subtitle(item: CalendarItem, nowEpochMs: Long): String = ContextualCopy.nextSubtitle(item, nowEpochMs)

    fun priorityFor(item: CalendarItem, nowEpochMs: Long): Int {
        if (!item.allDay && item.endEpochMs > 0L && item.endEpochMs <= nowEpochMs) return -1
        if (item.allDay) {
            val eventDate = allDayCivilDate(item.beginEpochMs)
            val today = localCivilDate(nowEpochMs)
            if (eventDate.first < today.first ||
                (eventDate.first == today.first && (eventDate.second < today.second ||
                    (eventDate.second == today.second && eventDate.third < today.third)))
            ) return -1
        }
        if (item.isBirthday && whenLabel(item, nowEpochMs) == "Today") return 55
        if (!item.allDay) {
            val delta = item.beginEpochMs - nowEpochMs
            val category = classify(item.title)
            val horizon = when (category) {
                CalendarCategory.EXAM, CalendarCategory.INTERVIEW -> 3 * 60 * 60_000L
                CalendarCategory.DEADLINE -> 24 * 60 * 60_000L
                CalendarCategory.MEETING -> 60 * 60_000L
                CalendarCategory.GENERAL -> 0L
            }
            return when {
                delta < 0 && item.endEpochMs > nowEpochMs -> if (category == CalendarCategory.EXAM || category == CalendarCategory.INTERVIEW) 96 else 78
                delta in 0..horizon -> when (category) {
                    CalendarCategory.EXAM, CalendarCategory.INTERVIEW -> 96
                    CalendarCategory.DEADLINE -> 91
                    CalendarCategory.MEETING -> 82
                    CalendarCategory.GENERAL -> 72
                }
                delta in 0..24L * 60 * 60_000L -> 68
                delta <= 24L * 60 * 60_000L -> 50
                else -> 0
            }
        }
        return when (whenLabel(item, nowEpochMs)) {
            "Today" -> when {
                item.isHoliday -> 34
                item.isBirthday -> 82
                classify(item.title) == CalendarCategory.EXAM -> 92
                classify(item.title) == CalendarCategory.INTERVIEW -> 88
                classify(item.title) == CalendarCategory.DEADLINE -> 90
                else -> 60
            }
            "Tomorrow" -> when {
                item.isHoliday -> 28
                classify(item.title) == CalendarCategory.EXAM -> 76
                classify(item.title) == CalendarCategory.DEADLINE -> 72
                else -> 40
            }
            else -> 30
        }
    }

    fun toPages(
        items: List<CalendarItem>,
        nowEpochMs: Long,
        weatherTempLabel: String?,
    ): List<GlancePage> {
        return items.mapNotNull { item ->
            val priority = priorityFor(item, nowEpochMs)
            if (priority < 0) return@mapNotNull null
            GlancePage(
                kind = if (item.isBirthday) GlancePageKind.BIRTHDAY else GlancePageKind.REMINDER,
                title = if (item.isBirthday) {
                    if (item.title.contains("birthday", ignoreCase = true)) item.title
                    else "${item.title}'s birthday"
                } else item.title,
                subtitle = ContextualCopy.nextSubtitle(item, nowEpochMs),
                weatherTempLabel = weatherTempLabel,
                priority = priority,
                id = "calendar:${item.beginEpochMs}:${item.title.hashCode()}",
            )
        }
    }

    fun classify(title: String): CalendarCategory {
        val value = title.lowercase()
        return when {
            listOf("exam", "examination", "test", "viva", "practical").any(value::contains) -> CalendarCategory.EXAM
            listOf("deadline", "assignment", "submission", "due", "submit").any(value::contains) -> CalendarCategory.DEADLINE
            listOf("interview", "placement", "recruitment").any(value::contains) -> CalendarCategory.INTERVIEW
            listOf("meeting", "appointment", "lecture", "class").any(value::contains) -> CalendarCategory.MEETING
            else -> CalendarCategory.GENERAL
        }
    }
}

enum class CalendarCategory { EXAM, DEADLINE, INTERVIEW, MEETING, GENERAL }
