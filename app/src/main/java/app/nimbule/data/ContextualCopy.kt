package app.nimbule.data

/**
 * Contextual "what's next" copy — Pixel At-a-Glance personality without cloning layout.
 * Event times are always India Standard Time.
 */
object ContextualCopy {
    fun weekdayTitle(nowEpochMs: Long): String = NimbuleTime.weekday(nowEpochMs)

    fun freeDaySubtitle(): String = "You're all caught up"

    fun relativeAgo(postedAtEpochMs: Long, nowEpochMs: Long): String {
        val mins = ((nowEpochMs - postedAtEpochMs) / 60_000L).coerceAtLeast(0)
        return when {
            mins < 1 -> "just now"
            mins < 60 -> "$mins min ago"
            mins < 24 * 60 -> "${mins / 60} hr ago"
            else -> "earlier"
        }
    }

    fun whatsappSubtitle(preview: WhatsAppPreview, nowEpochMs: Long): String {
        val quote = preview.body.let { if (it.length > 42) it.take(41) + "…" else it }
        return "“$quote” · ${relativeAgo(preview.postedAtEpochMs, nowEpochMs)}"
    }

    fun eventTimeLabel(item: CalendarItem): String {
        if (item.allDay) return CalendarGlanceMapper.whenLabel(item, System.currentTimeMillis())
        return NimbuleTime.time12h(item.beginEpochMs)
    }

    /** Compact next-thing subtitle: "7:30 PM · Starts in 42 min" or "Tomorrow · Holiday". */
    fun nextSubtitle(item: CalendarItem, nowEpochMs: Long): String {
        if (item.allDay) {
            val whenPart = CalendarGlanceMapper.whenLabel(item, nowEpochMs)
            return when {
                item.isHoliday -> "$whenPart · Holiday"
                item.isBirthday -> whenPart
                else -> whenPart
            }
        }
        val time = NimbuleTime.time12h(item.beginEpochMs)
        val delta = item.beginEpochMs - nowEpochMs
        val starts = when {
            delta < 0 -> "Now"
            delta < 60_000L -> "Starting"
            delta < 60 * 60_000L -> "Starts in ${delta / 60_000L} min"
            delta < 24 * 60 * 60_000L -> "Starts in ${delta / 3_600_000L} hr"
            else -> CalendarGlanceMapper.whenLabel(item, nowEpochMs)
        }
        return "$time · $starts"
    }
}
