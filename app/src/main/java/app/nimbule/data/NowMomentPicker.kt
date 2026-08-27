package app.nimbule.data

/**
 * What the home should surface right now — music, message, next event, or calm empty.
 */
sealed class NowMoment {
    data class Music(val track: MusicNowPlaying) : NowMoment()
    data class Message(val preview: WhatsAppPreview) : NowMoment()
    data class Next(val item: CalendarItem) : NowMoment()
    data object Calm : NowMoment()
}

object NowMomentPicker {
    /** Fresh enough to interrupt the home screen. */
    const val MESSAGE_FRESH_MS = 45L * 60_000L
    /** Timed events within this window win over calm. */
    const val EVENT_SOON_MS = 2L * 60 * 60_000L

    fun pick(
        track: MusicNowPlaying?,
        whatsapp: WhatsAppPreview?,
        calendarItems: List<CalendarItem>,
        nowEpochMs: Long,
    ): NowMoment {
        if (track != null && track.isPlaying) return NowMoment.Music(track)

        if (whatsapp != null &&
            nowEpochMs - whatsapp.postedAtEpochMs <= MESSAGE_FRESH_MS &&
            !WhatsAppPreviewParser.isStale(whatsapp, nowEpochMs)
        ) {
            return NowMoment.Message(whatsapp)
        }

        val next = calendarItems
            .filter { !it.allDay || it.isBirthday || it.isHoliday }
            .minByOrNull { it.beginEpochMs }
        if (next != null) {
            val delta = next.beginEpochMs - nowEpochMs
            val relevant = when {
                next.allDay -> CalendarGlanceMapper.whenLabel(next, nowEpochMs) in setOf("Today", "Tomorrow")
                delta in -15 * 60_000L..EVENT_SOON_MS -> true
                else -> delta in 0..24L * 60 * 60_000L
            }
            if (relevant) return NowMoment.Next(next)
        }

        // Paused music still worth a quiet card
        if (track != null) return NowMoment.Music(track)

        return NowMoment.Calm
    }
}
