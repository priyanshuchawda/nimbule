package app.nimbule.ui

import android.app.WallpaperManager
import android.app.WallpaperColors
import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.ui.graphics.Color

enum class NimbuleMood { DAY, EVENING, NIGHT }

/**
 * Mini Material You — wallpaper colors + time-of-day mood drive every widget surface.
 */
object WallpaperTone {
    data class GlanceTokens(
        val pill: Int = 0xC61C1410.toInt(),
        val pillBorder: Int = 0x2EFFFFFF.toInt(),
        val chip: Int = 0xFF6B2E2A.toInt(),
        val ink: Int = 0xFFF8FAFC.toInt(),
        val inkMuted: Int = 0xB3E5E7EB.toInt(),
        val onChip: Int = 0xFFF8F4F0.toInt(),
    )

    data class Tones(
        val mood: NimbuleMood,
        val glass: Int,
        val glassBorder: Int,
        val weatherGlass: Int,
        val ink: Int,
        val inkMuted: Int,
        /** Bare home clock — dark on light wallpaper, light on dark. */
        val bareInk: Int,
        val bareInkMuted: Int,
        val lightWallpaper: Boolean,
        val accent: Int,
        val onAccent: Int,
        val accentSoft: Int,
        val clockFace: Int,
        val clockHand: Int,
        val clockHandAlt: Int,
        val onClock: Int,
        val darkText: Boolean,
        val glance: GlanceTokens = GlanceTokens(),
    )

    fun moodForHour(hour24: Int = app.nimbule.data.NimbuleTime.hour24()): NimbuleMood =
        DayPartResolver.fromHour(hour24).toMood()

    fun moodForDayPart(part: DayPart = DayPartResolver.fromEpoch()): NimbuleMood =
        part.toMood()

