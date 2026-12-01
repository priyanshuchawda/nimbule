package app.nimbule

import app.nimbule.data.MusicArtLoader
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MusicArtDecodePolicyTest {
    @Test
    fun keepsSmallArtworkAtItsOriginalDimensions() {
        assertThat(MusicArtLoader.boundedArtDimensions(320, 240)).isEqualTo(320 to 240)
    }

    @Test
    fun boundsLandscapeArtworkAndPreservesAspectRatio() {
        assertThat(MusicArtLoader.boundedArtDimensions(4000, 3000)).isEqualTo(512 to 384)
    }

    @Test
    fun boundsPortraitArtworkAndPreservesAspectRatio() {
        assertThat(MusicArtLoader.boundedArtDimensions(3000, 4000)).isEqualTo(384 to 512)
    }

    @Test
    fun boundsSquareArtwork() {
        assertThat(MusicArtLoader.boundedArtDimensions(2000, 2000)).isEqualTo(512 to 512)
    }
}
