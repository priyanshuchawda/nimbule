package app.nimbule

import android.content.Intent
import app.nimbule.widgets.BusWidgetInstanceSize
import app.nimbule.widgets.BusWidgetPixelSize
import app.nimbule.widgets.BusWidgetUpdatePlan
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.Assert.assertThrows

class BusWidgetUpdatePlanTest {
    @Test
    fun groupsOnlyWidgetInstancesWithTheSamePixelDimensions() {
        val groups = BusWidgetUpdatePlan.groups(
            listOf(
                BusWidgetInstanceSize(appWidgetId = 7, maxWidthDp = 150, maxHeightDp = 160),
                BusWidgetInstanceSize(appWidgetId = 8, maxWidthDp = 150, maxHeightDp = 160),
                BusWidgetInstanceSize(appWidgetId = 9, maxWidthDp = 300, maxHeightDp = 110),
            ),
            density = 3f,
        )

        assertThat(groups[BusWidgetPixelSize(widthPx = 450, heightPx = 480)])
            .containsExactly(7, 8).inOrder()
        assertThat(groups[BusWidgetPixelSize(widthPx = 900, heightPx = 330)])
            .containsExactly(9)
    }

    @Test
    fun invalidDimensionsUseTheExistingDefaultSize() {
        assertThat(BusWidgetUpdatePlan.pixelSize(maxWidthDp = 0, maxHeightDp = -1, density = 3f))
            .isEqualTo(BusWidgetPixelSize(widthPx = 660, heightPx = 240))
    }

    @Test
    fun usesCompactPresentationForSmallWidgetSizesOnly() {
        assertThat(BusWidgetUpdatePlan.isCompact(widthDp = 188f, heightDp = 82f)).isTrue()
        assertThat(BusWidgetUpdatePlan.isCompact(widthDp = 338f, heightDp = 166f)).isFalse()
        assertThat(BusWidgetUpdatePlan.isCompact(widthDp = 210f, heightDp = 100f)).isFalse()
    }

    @Test
    fun restorePairsTargetReplacementWidgetIds() {
        assertThat(BusWidgetUpdatePlan.restoredPairs(intArrayOf(7, 8), intArrayOf(27, 28)))
            .containsExactly(7 to 27, 8 to 28).inOrder()
    }

    @Test
    fun restoreRejectsMismatchedIdArrays() {
        assertThrows(IllegalArgumentException::class.java) {
            BusWidgetUpdatePlan.restoredPairs(intArrayOf(7), intArrayOf(27, 28))
        }
    }

    @Test
    fun cycleControlGeometryMatchesClampedBitmapWhenHostAspectDiffers() {
        val control = BusWidgetUpdatePlan.cycleControlGeometry(
            BusWidgetPixelSize(widthPx = 930, heightPx = 459),
        )

        assertThat(control.widthPx).isWithin(0.01f).of(95f)
        assertThat(control.heightPx).isWithin(0.1f).of(95f * (459f / 280f))
        assertThat(control.endMarginPx).isWithin(0.01f).of(28f)
    }

    @Test
    fun onlyPlatformRefreshEventsScheduleBusPublication() {
        assertThat(BusWidgetUpdatePlan.isSystemRefreshAction(Intent.ACTION_SCREEN_ON)).isFalse()
        assertThat(BusWidgetUpdatePlan.isSystemRefreshAction(Intent.ACTION_TIME_CHANGED)).isTrue()
        assertThat(BusWidgetUpdatePlan.isSystemRefreshAction(Intent.ACTION_TIMEZONE_CHANGED)).isTrue()
        assertThat(BusWidgetUpdatePlan.isSystemRefreshAction(Intent.ACTION_DATE_CHANGED)).isTrue()
        assertThat(BusWidgetUpdatePlan.isSystemRefreshAction(BusCycleAction.VALUE)).isFalse()
        assertThat(BusWidgetUpdatePlan.isSystemRefreshAction(null)).isFalse()
    }

    private object BusCycleAction {
        const val VALUE = "app.nimbule.action.BUS_CYCLE"
    }
}
