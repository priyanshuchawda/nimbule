package app.nimbule.widgets

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Fake editorial asymmetry inside a full-width widget cell.
 * More end padding → shorter glass → less "notification card".
 */
enum class ContextWidth {
    /** ~90% — greeting / briefing */
    Greeting,
    /** ~88% — WhatsApp */
    Message,
    /** ~82% — next / calendar */
    Now,
    /** ~78% — buds / compact device */
    Device,
    /** ~86% — music playing */
    Music,
    /** typography only */
    Bare,
}

object ContextLayout {
    fun startPad(width: ContextWidth): Dp = when (width) {
        ContextWidth.Bare -> 10.dp
        else -> 8.dp
    }

    fun endPad(width: ContextWidth): Dp = when (width) {
        ContextWidth.Greeting -> 14.dp
        ContextWidth.Message -> 22.dp
        ContextWidth.Now -> 36.dp
        ContextWidth.Device -> 48.dp
        ContextWidth.Music -> 20.dp
        ContextWidth.Bare -> 56.dp
    }

    fun corner(): Dp = 24.dp

    /** WhatsApp brand green (ARGB). */
    const val WHATSAPP_ACCENT: Int = 0xFF25D366.toInt()
    const val CALENDAR_ACCENT: Int = 0xFF7EB6FF.toInt()
    const val DEVICE_ACCENT: Int = 0xFF9BB0FF.toInt()
    const val MUSIC_ACCENT: Int = 0xFFE8A0BF.toInt()
}
