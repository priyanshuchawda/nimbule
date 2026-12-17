package app.nimbule

import android.content.ComponentCallbacks2
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NimbuleDiagnosticsTest {
    @Test
    fun trimPolicyKeepsUiHiddenCacheAndTrimsWhenBackgroundCached() {
        assertThat(NimbuleDiagnostics.shouldTrimRebuildableCaches(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
            .isFalse()
        assertThat(NimbuleDiagnostics.shouldTrimRebuildableCaches(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND))
            .isTrue()
        assertThat(NimbuleDiagnostics.shouldTrimRebuildableCaches(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND + 1))
            .isTrue()
    }

    @Test
    fun failureDiagnosticOmitsExceptionMessage() {
        val message = NimbuleDiagnostics.privacySafeFailure(
            event = "photo_query_failed",
            error = IllegalStateException("private content URI content://media/images/42"),
        )

        assertThat(message).contains("event=photo_query_failed")
        assertThat(message).contains("failureType=IllegalStateException")
        assertThat(message).doesNotContain("content://")
        assertThat(message).doesNotContain("/42")
    }
}
