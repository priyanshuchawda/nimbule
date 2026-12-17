package app.nimbule

import app.nimbule.data.ArtworkFileLeases
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ArtworkFileLeasesTest {
    @Test
    fun cancelledOwnerCannotRetireSameHashFileWhileAnotherOperationStillOwnsIt() {
        val owners = ArtworkFileLeases()
        val first = owners.acquire("nimbule_art_shared.jpg")
        val second = owners.acquire("nimbule_art_shared.jpg")

        assertThat(first.release()).isTrue()
        assertThat(owners.referenceCount(second.fileName)).isEqualTo(1)
        assertThat(first.release()).isFalse()
        assertThat(second.isReleased).isFalse()

        assertThat(second.release()).isTrue()
        assertThat(owners.referenceCount(second.fileName)).isEqualTo(0)
    }
}
