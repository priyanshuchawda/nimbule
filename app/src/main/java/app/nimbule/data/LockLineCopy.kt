package app.nimbule.data

/**
 * One lock / thin-home line — weather + leave-by, else the song, else the date.
 */
object LockLineCopy {
    fun line(
        weather: String?,
        leaveBy: String?,
        songTitle: String?,
        date: String,
    ): String {
        val sky = weather?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val leave = leaveBy?.trim()?.takeIf { it.isNotEmpty() }
        if (leave != null) return listOfNotNull(sky, "leave by $leave").joinToString(" · ")
        val song = songTitle?.trim()?.takeIf { it.isNotEmpty() }
        if (song != null) return song
        return listOfNotNull(sky, date.trim().takeIf { it.isNotEmpty() }).joinToString(" · ")
            .ifBlank { date }
    }

    fun leaveByLabel(items: List<CalendarItem>, nowEpochMs: Long): String? {
        val next = items
            .filter { !it.allDay && it.beginEpochMs > nowEpochMs }
            .minByOrNull { it.beginEpochMs }
            ?: return null
        if (next.beginEpochMs - nowEpochMs > 12L * 60 * 60 * 1000) return null
        return NimbuleTime.format("h:mm a", next.beginEpochMs).lowercase()
    }

    fun weatherWord(snapshot: WeatherSnapshot?): String? =
        snapshot?.let { WeatherFormatter.conditionLabel(it.weatherCode) }

    fun compose(
        weather: WeatherSnapshot?,
        items: List<CalendarItem>,
        track: MusicNowPlaying?,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): String {
        val song = track?.takeIf { it.isPlaying }?.title
        return line(
            weather = weatherWord(weather),
            leaveBy = leaveByLabel(items, nowEpochMs),
            songTitle = song,
            date = NimbuleTime.clockDateLabel(nowEpochMs),
        )
    }
}
