package app.nimbule.data

import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/** Stable, non-PII artwork binding keys. Raw titles and artist names are never written to the manifest. */
internal object MusicArtIdentity {
    fun forTrack(track: MusicNowPlaying): String = digest(
        "track-v1",
        track.packageName,
        track.mediaId,
        track.title,
        track.artist,
        track.artUri,
    )

    fun forMetadata(
        packageName: String,
        mediaId: String,
        title: String,
        artist: String,
        artUri: String,
    ): String = digest("track-v1", packageName, mediaId, title, artist, artUri)

    fun forNotification(packageName: String, title: String, artist: String): String =
        digest("notification-v1", packageName, title, artist)

    fun acceptableFor(track: MusicNowPlaying): Set<String> = buildSet {
        add(forTrack(track))
        add(forNotification(track.packageName, track.title, track.artist))
        if (track.artist.isNotBlank()) {
            add(forNotification(track.packageName, track.title, ""))
        }
    }

    /** Exact track-bound art must never fall through to a weaker title/artist match. */
    fun matchesStored(
        track: MusicNowPlaying,
        storedIdentity: String?,
        storedFallbackIdentity: String?,
    ): Boolean = matchesStored(
        expectedIdentity = forTrack(track),
        expectedFallbackIdentity = forNotification(track.packageName, track.title, track.artist),
        storedIdentity = storedIdentity,
        storedFallbackIdentity = storedFallbackIdentity,
    )

    fun matchesStored(
        expectedIdentity: String?,
        expectedFallbackIdentity: String?,
        storedIdentity: String?,
        storedFallbackIdentity: String?,
    ): Boolean = if (storedFallbackIdentity != null) {
        storedIdentity == expectedIdentity
    } else {
        storedIdentity == expectedIdentity || storedIdentity == expectedFallbackIdentity
    }

    private fun digest(vararg fields: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        for (field in fields) {
            val bytes = field.toByteArray(StandardCharsets.UTF_8)
            md.update(ByteBuffer.allocate(Int.SIZE_BYTES).putInt(bytes.size).array())
            md.update(bytes)
        }
        return md.digest().joinToString(separator = "") { byte -> "%02x".format(byte.toInt() and 0xFF) }
    }
}
