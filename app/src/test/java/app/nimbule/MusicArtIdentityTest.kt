package app.nimbule

import app.nimbule.data.MusicArtIdentity
import app.nimbule.data.MusicNowPlaying
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MusicArtIdentityTest {
    private fun track(
        packageName: String = "player.one",
        mediaId: String = "media-1",
        title: String = "Same title",
        artist: String = "Same artist",
        artUri: String = "content://art/current",
    ) = MusicNowPlaying(
        title = title,
        artist = artist,
        appLabel = "Player",
        isPlaying = true,
        updatedAtEpochMs = 0L,
        packageName = packageName,
        mediaId = mediaId,
        artUri = artUri,
    )

    @Test
    fun identityChangesAcrossPlayersAndMediaItems() {
        val first = MusicArtIdentity.forTrack(track())
        assertThat(MusicArtIdentity.forTrack(track(packageName = "player.two"))).isNotEqualTo(first)
        assertThat(MusicArtIdentity.forTrack(track(mediaId = "media-2"))).isNotEqualTo(first)
        assertThat(MusicArtIdentity.forTrack(track(artist = "Different artist"))).isNotEqualTo(first)
    }

    @Test
    fun identityChangesWhenArtworkUriVersionChanges() {
        assertThat(MusicArtIdentity.forTrack(track(artUri = "content://art/version-2")))
            .isNotEqualTo(MusicArtIdentity.forTrack(track()))
    }

    @Test
    fun notificationIdentityHasPackageAndTitleScope() {
        val key = MusicArtIdentity.forNotification("player.one", "Same title", "Same artist")
        assertThat(key).isNotEqualTo(MusicArtIdentity.forNotification("player.two", "Same title", "Same artist"))
        assertThat(key).isNotEqualTo(MusicArtIdentity.forNotification("player.one", "Other title", "Same artist"))
    }
}
