package app.nimbule.ui

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.ui.graphics.Color

/**
 * Material You tones — denser frosted glass so busy wallpapers don't eat glyphs.
 */
object WallpaperTone {
    data class Tones(
        /** Translucent glass fill (includes alpha). */
        val glass: Int,
        val glassBorder: Int,
        val weatherGlass: Int,
        val ink: Int,
        val inkMuted: Int,
        val accent: Int,
        val onAccent: Int,
        val accentSoft: Int,
        /** Clock face (deeper, more opaque). */
        val clockFace: Int,
        val clockHand: Int,
        val clockHandAlt: Int,
        val onClock: Int,
    )

    fun resolve(context: Context): Tones {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                @Suppress("DEPRECATION")
                val colors = WallpaperManager.getInstance(context)
                    .getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                if (colors != null) {
                    val primary = colors.primaryColor.toArgb()
                    val secondary = colors.secondaryColor?.toArgb() ?: primary
                    val tertiary = colors.tertiaryColor?.toArgb() ?: secondary
                    // ~78% dark frost — wallpaper peeks, text stays legible
                    val glass = withAlpha(mixToward(primary, 0xFF16101F.toInt(), 0.72f), 0xC6)
                    val weather = withAlpha(mixToward(primary, 0xFF1A1428.toInt(), 0.65f), 0xD0)
                    return Tones(
                        glass = glass,
                        glassBorder = 0x33FFFFFF,
                        weatherGlass = weather,
                        ink = 0xFFF8FAFC.toInt(),
                        inkMuted = 0xB3E5E7EB.toInt(), // ~70%
                        accent = brighten(secondary),
                        onAccent = 0xFFF8FAFC.toInt(),
                        accentSoft = softAccentPill(tertiary),
                        clockFace = withAlpha(mixToward(primary, 0xFF0F1A14.toInt(), 0.40f), 0xF2),
                        clockHand = brighten(secondary),
                        clockHandAlt = brighten(tertiary),
                        onClock = 0xFFF8FAFC.toInt(),
                    )
                }
            } catch (_: Exception) {
                // fall through
            }
        }
        return Tones(
            glass = 0xC616101F.toInt(),
            glassBorder = 0x33FFFFFF,
            weatherGlass = 0xD01A1428.toInt(),
            ink = 0xFFF8FAFC.toInt(),
            inkMuted = 0xB3E5E7EB.toInt(),
            accent = 0xFFA7F3D0.toInt(),
            onAccent = 0xFFF8FAFC.toInt(),
            accentSoft = 0xFFB8F06E.toInt(),
            clockFace = 0xF214241C.toInt(),
            clockHand = 0xFFBBF7D0.toInt(),
            clockHandAlt = 0xFFE9D5FF.toInt(),
            onClock = 0xFFF8FAFC.toInt(),
        )
    }

    fun composeAccent(tones: Tones) = Color(tones.accent)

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
