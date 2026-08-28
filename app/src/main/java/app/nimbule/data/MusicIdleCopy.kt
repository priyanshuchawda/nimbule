package app.nimbule.data

/**
 * Idle music-widget copy — Pixel greeting + one useful line. Not a second clock.
 */
data class MusicIdleCopy(
    val title: String,
    val subtitle: String,
) {
    companion object {
        fun from(
            hour24: Int,
            items: List<CalendarItem>,
            weather: WeatherSnapshot?,
            nowEpochMs: Long,
        ): MusicIdleCopy {
            val title = GreetingFormatter.momentGreeting(hour24)
            val nextTimed = items
                .filter { !it.allDay }
                .sortedBy { it.beginEpochMs }
                .firstOrNull { it.beginEpochMs >= nowEpochMs }
            val subtitle = when {
                nextTimed != null -> {
                    val name = nextTimed.title.let { if (it.length > 22) it.take(21) + "…" else it }
                    "Next: $name · ${NimbuleTime.time12h(nextTimed.beginEpochMs)}"
                }
                weather != null ->
                    "${WeatherFormatter.tempLabel(weather.temperatureC)} · ${WeatherFormatter.conditionLabel(weather.weatherCode).lowercase()}"
                else -> "You're all caught up"
            }
            return MusicIdleCopy(title, subtitle)
        }
    }
}
