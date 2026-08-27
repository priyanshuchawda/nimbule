package app.nimbule.data

data class CalendarItem(
    val title: String,
    val beginEpochMs: Long,
    val allDay: Boolean,
    val isBirthday: Boolean,
    val calendarName: String = "",
    val isHoliday: Boolean = false,
)

object CalendarGlanceMapper {
    fun detectBirthday(title: String): Boolean {
        val t = title.lowercase()
        return "birthday" in t || "b'day" in t || "bday" in t
    }

    fun detectHoliday(title: String, calendarName: String): Boolean {
        val cal = calendarName.lowercase()
        val t = title.lowercase()
        return "holiday" in cal ||
            "holidays" in cal ||
            t in setOf("raksha bandhan", "diwali", "holi", "eid", "christmas", "republic day", "independence day")
    }

    fun whenLabel(item: CalendarItem, nowEpochMs: Long): String {
        val delta = item.beginEpochMs - nowEpochMs
        val dayMs = 24 * 60 * 60 * 1000L
        return when {
            item.allDay && delta < dayMs && delta > -dayMs -> "Today"
            delta < 0 -> "Now"
            delta < 60 * 60 * 1000L -> "In ${delta / 60_000L} min"
            delta < dayMs -> "In ${delta / 3_600_000L} hr"
            delta < 2 * dayMs -> "Tomorrow"
            else -> "Upcoming"
        }
    }

    fun subtitle(item: CalendarItem, nowEpochMs: Long): String {
        val whenPart = whenLabel(item, nowEpochMs)
        return when {
            item.isHoliday -> "Holiday · $whenPart"
            item.isBirthday -> whenPart
            item.calendarName.isNotBlank() -> "${item.calendarName.take(22)} · $whenPart"
            else -> whenPart
        }
    }

    fun toPages(
        items: List<CalendarItem>,
        nowEpochMs: Long,
        weatherTempLabel: String?,
    ): List<GlancePage> {
        return items.map { item ->
            GlancePage(
                kind = when {
                    item.isBirthday -> GlancePageKind.BIRTHDAY
                    item.isHoliday -> GlancePageKind.REMINDER
                    else -> GlancePageKind.REMINDER
                },
                title = if (item.isBirthday) {
                    if (item.title.contains("birthday", ignoreCase = true)) item.title
                    else "${item.title}'s birthday"
                } else item.title,
                subtitle = subtitle(item, nowEpochMs),
                weatherTempLabel = weatherTempLabel,
            )
        }
    }
}
