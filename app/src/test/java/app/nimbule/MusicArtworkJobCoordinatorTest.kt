package app.nimbule

import app.nimbule.data.MusicArtworkJobCoordinator
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MusicArtworkJobCoordinatorTest {
    @Test
    fun slowArtworkRunsOffRequestCallerAndSameTrackRequestsCoalesce() = runTest {
        val coordinator = MusicArtworkJobCoordinator(this)
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var loads = 0
        var fastMetadataPublished = false

        assertThat(coordinator.request("track-a") {
            loads++
            started.complete(Unit)
            release.await()
        }).isTrue()
        fastMetadataPublished = true
        assertThat(coordinator.request("track-a") { loads++ }).isFalse()

        runCurrent()
        assertThat(started.isCompleted).isTrue()
        assertThat(fastMetadataPublished).isTrue()
        assertThat(loads).isEqualTo(1)
        release.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun newerTrackCancelsOldArtworkAndOnlyNewTrackCanCommit() = runTest {
        val coordinator = MusicArtworkJobCoordinator(this)
        val oldStarted = CompletableDeferred<Unit>()
        val releaseOld = CompletableDeferred<Unit>()
        val committed = mutableListOf<String>()

        coordinator.request("old") {
            oldStarted.complete(Unit)
            try {
                releaseOld.await()
                committed += "old"
            } finally {
                committed += "old-cleanup"
            }
        }
        runCurrent()
        assertThat(oldStarted.isCompleted).isTrue()

        coordinator.request("new") { committed += "new" }
        runCurrent()

        assertThat(committed).contains("old-cleanup")
        assertThat(committed).contains("new")
        assertThat(committed).doesNotContain("old")
    }

    @Test
    fun explicitCancellationRunsArtworkCleanup() = runTest {
        val coordinator = MusicArtworkJobCoordinator(this)
        val started = CompletableDeferred<Unit>()
        var cleaned = false
        coordinator.request("track") {
            started.complete(Unit)
            try {
                CompletableDeferred<Unit>().await()
            } finally {
                cleaned = true
            }
        }
        runCurrent()
        assertThat(started.isCompleted).isTrue()

        coordinator.cancel()
        runCurrent()
        assertThat(cleaned).isTrue()
    }
}
