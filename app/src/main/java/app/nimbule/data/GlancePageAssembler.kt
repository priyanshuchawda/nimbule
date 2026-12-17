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
        whatsappPreviews: List<WhatsAppPreview> = listOfNotNull(whatsapp),
        missedCall: MissedCallSummary? = null,
        forecast: List<WeatherForecastHour> = emptyList(),
        weatherFetchedAtEpochMs: Long = 0L,
        canClaimCaughtUp: Boolean = false,
    ): List<GlancePage> {
        val weatherTemp = weather?.let { WeatherFormatter.tempLabel(it.temperatureC) }
        val pages = mutableListOf<GlancePage>()

        val nextTimed = calendarItems
            .filter { !it.allDay && it.beginEpochMs >= nowEpochMs }
            .minByOrNull { it.beginEpochMs }

        pages += GlancePage(
            kind = GlancePageKind.GREETING,
            title = GreetingFormatter.momentGreeting(hour24),
            subtitle = if (eventCount <= 0 && nextTimed == null && !canClaimCaughtUp) {
                "Your day at a glance"
            } else GreetingFormatter.momentSubtitle(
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

        whatsappPreviews.forEach { preview ->
            if (WhatsAppPreviewParser.isOwnMessage(preview.sender, preview.body) ||
                WhatsAppPreviewParser.isStale(preview, nowEpochMs)
            ) return@forEach
            val age = nowEpochMs - preview.postedAtEpochMs
            val prio = when {
                age <= 30L * 60_000L -> 66
                age <= 2L * 60 * 60_000L -> 48
                else -> 25
            }
            pages += GlancePage(
                kind = GlancePageKind.WHATSAPP,
                title = preview.sender,
                subtitle = ContextualCopy.whatsappSubtitle(preview, nowEpochMs),
                weatherTempLabel = weatherTemp,
                priority = prio,
                id = preview.stableIdentity.takeIf(String::isNotBlank)?.let { "whatsapp:$it" }
                    ?: "whatsapp:legacy:${preview.sender.hashCode()}:${preview.postedAtEpochMs}",
                sourcePackage = preview.sourcePackage,
            )
        }

        missedCall?.takeIf { nowEpochMs - it.postedAtEpochMs in 0..12L * 60 * 60_000L }?.let { call ->
            val age = nowEpochMs - call.postedAtEpochMs
            pages += GlancePage(
                kind = GlancePageKind.MISSED_CALL,
                title = if (call.count == 1) "Missed call from ${call.title}" else "${call.count} missed calls",
                subtitle = "Phone · ${if (age < 60_000L) "Just now" else "${age / 60_000L} min ago"}",
                weatherTempLabel = weatherTemp,
                priority = if (age <= 30L * 60_000L) 88 else 58,
                id = "missed-call:${call.postedAtEpochMs}:${call.count}",
            )
        }

        if (weatherFetchedAtEpochMs > 0L && nowEpochMs - weatherFetchedAtEpochMs in 0..6L * 60 * 60_000L) {
            WeatherIntelligence.important(forecast, nowEpochMs)?.let { hour ->
                val title = WeatherIntelligence.title(hour)
                pages += GlancePage(
                    kind = GlancePageKind.WEATHER,
                    title = title,
                    subtitle = WeatherIntelligence.subtitle(hour),
                    weatherTempLabel = weatherTemp,
                    priority = when {
                        hour.weatherCode in 95..99 -> 90
                        (hour.precipitationProbability ?: 0) >= 80 -> 86
                        (hour.precipitationProbability ?: 0) >= 60 -> 80
                        hour.temperatureC >= 38.0 -> 76
                        else -> 56
                    },
                    id = "weather:${weatherFetchedAtEpochMs}:${hour.timeLabel}:${hour.weatherCode}",
                )
            }
        }
        return pages
    }
}
