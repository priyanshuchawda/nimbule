package app.nimbule.ui

/** User intent required before an app variant may change the system wallpaper. */
enum class WallpaperApplyIntent {
    USER_SELECTION,
    AUTOMATIC_DAY_PART,
}

/** Pure policy kept separate from Android APIs so variant and intent rules are testable. */
object WallpaperMutationPolicy {
    fun shouldReconcileOnStartup(automaticWallpaperEnabled: Boolean, manualOverride: Boolean): Boolean =
        automaticWallpaperEnabled && !manualOverride

    fun canApply(
        variantAllowsMutation: Boolean,
        intent: WallpaperApplyIntent,
        automaticWallpaperEnabled: Boolean = false,
    ): Boolean = variantAllowsMutation && when (intent) {
        WallpaperApplyIntent.USER_SELECTION -> true
        WallpaperApplyIntent.AUTOMATIC_DAY_PART -> automaticWallpaperEnabled
    }
}
