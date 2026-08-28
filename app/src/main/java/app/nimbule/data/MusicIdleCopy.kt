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
            val todayCount = items.count { item ->
                CalendarGlanceMapper.whenLabel(item, nowEpochMs) in setOf("Today", "Now") ||
                    (!item.allDay && item.beginEpochMs - nowEpochMs in 0..24L * 60 * 60_000L)
            }
            val nextTimed = items
                .filter { !it.allDay }
                .sortedBy { it.beginEpochMs }
                .firstOrNull { it.beginEpochMs >= nowEpochMs }
            val calendarLine = GreetingFormatter.momentSubtitle(
                eventCount = todayCount,
                hour24 = hour24,
                nextTimed = nextTimed,
                nowEpochMs = nowEpochMs,
            )
            val subtitle = if (calendarLine != "You're all caught up") {
                calendarLine
            } else {
                weather?.let {
                    "${WeatherFormatter.tempLabel(it.temperatureC)} · ${WeatherFormatter.conditionLabel(it.weatherCode).lowercase()}"
                } ?: calendarLine
            }
            return MusicIdleCopy(title, subtitle)
        }
    }
}
