package app.nimbule.data

/**
 * Pure greeting logic — easy to unit-test without Android framework.
 */
object GreetingFormatter {
    fun timeOfDayLabel(hour24: Int): String = when (hour24) {
        in 5..11 -> "morning"
        in 12..16 -> "afternoon"
        in 17..20 -> "evening"
        else -> "night"
    }

    fun greeting(displayName: String, hour24: Int): String {
        val name = displayName.trim().ifEmpty { "there" }
        return "Good ${timeOfDayLabel(hour24)}, $name"
    }

    fun defaultSubtitle(eventCount: Int): String = when {
        eventCount <= 0 -> "Your day looks clear"
        eventCount == 1 -> "1 thing on your plate today"
        else -> "$eventCount things on your plate today"
    }
}