    fun resolve(context: Context, hour24: Int = app.nimbule.data.NimbuleTime.hour24()): Tones {
        val part = DayPartResolver.fromHour(hour24)
        val mood = part.toMood()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                @Suppress("DEPRECATION")
                val colors = WallpaperManager.getInstance(context)
                    .getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                if (colors != null) {
                    return fromWallpaperColors(colors, mood, part)
                }
            } catch (_: Exception) {
                // fall through
            }
        }
        return defaults(mood, part)
    }

    private fun fromWallpaperColors(colors: WallpaperColors, mood: NimbuleMood, part: DayPart): Tones {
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
            // Light wallpaper → dark frosted glass + white ink on glass; dark ink bare on wallpaper.
            val glassBase = when (mood) {
                NimbuleMood.DAY -> mixToward(primary, 0xFF12141A.toInt(), 0.76f)
                NimbuleMood.EVENING -> mixToward(primary, 0xFF141018.toInt(), 0.80f)
                NimbuleMood.NIGHT -> mixToward(primary, 0xFF0A0C12.toInt(), 0.86f)
            }
            Tones(
                mood = mood,
                glass = withAlpha(glassBase, moodAlpha(mood, light = false)),
                glassBorder = 0x2EFFFFFF,
                weatherGlass = withAlpha(mixToward(secondary, 0xFF1A2420.toInt(), 0.55f), 0xE6),
                ink = 0xFFF8FAFC.toInt(),
                inkMuted = 0xB3E5E7EB.toInt(),
                bareInk = 0xFF15202B.toInt(),
                bareInkMuted = 0xCC3D4F63.toInt(),
                lightWallpaper = true,
                accent = accentForPart(part, secondary),
                onAccent = 0xFF0B1F14.toInt(),
                accentSoft = softAccentPill(tertiary),
                clockFace = withAlpha(mixToward(primary, 0xFF1A2E22.toInt(), 0.55f), 0xF5),
                clockHand = accentForPart(part, secondary),
                clockHandAlt = accentForPart(part, tertiary),
                onClock = 0xFFF4FBF6.toInt(),
                darkText = true,
                glance = glanceTokens(
                    primary,
                    secondary,
                    withAlpha(glassBase, moodAlpha(mood, light = false)),
                    0x2EFFFFFF,
                ),
            )
        } else {
            // Dark wallpaper → denser glass at night, cool accents
            val glassMix = when (mood) {
                NimbuleMood.DAY -> 0.58f
                NimbuleMood.EVENING -> 0.70f
                NimbuleMood.NIGHT -> 0.84f
            }
            val glassTint = when (mood) {
                NimbuleMood.EVENING -> 0xFF0C1218.toInt()
                NimbuleMood.NIGHT -> 0xFF080A14.toInt()
                else -> 0xFF0C1018.toInt()
            }
            Tones(
                mood = mood,
                glass = withAlpha(mixToward(primary, glassTint, glassMix), moodAlpha(mood, light = false)),
                glassBorder = 0x2EFFFFFF,
                weatherGlass = withAlpha(mixToward(primary, glassTint, 0.72f), 0xD0),
                ink = 0xFFF8FAFC.toInt(),
                inkMuted = 0xB3E5E7EB.toInt(),
                bareInk = 0xFFF8FAFC.toInt(),
                bareInkMuted = 0xCCE5E7EB.toInt(),
                lightWallpaper = false,
                accent = accentForPart(part, accent),
                onAccent = 0xFFF8FAFC.toInt(),
                accentSoft = softAccentPill(tertiary),
                clockFace = withAlpha(mixToward(primary, 0xFF0C1210.toInt(), 0.45f), 0xE8),
                clockHand = withAlpha(accentForPart(part, accent), 0xCC),
                clockHandAlt = withAlpha(accentForPart(part, accentAlt), 0xBB),
                onClock = 0xE6F8FAFC.toInt(),
                darkText = false,
                glance = glanceTokens(
                    primary,
                    secondary,
                    withAlpha(mixToward(primary, glassTint, glassMix), moodAlpha(mood, light = false)),
                    0x2EFFFFFF,
                ),
            )
        }
    }

    /** At a Glance — theme glass pill + wallpaper-colored weather chip. */
    private fun glanceTokens(primary: Int, secondary: Int, pill: Int, border: Int): GlanceTokens {
        val chipBase = mixToward(secondary, primary, 0.4f)
        var chip = mixToward(chipBase, 0xFF121820.toInt(), 0.42f)
        if (luminance(chip) > 0.40f) {
            chip = mixToward(chip, 0xFF0A1018.toInt(), 0.45f)
        }
        return GlanceTokens(
            pill = pill,
            pillBorder = border,
            chip = chip,
            ink = 0xFFF8FAFC.toInt(),
            inkMuted = 0xB3E5E7EB.toInt(),
            onChip = 0xFFF8F4F0.toInt(),
        )
    }
    private fun accentForPart(part: DayPart, baseAccent: Int): Int = when (part) {
        DayPart.MORNING -> mixToward(baseAccent, 0xFFA7F3D0.toInt(), 0.35f)
        DayPart.AFTERNOON -> mixToward(baseAccent, 0xFF93C5FD.toInt(), 0.30f)
        DayPart.EVENING -> mixToward(baseAccent, 0xFFFCD34D.toInt(), 0.28f)
        DayPart.NIGHT -> mixToward(baseAccent, 0xFFC4B5FD.toInt(), 0.32f)
    }

    private fun defaults(mood: NimbuleMood, part: DayPart): Tones {
        val light = mood == NimbuleMood.DAY
        return Tones(
        mood = mood,
        glass = 0xC616101F.toInt(),
        glassBorder = 0x2EFFFFFF,
        weatherGlass = 0xD01A1428.toInt(),
        ink = 0xFFF8FAFC.toInt(),
        inkMuted = 0xB3E5E7EB.toInt(),
        bareInk = if (light) 0xFF15202B.toInt() else 0xFFF8FAFC.toInt(),
        bareInkMuted = if (light) 0xCC3D4F63.toInt() else 0xCCE5E7EB.toInt(),
        lightWallpaper = light,
        accent = accentForPart(part, 0xFFA7F3D0.toInt()),
        onAccent = 0xFFF8FAFC.toInt(),
        accentSoft = 0xFFB8F06E.toInt(),
        clockFace = 0xE814241C.toInt(),
        clockHand = 0xCCBBF7D0.toInt(),
        clockHandAlt = 0xBBE9D5FF.toInt(),
        onClock = 0xE6F8FAFC.toInt(),
        darkText = light,
        glance = glanceTokens(0xFF7A3B32.toInt(), 0xFFC4785A.toInt(), 0xC61C1410.toInt(), 0x2EFFFFFF.toInt()),
    )
    }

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
