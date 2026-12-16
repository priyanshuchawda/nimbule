package app.nimbule.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperMutationPolicyTest {
    @Test
    fun freshInstallDoesNotReconcileOrApplyWallpaperOnStartup() {
        assertFalse(
            WallpaperMutationPolicy.shouldReconcileOnStartup(
                automaticWallpaperEnabled = false,
                manualOverride = false,
            ),
        )
    }

    @Test
    fun startupReconcilesOnlyWhenAutomationWasExplicitlyEnabled() {
        assertTrue(
            WallpaperMutationPolicy.shouldReconcileOnStartup(
                automaticWallpaperEnabled = true,
                manualOverride = false,
            ),
        )
        assertFalse(
            WallpaperMutationPolicy.shouldReconcileOnStartup(
                automaticWallpaperEnabled = true,
                manualOverride = true,
            ),
        )
    }

    @Test
    fun benchmarkAndPreviewVariantsDenyExplicitAndAutomaticWrites() {
        for (intent in WallpaperApplyIntent.entries) {
            assertFalse(
                WallpaperMutationPolicy.canApply(
                    variantAllowsMutation = false,
                    intent = intent,
                    automaticWallpaperEnabled = true,
                ),
            )
        }
    }

    @Test
    fun dailyVariantAllowsExplicitUserSelection() {
        assertTrue(
            WallpaperMutationPolicy.canApply(
                variantAllowsMutation = true,
                intent = WallpaperApplyIntent.USER_SELECTION,
            ),
        )
    }

    @Test
    fun automaticChangesRequireUserEnabledSchedule() {
        assertFalse(
            WallpaperMutationPolicy.canApply(
                variantAllowsMutation = true,
                intent = WallpaperApplyIntent.AUTOMATIC_DAY_PART,
                automaticWallpaperEnabled = false,
            ),
        )
        assertTrue(
            WallpaperMutationPolicy.canApply(
                variantAllowsMutation = true,
                intent = WallpaperApplyIntent.AUTOMATIC_DAY_PART,
                automaticWallpaperEnabled = true,
            ),
        )
    }
}
