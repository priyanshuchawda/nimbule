package app.nimbule.ui

import android.app.WallpaperManager
import android.app.WallpaperColors
import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.ui.graphics.Color
import java.util.Calendar

enum class NimbuleMood { DAY, EVENING, NIGHT }

/**
 * Mini Material You — wallpaper colors + time-of-day mood drive every widget surface.
 */
object WallpaperTone {
    data class Tones(
        val mood: NimbuleMood,
        val glass: Int,
        val glassBorder: Int,
        val weatherGlass: Int,
        val ink: Int,
        val inkMuted: Int,
        val accent: Int,
        val onAccent: Int,
        val accentSoft: Int,
        val clockFace: Int,
        val clockHand: Int,
        val clockHandAlt: Int,
        val onClock: Int,
        val darkText: Boolean,
    )

    fun moodForHour(hour24: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): NimbuleMood =
        when (hour24) {
            in 6..16 -> NimbuleMood.DAY
            in 17..20 -> NimbuleMood.EVENING
            else -> NimbuleMood.NIGHT
        }

    fun resolve(context: Context, hour24: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Tones {
        val mood = moodForHour(hour24)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                @Suppress("DEPRECATION")
                val colors = WallpaperManager.getInstance(context)
                    .getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                if (colors != null) {
                    return fromWallpaperColors(colors, mood)
                }
            } catch (_: Exception) {
                // fall through
            }
        }
        return defaults(mood)
    }

    private fun fromWallpaperColors(colors: WallpaperColors, mood: NimbuleMood): Tones {
        val primary = colors.primaryColor.toArgb()
        val secondary = colors.secondaryColor?.toArgb() ?: primary
        val tertiary = colors.tertiaryColor?.toArgb() ?: secondary
        val darkText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
        } else {
            luminance(primary) > 0.55f
        }

        val accent = brighten(secondary)
        val accentAlt = brighten(tertiary)

        return if (darkText) {
            // Light botanical wallpaper → DARK frosted glass + white ink (real contrast)
            Tones(
                mood = mood,
                glass = withAlpha(mixToward(primary, 0xFF12141A.toInt(), 0.78f), moodAlpha(mood, light = false)),
                glassBorder = 0x2EFFFFFF,
                weatherGlass = withAlpha(mixToward(secondary, 0xFF1A2420.toInt(), 0.55f), 0xE6),
                ink = 0xFFF8FAFC.toInt(),
                inkMuted = 0xB3E5E7EB.toInt(),
                accent = accent,
                onAccent = 0xFF0B1F14.toInt(),
                accentSoft = softAccentPill(tertiary),
                clockFace = withAlpha(mixToward(primary, 0xFF1A2E22.toInt(), 0.55f), 0xF5),
                clockHand = accent,
                clockHandAlt = accentAlt,
                onClock = 0xFFF4FBF6.toInt(),
                darkText = false, // ink is light on dark glass
            )
        } else {
            // Dark / purple wallpaper → frosted dark glass, white ink, neon accents
            val glassMix = when (mood) {
                NimbuleMood.DAY -> 0.62f
                NimbuleMood.EVENING -> 0.72f
                NimbuleMood.NIGHT -> 0.82f
            }
            Tones(
                mood = mood,
                glass = withAlpha(mixToward(primary, 0xFF100C18.toInt(), glassMix), moodAlpha(mood, light = false)),
                glassBorder = 0x2EFFFFFF,
                weatherGlass = withAlpha(mixToward(primary, 0xFF16101F.toInt(), 0.7f), 0xD0),
                ink = 0xFFF8FAFC.toInt(),
                inkMuted = 0xB3E5E7EB.toInt(),
                accent = accent,
                onAccent = 0xFFF8FAFC.toInt(),
                accentSoft = softAccentPill(tertiary),
                clockFace = withAlpha(mixToward(primary, 0xFF0C1210.toInt(), 0.45f), 0xE8),
                clockHand = withAlpha(accent, 0xCC), // blend into wallpaper a bit
                clockHandAlt = withAlpha(accentAlt, 0xBB),
                onClock = 0xE6F8FAFC.toInt(),
                darkText = false,
            )
        }
    }

    private fun defaults(mood: NimbuleMood): Tones = Tones(
        mood = mood,
        glass = 0xC616101F.toInt(),
        glassBorder = 0x2EFFFFFF,
        weatherGlass = 0xD01A1428.toInt(),
        ink = 0xFFF8FAFC.toInt(),
        inkMuted = 0xB3E5E7EB.toInt(),
        accent = 0xFFA7F3D0.toInt(),
        onAccent = 0xFFF8FAFC.toInt(),
        accentSoft = 0xFFB8F06E.toInt(),
        clockFace = 0xE814241C.toInt(),
        clockHand = 0xCCBBF7D0.toInt(),
        clockHandAlt = 0xBBE9D5FF.toInt(),
        onClock = 0xE6F8FAFC.toInt(),
        darkText = false,
    )

    private fun moodAlpha(mood: NimbuleMood, light: Boolean): Int = when {
        light && mood == NimbuleMood.DAY -> 0xD0
        light -> 0xC4
        mood == NimbuleMood.NIGHT -> 0xD0
        mood == NimbuleMood.EVENING -> 0xC6
        else -> 0xB8
    }

    fun composeAccent(tones: Tones) = Color(tones.accent)

    private fun luminance(argb: Int): Float {
        val r = AndroidColor.red(argb) / 255f
        val g = AndroidColor.green(argb) / 255f
        val b = AndroidColor.blue(argb) / 255f
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    private fun withAlpha(argb: Int, alpha: Int): Int =
        (argb and 0x00FFFFFF) or ((alpha and 0xFF) shl 24)

    private fun mixToward(from: Int, toward: Int, towardWeight: Float): Int {
        fun ch(c: Int, shift: Int) = (c shr shift) and 0xFF
        fun mix(a: Int, b: Int) = (a * (1f - towardWeight) + b * towardWeight).toInt().coerceIn(0, 255)
        return AndroidColor.rgb(
            mix(ch(from, 16), ch(toward, 16)),
            mix(ch(from, 8), ch(toward, 8)),
            mix(ch(from, 0), ch(toward, 0)),
        )
    }

    private fun brighten(argb: Int): Int {
        val r = AndroidColor.red(argb)
        val g = AndroidColor.green(argb)
        val b = AndroidColor.blue(argb)
        fun up(c: Int) = (c + (255 - c) * 0.55f).toInt().coerceIn(0, 255)
        return AndroidColor.rgb(up(r), up(g), up(b))
    }

    private fun softAccentPill(argb: Int): Int {
        val g = AndroidColor.green(argb).coerceAtLeast(160)
        val r = (AndroidColor.red(argb) * 0.4f + 140).toInt().coerceIn(0, 255)
        val b = (AndroidColor.blue(argb) * 0.25f + 40).toInt().coerceIn(0, 255)
        return AndroidColor.rgb(r, g.coerceIn(180, 255), b)
    }
}
