package app.nimbule

import app.nimbule.widgets.WidgetRefreshBatch
import app.nimbule.widgets.WidgetRefreshBatchAccumulator
import app.nimbule.widgets.WidgetRefreshReason
import app.nimbule.widgets.WidgetRefreshTarget
import com.google.common.truth.Truth.assertThat
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.junit.Test

class WidgetRefreshPlanTest {
    @Test
    fun duplicateWallpaperTriggersMergeIntoOneTargetSet() {
        val batch = WidgetRefreshBatch.forReason(WidgetRefreshReason.WALLPAPER_APPLIED)
            .merge(WidgetRefreshReason.WALLPAPER_COLORS_CHANGED)
            .merge(WidgetRefreshReason.WALLPAPER_APPLIED)

        assertThat(batch.reasons).containsExactly(
            WidgetRefreshReason.WALLPAPER_APPLIED,
            WidgetRefreshReason.WALLPAPER_COLORS_CHANGED,
        )
        assertThat(batch.targets).containsExactlyElementsIn(WidgetRefreshTarget.entries)
        assertThat(batch.immediate).isFalse()
    }

    @Test
    fun permissionRefreshesOnlyTargetAffectedWidgets() {
        val photo = WidgetRefreshBatch.forReason(WidgetRefreshReason.PHOTO_PERMISSION_CHANGED)
        assertThat(photo.targets).containsExactly(WidgetRefreshTarget.POLAROID)
        assertThat(photo.immediate).isTrue()

        val bluetooth = WidgetRefreshBatch.forReason(WidgetRefreshReason.BLUETOOTH_PERMISSION_CHANGED)
        assertThat(bluetooth.targets).containsExactly(
            WidgetRefreshTarget.CAPSULE,
            WidgetRefreshTarget.MUSIC,
            WidgetRefreshTarget.NOW,
        )
        assertThat(bluetooth.targets).doesNotContain(WidgetRefreshTarget.BUS)
        assertThat(bluetooth.targets).doesNotContain(WidgetRefreshTarget.POLAROID)
    }

    @Test
    fun explicitRefreshMakesMergedBatchImmediateWithoutDroppingEarlierReasons() {
        val batch = WidgetRefreshBatch.forReason(WidgetRefreshReason.PHOTO_PERMISSION_CHANGED)
            .merge(WidgetRefreshReason.EXPLICIT_REFRESH_ALL)

        assertThat(batch.immediate).isTrue()
        assertThat(batch.reasons).containsExactly(
            WidgetRefreshReason.PHOTO_PERMISSION_CHANGED,
            WidgetRefreshReason.EXPLICIT_REFRESH_ALL,
        )
        assertThat(batch.targets).containsExactlyElementsIn(WidgetRefreshTarget.entries)
    }

    @Test
    fun concurrentRequestsAreMergedWithoutLosingReasonsOrTargets() {
        val accumulator = WidgetRefreshBatchAccumulator()
        val start = CountDownLatch(1)
        val finished = CountDownLatch(8)
        val reasons = listOf(
            WidgetRefreshReason.WALLPAPER_APPLIED,
            WidgetRefreshReason.PHOTO_PERMISSION_CHANGED,
            WidgetRefreshReason.BLUETOOTH_PERMISSION_CHANGED,
            WidgetRefreshReason.APPLICATION_INITIALIZATION,
        )
        repeat(8) { worker ->
            thread {
                start.await()
                repeat(100) { index -> accumulator.add(reasons[(worker + index) % reasons.size], null) }
                finished.countDown()
            }
        }
        start.countDown()

        assertThat(finished.await(5, TimeUnit.SECONDS)).isTrue()
        val batch = accumulator.take()?.batch
        assertThat(batch).isNotNull()
        assertThat(batch!!.reasons).containsExactlyElementsIn(reasons)
        assertThat(batch.targets).containsExactlyElementsIn(WidgetRefreshTarget.entries)
        assertThat(batch.immediate).isTrue()
        assertThat(accumulator.take()).isNull()
    }

    @Test
    fun requestArrivingAfterBatchWasTakenIsRetainedForNextBatch() {
        val accumulator = WidgetRefreshBatchAccumulator()
        accumulator.add(WidgetRefreshReason.WALLPAPER_APPLIED, null)
        val activeBatch = accumulator.take()

        accumulator.add(WidgetRefreshReason.BLUETOOTH_PERMISSION_CHANGED, null)
        val nextBatch = accumulator.take()

        assertThat(activeBatch?.batch?.reasons)
            .containsExactly(WidgetRefreshReason.WALLPAPER_APPLIED)
        assertThat(nextBatch?.batch?.reasons)
            .containsExactly(WidgetRefreshReason.BLUETOOTH_PERMISSION_CHANGED)
        assertThat(nextBatch?.batch?.targets).containsExactly(
            WidgetRefreshTarget.CAPSULE,
            WidgetRefreshTarget.MUSIC,
            WidgetRefreshTarget.NOW,
        )
        assertThat(nextBatch?.batch?.immediate).isTrue()
        assertThat(accumulator.take()).isNull()
    }
}
