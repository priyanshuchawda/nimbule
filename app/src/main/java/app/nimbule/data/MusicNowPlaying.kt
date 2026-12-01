package app.nimbule.data

data class MusicNowPlaying(
    val title: String,
    val artist: String,
    val appLabel: String,
    val isPlaying: Boolean,
    val updatedAtEpochMs: Long,
    val packageName: String = "",
    val artUri: String = "",
    val artHash: String = "",
    val mediaId: String = "",
)

object MusicFormatter {
    private val knownApps = mapOf(
        "oss.krtirtho.spotube" to "Spotube",
        "com.spotify.music" to "Spotify",
        "com.google.android.apps.youtube.music" to "YT Music",
        "com.amazon.mp3" to "Amazon Music",
        "com.apple.android.music" to "Apple Music",
    )

    fun friendlyAppLabel(raw: String, packageName: String? = null): String {
        val pkg = packageName ?: raw
        knownApps[pkg]?.let { return it }
        knownApps[raw]?.let { return it }
        // Package-looking strings → last segment, titled
        if (raw.contains('.') && raw.none { it.isWhitespace() }) {
            knownApps[raw]?.let { return it }
            val last = raw.substringAfterLast('.')
            return last.replaceFirstChar { it.uppercase() }.ifBlank { "Music" }
        }
        return raw.ifBlank { "Music" }
    }

    fun chipLabel(track: MusicNowPlaying): String =
        friendlyAppLabel(track.appLabel).take(12)

    fun line1(track: MusicNowPlaying): String =
        track.title.ifBlank { "Unknown track" }

    fun line2(track: MusicNowPlaying): String {
        val artist = track.artist.ifBlank { friendlyAppLabel(track.appLabel) }
        return if (track.isPlaying) artist else "Paused · $artist"
    }

    fun fromMetadata(
        title: CharSequence?,
        artist: CharSequence?,
        albumArtist: CharSequence?,
        appLabel: String,
        isPlaying: Boolean,
        updatedAtEpochMs: Long,
        packageName: String? = null,
        artUri: String = "",
        artHash: String = "",
        mediaId: String = "",
    ): MusicNowPlaying? {
        val t = title?.toString()?.trim().orEmpty()
        val a = artist?.toString()?.trim().orEmpty()
            .ifEmpty { albumArtist?.toString()?.trim().orEmpty() }
        if (t.isEmpty() && a.isEmpty()) return null
        return MusicNowPlaying(
            title = t.ifEmpty { "Playing" },
            artist = a,
            appLabel = friendlyAppLabel(appLabel, packageName),
            isPlaying = isPlaying,
            updatedAtEpochMs = updatedAtEpochMs,
            packageName = packageName.orEmpty(),
            artUri = artUri,
            artHash = artHash,
            mediaId = mediaId,
        )
    }
}
