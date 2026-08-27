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
    ): List<GlancePage> {
        val pages = mutableListOf<GlancePage>()
        pages += GlancePage(
            kind = GlancePageKind.GREETING,
            title = GreetingFormatter.greeting(displayName, hour24),
            subtitle = GreetingFormatter.defaultSubtitle(eventCount),
            weatherTempLabel = weather?.let { WeatherFormatter.tempLabel(it.temperatureC) },
        )
        if (weather != null) {
            pages += GlancePage(
                kind = GlancePageKind.WEATHER,
                title = WeatherFormatter.tempLabel(weather.temperatureC),
                subtitle = WeatherFormatter.conditionLabel(weather.weatherCode),
                weatherTempLabel = WeatherFormatter.tempLabel(weather.temperatureC),
            )
        }
        if (whatsapp != null && !WhatsAppPreviewParser.isStale(whatsapp, nowEpochMs)) {
            pages += GlancePage(
                kind = GlancePageKind.WHATSAPP,
                title = whatsapp.sender,
                subtitle = whatsapp.body,
                weatherTempLabel = weather?.let { WeatherFormatter.tempLabel(it.temperatureC) },
            )
        }
        return pages
    }
}
