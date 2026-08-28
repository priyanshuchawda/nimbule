package app.nimbule.data

/**
 * Single contextual moment for the home screen — the phone tells you what's happening.
 */
sealed class NowMoment {
    /** Idle / At a Glance — date + light subtitle; weather badge lives in the UI. */
    data class Idle(
        val title: String,
        val subtitle: String,
    ) : NowMoment()

    data class Music(val track: MusicNowPlaying) : NowMoment()
    data class Message(val preview: WhatsAppPreview) : NowMoment()
    data class Next(val item: CalendarItem, val urgencyLabel: String) : NowMoment()
    data class Device(val device: ConnectedAudioDevice) : NowMoment()
    data class Briefing(
        val title: String,
        val subtitle: String,
        val lines: List<String>,
    ) : NowMoment()
}

object NowMomentPicker {
    /** Interrupt home for fresh WhatsApp. */
    const val MESSAGE_FRESH_MS = 15L * 60_000L
    const val EVENT_URGENT_MS = 30L * 60_000L
    const val EVENT_SOON_MS = 2L * 60 * 60_000L

    fun pick(
        track: MusicNowPlaying?,
        whatsapp: WhatsAppPreview?,
        calendarItems: List<CalendarItem>,
        nowEpochMs: Long,
        hour24: Int,
        device: ConnectedAudioDevice? = null,
        skipMusic: Boolean = false,
    ): NowMoment {
        // STATE 2 — Music only while actively playing (skip if dedicated music widgets on home)
        if (!skipMusic && track != null && track.isPlaying) return NowMoment.Music(track)

        // STATE 4 — Fresh incoming message (never own "You: …" sends)
        if (whatsapp != null &&
            !WhatsAppPreviewParser.isOwnMessage(whatsapp.sender, whatsapp.body) &&
            nowEpochMs - whatsapp.postedAtEpochMs <= MESSAGE_FRESH_MS &&
            !WhatsAppPreviewParser.isStale(whatsapp, nowEpochMs, maxAgeMs = MESSAGE_FRESH_MS)
        ) {
            return NowMoment.Message(whatsapp)
        }

        // STATE 6 — Event very soon
        val timed = calendarItems.filter { !it.allDay }.sortedBy { it.beginEpochMs }
        val urgent = timed.firstOrNull { item ->
            val d = item.beginEpochMs - nowEpochMs
            d in -10 * 60_000L..EVENT_URGENT_MS
        }
        if (urgent != null) {
            val d = urgent.beginEpochMs - nowEpochMs
            val label = when {
                d < 0 -> "NOW"
                d < 60_000L -> "STARTING"
                else -> "IN ${d / 60_000L} MIN"
            }
            return NowMoment.Next(urgent, label)
        }

        // STATE 3 — Earbuds connected (no music)
        if (device != null) return NowMoment.Device(device)

        // Upcoming holiday / timed later today
        val next = calendarItems
            .filter { !it.allDay || it.isBirthday || it.isHoliday }
            .minByOrNull { it.beginEpochMs }
        if (next != null) {
            val delta = next.beginEpochMs - nowEpochMs
            val relevant = when {
                next.allDay -> CalendarGlanceMapper.whenLabel(next, nowEpochMs) in setOf("Today", "Tomorrow")
                delta in 0..EVENT_SOON_MS -> true
                delta in 0..12L * 60 * 60_000L -> true
                else -> false
            }
            if (relevant) {
                val label = when {
                    next.allDay && CalendarGlanceMapper.whenLabel(next, nowEpochMs) == "Tomorrow" -> "TOMORROW"
                    next.allDay -> "TODAY"
                    delta < EVENT_URGENT_MS -> "NEXT"
                    else -> "NEXT"
                }
                return NowMoment.Next(next, label)
            }
        }

        // STATE 10 — Morning / evening briefing
        val todayish = calendarItems.filter {
            CalendarGlanceMapper.whenLabel(it, nowEpochMs) in setOf("Today", "Tomorrow", "Now") ||
                (!it.allDay && it.beginEpochMs - nowEpochMs in 0..24L * 60 * 60_000L)
        }.take(3)
        if (hour24 in 5..10 && todayish.isNotEmpty()) {
            return NowMoment.Briefing(
                title = GreetingFormatter.momentGreeting(hour24),
                subtitle = GreetingFormatter.momentSubtitle(todayish.size, hour24),
                lines = todayish.map { briefingLine(it, nowEpochMs) },
            )
        }
        if (hour24 in 20..23) {
            val tomorrow = calendarItems.filter {
                CalendarGlanceMapper.whenLabel(it, nowEpochMs) == "Tomorrow"
            }.take(2)
            if (tomorrow.isNotEmpty()) {
                return NowMoment.Briefing(
                    title = "Tomorrow",
                    subtitle = tomorrow.first().title,
                    lines = tomorrow.drop(1).map { it.title },
                )
            }
        }

        // STATE 1 — Idle: momentary greeting, not a weekday billboard
        val todayCount = calendarItems.count {
            CalendarGlanceMapper.whenLabel(it, nowEpochMs) in setOf("Today", "Now") ||
                (!it.allDay && it.beginEpochMs - nowEpochMs in 0..24L * 60 * 60_000L)
        }
        val nextTimed = timed.firstOrNull { it.beginEpochMs >= nowEpochMs }
        return NowMoment.Idle(
            title = GreetingFormatter.momentGreeting(hour24),
            subtitle = GreetingFormatter.momentSubtitle(
                eventCount = todayCount,
                hour24 = hour24,
                nextTimed = nextTimed,
                nowEpochMs = nowEpochMs,
            ),
        )
    }

    private fun briefingLine(item: CalendarItem, nowEpochMs: Long): String {
        val whenPart = if (item.allDay) {
            CalendarGlanceMapper.whenLabel(item, nowEpochMs)
        } else {
            NimbuleTime.time12h(item.beginEpochMs)
        }
        return "${item.title.take(28)} · $whenPart"
    }
}
