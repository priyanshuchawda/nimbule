package app.nimbule.data

data class MusicNowPlaying(
    val title: String,
    val artist: String,
    val appLabel: String,
    val isPlaying: Boolean,
    val updatedAtEpochMs: Long,
)

object MusicFormatter {
    fun line1(track: MusicNowPlaying): String =
        track.title.ifBlank { "Unknown track" }

    fun line2(track: MusicNowPlaying): String {
        val artist = track.artist.ifBlank { track.appLabel.ifBlank { "Now playing" } }
        return if (track.isPlaying) artist else "Paused · $artist"
    }

    fun fromMetadata(
        title: CharSequence?,
        artist: CharSequence?,
        albumArtist: CharSequence?,
        appLabel: String,
        isPlaying: Boolean,
        updatedAtEpochMs: Long,
    ): MusicNowPlaying? {
        val t = title?.toString()?.trim().orEmpty()
        val a = artist?.toString()?.trim().orEmpty()
            .ifEmpty { albumArtist?.toString()?.trim().orEmpty() }
        if (t.isEmpty() && a.isEmpty()) return null
        return MusicNowPlaying(
            title = t.ifEmpty { "Playing" },
            artist = a,
            appLabel = appLabel,
            isPlaying = isPlaying,
            updatedAtEpochMs = updatedAtEpochMs,
        )
    }
}
