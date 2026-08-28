package app.nimbule.data

/**
 * Momentary greeting copy — Pixel At-a-Glance energy, not a notification title.
 */
object GreetingFormatter {
    fun timeOfDayLabel(hour24: Int): String = when (hour24) {
        in 5..11 -> "morning"
        in 12..16 -> "afternoon"
        in 17..20 -> "evening"
        else -> "night"
    }

    /** Soft greeting without a name — feels like a momentary surface. */
    fun momentGreeting(hour24: Int): String = "Good ${timeOfDayLabel(hour24)}"

    fun greeting(displayName: String, hour24: Int): String {
        val name = displayName.trim().ifEmpty { "there" }
        return "Good ${timeOfDayLabel(hour24)}, $name"
    }

    /**
     * Contextual second line:
     * Morning → "2 things today"
     * Afternoon → "Next: Networks · 2:30 pm" when a timed event exists
     * Evening → "1 thing left today"
     * Empty → "You're all caught up"
     */
    fun momentSubtitle(
        eventCount: Int,
        hour24: Int,
        nextTimed: CalendarItem? = null,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): String {
        if (eventCount <= 0 && nextTimed == null) return "You're all caught up"

        if (hour24 in 12..16 && nextTimed != null && !nextTimed.allDay) {
            val title = nextTimed.title.let { if (it.length > 22) it.take(21) + "…" else it }
            return "Next: $title · ${NimbuleTime.time12h(nextTimed.beginEpochMs)}"
        }

        val n = eventCount.coerceAtLeast(0)
        return when (hour24) {
            in 5..11 -> when (n) {
                0 -> "You're all caught up"
                1 -> "1 thing today"
                else -> "$n things today"
            }
            in 17..23, in 0..4 -> when (n) {
                0 -> "You're all caught up"
                1 -> "1 thing left today"
                else -> "$n things left today"
            }
            else -> when (n) {
                0 -> "You're all caught up"
                1 -> "1 thing today"
                else -> "$n things today"
            }
        }
    }

    @Deprecated("Use momentSubtitle", ReplaceWith("momentSubtitle(eventCount, hour24)"))
    fun defaultSubtitle(eventCount: Int): String = momentSubtitle(eventCount, hour24 = 12)
}
