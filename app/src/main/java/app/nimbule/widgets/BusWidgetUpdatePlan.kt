package app.nimbule.widgets

import android.content.Intent

internal data class BusWidgetPixelSize(val widthPx: Int, val heightPx: Int)

internal data class BusWidgetInstanceSize(
    val appWidgetId: Int,
    val maxWidthDp: Int,
    val maxHeightDp: Int,
)

internal data class BusCycleControlGeometry(
    val widthPx: Float,
    val heightPx: Float,
    val endMarginPx: Float,
)

/** Pure planning shared by AppWidgetProvider callbacks and unit tests. */
internal object BusWidgetUpdatePlan {
    private const val DEFAULT_WIDTH_DP = 220
    private const val DEFAULT_HEIGHT_DP = 80
    private const val COMPACT_WIDTH_DP = 210f
    private const val COMPACT_HEIGHT_DP = 100f

    private val systemRefreshActions = setOf(
        Intent.ACTION_TIME_CHANGED,
        Intent.ACTION_TIMEZONE_CHANGED,
        Intent.ACTION_DATE_CHANGED,
    )

    fun pixelSize(maxWidthDp: Int, maxHeightDp: Int, density: Float): BusWidgetPixelSize {
        val safeDensity = density.takeIf { it.isFinite() && it > 0f } ?: 1f
        val widthDp = maxWidthDp.takeIf { it > 0 } ?: DEFAULT_WIDTH_DP
        val heightDp = maxHeightDp.takeIf { it > 0 } ?: DEFAULT_HEIGHT_DP
        return BusWidgetPixelSize(
            widthPx = (widthDp * safeDensity).toInt().coerceAtLeast(1),
            heightPx = (heightDp * safeDensity).toInt().coerceAtLeast(1),
        )
    }

    fun isCompact(widthDp: Float, heightDp: Float): Boolean =
        widthDp < COMPACT_WIDTH_DP || heightDp < COMPACT_HEIGHT_DP

    /** Maps the cycle affordance into host pixels after the background bitmap is scaled to fit. */
    fun cycleControlGeometry(hostSize: BusWidgetPixelSize): BusCycleControlGeometry {
        val renderWidth = hostSize.widthPx.coerceIn(220, 980)
        val renderHeight = hostSize.heightPx.coerceIn(88, 280)
        val scaleX = hostSize.widthPx.toFloat() / renderWidth
        val scaleY = hostSize.heightPx.toFloat() / renderHeight
        val chipPx = (renderHeight * 0.34f).toInt().coerceAtLeast(20).toFloat()
        return BusCycleControlGeometry(
            widthPx = chipPx * scaleX,
            heightPx = chipPx * scaleY,
            endMarginPx = renderHeight * 0.10f * scaleX,
        )
    }

    fun groups(
        instances: Iterable<BusWidgetInstanceSize>,
        density: Float,
    ): Map<BusWidgetPixelSize, List<Int>> = buildMap {
        val grouped = linkedMapOf<BusWidgetPixelSize, MutableList<Int>>()
        for (instance in instances) {
            val size = pixelSize(instance.maxWidthDp, instance.maxHeightDp, density)
            grouped.getOrPut(size, ::mutableListOf).add(instance.appWidgetId)
        }
        putAll(grouped)
    }

    fun restoredPairs(oldIds: IntArray, newIds: IntArray): List<Pair<Int, Int>> {
        require(oldIds.size == newIds.size) { "Widget restore ID arrays must have matching lengths" }
        return oldIds.indices.map { oldIds[it] to newIds[it] }
    }

    fun isSystemRefreshAction(action: String?): Boolean = action in systemRefreshActions
}

/** Tracks last successfully published content per widget instance. Caller serializes access. */
internal class BusWidgetPublicationCache {
    private val fingerprintsByWidget = HashMap<Int, String>()

    fun changedWidgetIds(widgetIds: List<Int>, fingerprint: String): List<Int> =
        widgetIds.filter { fingerprintsByWidget[it] != fingerprint }

    fun record(widgetIds: List<Int>, fingerprint: String) {
        widgetIds.forEach { fingerprintsByWidget[it] = fingerprint }
    }

    fun retain(widgetIds: Set<Int>) {
        fingerprintsByWidget.keys.retainAll(widgetIds)
    }
}
