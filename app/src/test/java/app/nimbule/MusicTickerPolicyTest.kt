package app.nimbule

import app.nimbule.widgets.shouldRegisterMusicScreenReceiver
import app.nimbule.widgets.shouldScheduleMusicFallback
import android.app.AlarmManager
import app.nimbule.widgets.MusicTicker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicTickerPolicyTest {
    @Test
    fun fallbackAlarmDoesNotWakeDevice() {
        assertEquals(AlarmManager.ELAPSED_REALTIME, MusicTicker.FALLBACK_ALARM_TYPE)
    }

    @Test
    fun doesNotRegisterScreenReceiverWithoutMusicWidgets() {
        assertFalse(shouldRegisterMusicScreenReceiver(0, 0, 0, 0))
    }

    @Test
    fun registersScreenReceiverWhenAnyMusicWidgetExists() {
        assertTrue(shouldRegisterMusicScreenReceiver(1, 0, 0, 0))
        assertTrue(shouldRegisterMusicScreenReceiver(0, 0, 2, 0))
    }

    @Test
    fun fallbackRequiresTrackInteractiveScreenAndPlacedMusicWidget() {
        assertTrue(shouldScheduleMusicFallback(true, true, intArrayOf(0, 1)))
        assertFalse(shouldScheduleMusicFallback(false, true, intArrayOf(0, 1)))
        assertFalse(shouldScheduleMusicFallback(true, false, intArrayOf(0, 1)))
        assertFalse(shouldScheduleMusicFallback(true, true, intArrayOf(0, 0)))
    }
}
