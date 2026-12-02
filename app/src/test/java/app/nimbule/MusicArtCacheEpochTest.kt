package app.nimbule

import app.nimbule.data.MusicArtCacheEpoch
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MusicArtCacheEpochTest {
    @Test
    fun decodeStartedBeforeInvalidationCannotCommitToCache() {
        val epoch = MusicArtCacheEpoch()
        val inFlightDecode = epoch.capture()

        epoch.invalidate()

        assertThat(epoch.isCurrent(inFlightDecode)).isFalse()
        assertThat(epoch.isCurrent(epoch.capture())).isTrue()
    }
}
