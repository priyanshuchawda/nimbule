package app.nimbule.data

/**
 * Builds ranked glance pages from available signals.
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
        pages += GlancePage(
            kind = GlancePageKind.GREETING,
            title = GreetingFormatter.greeting(displayName, hour24),
            subtitle = GreetingFormatter.defaultSubtitle(eventCount),
            weatherTempLabel = weatherTemp,
        )
        if (weather != null) {
            pages += GlancePage(
                kind = GlancePageKind.WEATHER,
                title = WeatherFormatter.tempLabel(weather.temperatureC),
                subtitle = WeatherFormatter.conditionLabel(weather.weatherCode),
                weatherTempLabel = weatherTemp,
            )
        }
        pages += CalendarGlanceMapper.toPages(calendarItems, nowEpochMs, weatherTemp)
        if (whatsapp != null && !WhatsAppPreviewParser.isStale(whatsapp, nowEpochMs)) {
            pages += GlancePage(
                kind = GlancePageKind.WHATSAPP,
                title = whatsapp.sender,
                subtitle = whatsapp.body,
                weatherTempLabel = weatherTemp,
            )
        }
        return pages
    }
}
