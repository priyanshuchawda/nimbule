package app.nimbule.data

/**
 * Builds ranked glance pages from available signals — contextual "Next thing" personality.
 */
object GlancePageAssembler {
    fun assemble(
        displayName: String,
        hour24: Int,
        weather: WeatherSnapshot?,
        whatsapp: WhatsAppPreview?,
        nowEpochMs: Long,
        eventCount: Int = 0,
        calendarItems: List<CalendarItem> = emptyList(),
    ): List<GlancePage> {
        val weatherTemp = weather?.let { WeatherFormatter.tempLabel(it.temperatureC) }
        val pages = mutableListOf<GlancePage>()

        val freeDay = calendarItems.isEmpty() && eventCount <= 0

        if (freeDay) {
            pages += GlancePage(
                kind = GlancePageKind.GREETING,
                title = ContextualCopy.weekdayTitle(nowEpochMs),
                subtitle = ContextualCopy.freeDaySubtitle(),
                weatherTempLabel = weatherTemp,
                priority = 15,
            )
        } else {
            pages += GlancePage(
                kind = GlancePageKind.GREETING,
                title = GreetingFormatter.greeting(displayName, hour24),
                subtitle = GreetingFormatter.defaultSubtitle(eventCount),
                weatherTempLabel = weatherTemp,
                priority = 12,
            )
        }

        if (weather != null) {
            pages += GlancePage(
                kind = GlancePageKind.WEATHER,
                title = WeatherFormatter.tempLabel(weather.temperatureC),
                subtitle = WeatherFormatter.conditionLabel(weather.weatherCode),
                weatherTempLabel = weatherTemp,
                priority = 8,
            )
        }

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
            )
        }
        return pages
    }
}
