package app.nimbule.ui

import android.content.Context
import app.nimbule.M1Trace
import app.nimbule.data.WallpaperScheduleStore
import app.nimbule.widgets.WallpaperDayPartScheduler
import app.nimbule.widgets.WidgetRefresh
import app.nimbule.widgets.WidgetRefreshReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Applies the curated wallpaper for the current IST day part, if auto mode allows.
 */
object WallpaperDayPartEngine {
    suspend fun applyCurrentIfNeeded(
        context: Context,
        force: Boolean = false,
        awaitWidgetRefresh: Boolean = false,
    ): ApplyResult = M1Trace.asyncSpan("Wallpaper.applyCurrentIfNeeded") {
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            val store = WallpaperScheduleStore(app)
            val part = DayPartResolver.fromEpoch()
            val family = store.family()
            val wallpaperId = family.wallpaperIdFor(part)
            val option = NimbuleWallpaper.byId(wallpaperId)
                ?: return@withContext ApplyResult.Skipped("Wallpaper $wallpaperId missing")

            if (!store.autoEnabled() || store.manualOverride()) {
                WallpaperDayPartScheduler.cancel(app)
                return@withContext ApplyResult.Skipped("Auto wallpaper is off")
            }

            if (!force && !store.shouldApply(part)) {
                WallpaperDayPartScheduler.schedule(app)
                return@withContext ApplyResult.Unchanged(part, option.title)
            }

            val ok = NimbuleWallpaper.apply(
                app,
                option,
                intent = WallpaperApplyIntent.AUTOMATIC_DAY_PART,
                automaticWallpaperEnabled = store.autoEnabled() && !store.manualOverride(),
            )
            if (ok) {
                store.markApplied(part)
                WallpaperDayPartScheduler.schedule(app)
                if (awaitWidgetRefresh) {
                    val result = WidgetRefresh.requestAndAwait(
                        app,
                        WidgetRefreshReason.WALLPAPER_APPLIED,
                    )
                    when {
                        result == null -> android.util.Log.w(
                            "NimbuleWallpaper",
                            "Widget refresh did not finish before its bounded receiver wait expired",
                        )
                        result.batchFailed || result.failedTargets.isNotEmpty() -> android.util.Log.w(
                            "NimbuleWallpaper",
                            "Widget refresh completed with failures: ${result.failedTargets}",
                        )
                    }
                } else {
                    WidgetRefresh.request(app, WidgetRefreshReason.WALLPAPER_APPLIED)
                }
                ApplyResult.Applied(part, option.title, family)
            } else {
                ApplyResult.Failed(part, option.title)
            }
        }
    }

    suspend fun applyPartNow(context: Context, part: DayPart): Boolean =
        M1Trace.asyncSpan("Wallpaper.applyPartNow") {
            withContext(Dispatchers.IO) {
                val app = context.applicationContext
                val family = WallpaperScheduleStore(app).family()
                val option = NimbuleWallpaper.byId(family.wallpaperIdFor(part))
                    ?: return@withContext false
                val ok = NimbuleWallpaper.apply(
                    app,
                    option,
                    intent = WallpaperApplyIntent.USER_SELECTION,
                )
                if (ok) {
                    val store = WallpaperScheduleStore(app)
                    store.markApplied(part)
                    store.setManualOverride()
                    WidgetRefresh.request(app, WidgetRefreshReason.WALLPAPER_APPLIED)
                    if (store.autoEnabled()) {
                        WallpaperDayPartScheduler.schedule(app)
                    } else {
                        WallpaperDayPartScheduler.cancel(app)
                    }
                }
                ok
            }
        }

    sealed class ApplyResult {
        data class Applied(val part: DayPart, val title: String, val family: WallpaperFamily) : ApplyResult()
        data class Unchanged(val part: DayPart, val title: String) : ApplyResult()
        data class Failed(val part: DayPart, val title: String) : ApplyResult()
        data class Skipped(val reason: String) : ApplyResult()
    }
}
