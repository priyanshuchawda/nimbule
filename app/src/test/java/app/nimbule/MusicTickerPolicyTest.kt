package app.nimbule

import app.nimbule.widgets.shouldRegisterMusicScreenReceiver
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicTickerPolicyTest {
    @Test
    fun doesNotRegisterScreenReceiverWithoutMusicWidgets() {
        assertFalse(shouldRegisterMusicScreenReceiver(0, 0, 0, 0))
    }

    @Test
    fun registersScreenReceiverWhenAnyMusicWidgetExists() {
        assertTrue(shouldRegisterMusicScreenReceiver(1, 0, 0, 0))
        assertTrue(shouldRegisterMusicScreenReceiver(0, 0, 2, 0))
    }
}
