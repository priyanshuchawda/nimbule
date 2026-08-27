package app.nimbule.data

data class CalendarItem(
    val title: String,
    val beginEpochMs: Long,
    val allDay: Boolean,
    val isBirthday: Boolean,
)

object CalendarGlanceMapper {
    fun detectBirthday(title: String): Boolean {
        val t = title.lowercase()
        return "birthday" in t || "b'day" in t || "bday" in t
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
                subtitle = whenLabel(item, nowEpochMs),
                weatherTempLabel = weatherTempLabel,
            )
        }
    }
}
