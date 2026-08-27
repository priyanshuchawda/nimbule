package app.nimbule.ui

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.ui.graphics.Color

/**
 * Soft Material You-ish tones derived from the live wallpaper.
 */
object WallpaperTone {
    data class Tones(
        val surface: Int,
        val surfaceStrong: Int,
        val ink: Int,
        val inkMuted: Int,
        val accent: Int,
        val onAccent: Int,
        val accentSoft: Int,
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
                    return Tones(
                        surface = softSurface(primary),
                        surfaceStrong = softSurface(secondary, 0.55f),
                        ink = 0xFF0B1F24.toInt(),
                        inkMuted = 0xFF3A5C62.toInt(),
                        accent = deepAccent(primary),
                        onAccent = 0xFFF0FDFA.toInt(),
                        accentSoft = softAccentPill(primary),
                    )
                }
            } catch (_: Exception) {
                // fall through
            }
        }
        return Tones(
            surface = 0xFFEAF4F2.toInt(),
            surfaceStrong = 0xFFD7EBE8.toInt(),
            ink = 0xFF0B1F24.toInt(),
            inkMuted = 0xFF3A5C62.toInt(),
            accent = 0xFF0F766E.toInt(),
            onAccent = 0xFFF0FDFA.toInt(),
            accentSoft = 0xFFB8F06E.toInt(), // lime-ish like media device chip
        )
    }

    fun composeSurface(tones: Tones) = Color(tones.surface)
    fun composeAccent(tones: Tones) = Color(tones.accent)

    private fun softSurface(argb: Int, light: Float = 0.72f): Int {
        val r = AndroidColor.red(argb)
        val g = AndroidColor.green(argb)
        val b = AndroidColor.blue(argb)
        fun mix(c: Int) = (c * (1f - light) + 255 * light).toInt().coerceIn(0, 255)
        return AndroidColor.rgb(mix(r), mix(g), mix(b))
    }

    private fun deepAccent(argb: Int): Int {
        val r = (AndroidColor.red(argb) * 0.45f).toInt().coerceIn(0, 255)
        val g = (AndroidColor.green(argb) * 0.55f).toInt().coerceIn(0, 255)
        val b = (AndroidColor.blue(argb) * 0.50f).toInt().coerceIn(0, 255)
        return AndroidColor.rgb(r, g, b)
    }

    private fun softAccentPill(argb: Int): Int {
        // Punchy lime-leaning chip for device/status
        val g = AndroidColor.green(argb).coerceAtLeast(160)
        val r = (AndroidColor.red(argb) * 0.4f + 140).toInt().coerceIn(0, 255)
        val b = (AndroidColor.blue(argb) * 0.25f + 40).toInt().coerceIn(0, 255)
        return AndroidColor.rgb(r, g.coerceIn(180, 255), b)
    }
}
