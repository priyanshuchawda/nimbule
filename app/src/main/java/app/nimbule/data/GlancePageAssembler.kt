package app.nimbule.data

/**
 * Builds ranked glance pages from available signals — contextual "Next thing" personality.
 */
object GlancePageAssembler {
    fun assemble(
        @Suppress("UNUSED_PARAMETER") displayName: String,
        hour24: Int,
        weather: WeatherSnapshot?,
        whatsapp: WhatsAppPreview?,
        nowEpochMs: Long,
        eventCount: Int = 0,
        calendarItems: List<CalendarItem> = emptyList(),
    ): List<GlancePage> {
        val weatherTemp = weather?.let { WeatherFormatter.tempLabel(it.temperatureC) }
        val pages = mutableListOf<GlancePage>()

        val nextTimed = calendarItems
            .filter { !it.allDay && it.beginEpochMs >= nowEpochMs }
            .minByOrNull { it.beginEpochMs }

        pages += GlancePage(
            kind = GlancePageKind.GREETING,
            title = GreetingFormatter.momentGreeting(hour24),
            subtitle = GreetingFormatter.momentSubtitle(
                eventCount = eventCount.coerceAtLeast(calendarItems.count {
                    CalendarGlanceMapper.whenLabel(it, nowEpochMs) in setOf("Today", "Now") ||
                        (!it.allDay && it.beginEpochMs - nowEpochMs in 0..24L * 60 * 60_000L)
                }.coerceAtLeast(eventCount)),
                hour24 = hour24,
                nextTimed = nextTimed,
                nowEpochMs = nowEpochMs,
            ),
            weatherTempLabel = weatherTemp,
            priority = 12,
            id = "greeting",
        )

        // Weather lives only on the floating bubble — never in this capsule.

        pages += CalendarGlanceMapper.toPages(calendarItems, nowEpochMs, weatherTemp)

        if (whatsapp != null &&
            !WhatsAppPreviewParser.isOwnMessage(whatsapp.sender, whatsapp.body) &&
            !WhatsAppPreviewParser.isStale(whatsapp, nowEpochMs)
        ) {
            val age = nowEpochMs - whatsapp.postedAtEpochMs
            val prio = when {
                age <= NowMomentPicker.MESSAGE_FRESH_MS -> 100
                age <= 2L * 60 * 60_000L -> 45
                else -> 25
            }
            pages += GlancePage(
                kind = GlancePageKind.WHATSAPP,
                title = whatsapp.sender,
                subtitle = ContextualCopy.whatsappSubtitle(whatsapp, nowEpochMs),
                weatherTempLabel = weatherTemp,
                priority = prio,
                id = "whatsapp:${whatsapp.postedAtEpochMs}",
            )
        }
        return pages
    }
}
