package app.nimbule.ui

import android.content.Context
import androidx.compose.ui.graphics.Color

enum class NimbuleMood { DAY, EVENING, NIGHT }

/**
 * Two widget families. Wallpaper brightness picks light vs dark glass;
 * wallpaper hue only tints the fill. Time of day never chooses the family.
 *
 * Light glass — pale leftover recipes (snow, peony-light):
 *   tinted fill, 70–82% opacity, dark ink
 * Dark glass — Hybrid day + all night slots (Pixel-style on light walls):
 *   same-hue forest/teal/mauve, 80–90% opacity, light ink + bright hands
 */
object WallpaperTone {
    data class GlanceTokens(
        val pill: Int,
        val pillBorder: Int,
        val chip: Int,
        val ink: Int,
        val inkMuted: Int,
        val onChip: Int,
    )

    data class Tones(
        val mood: NimbuleMood,
        val glass: Int,
        val glassBorder: Int,
        val weatherGlass: Int,
        val ink: Int,
        val inkMuted: Int,
        val bareInk: Int,
        val bareInkMuted: Int,
        val lightWallpaper: Boolean,
        val accent: Int,
        val onAccent: Int,
        val accentSoft: Int,
        val clockFace: Int,
        val clockRing: Int,
        val clockHand: Int,
        val clockHandAlt: Int,
        val onClock: Int,
        val darkText: Boolean,
        val glance: GlanceTokens,
    )

    private const val LIGHT_BASE = 0xFFF2F3F3.toInt()
    private const val DARK_BASE = 0xFF1B1E25.toInt()
    private const val LIGHT_INK = 0xFF202329.toInt()

    /** Pale / cream / snow / bright sky — not a time-of-day switch. */
    fun isLightFamily(luminance: Float, saturation: Float = 0f): Boolean {
        if (luminance >= 0.50f) return true
        if (luminance <= 0.40f) return false
        // Mid band: muted pale (sage, jade, fog) stays light; busy color goes dark.
        return saturation < 0.22f && luminance >= 0.45f
    }

    fun resolve(context: Context, hour24: Int = app.nimbule.data.NimbuleTime.hour24()): Tones {
        val part = DayPartResolver.fromHour(hour24)
        val mood = part.toMood()
        val tones = WallpaperRecipe.forId(WallpaperProbe.wallpaperId(context))?.let { fromRecipe(it, mood) }
            ?: run {
                val sample = WallpaperProbe.current(context)
                fromSample(sample.luminance, sample.tint, sample.saturation, mood)
            }
        return dimIfSilent(tones, part)
    }

    fun fromRecipe(recipe: WallpaperRecipe, mood: NimbuleMood = NimbuleMood.DAY): Tones {
        val fill = recipe.face
        val alpha = recipe.faceAlpha
        val glass = withAlpha(fill, alpha)
        val border = withAlpha(recipe.ring, if (recipe.light) 0x5A else 0x70)
        val chipFill = mixToward(fill, 0xFFFFFFFF.toInt(), if (recipe.light) 0.08f else 0.11f)
        val ink = if (recipe.light) recipe.hands else recipe.date
        val muted = if (recipe.light) recipe.date else recipe.hands
        val glanceAlpha = (alpha - 22).coerceIn(160, 220)
        val clockAlpha = if (recipe.light) alpha else (alpha - 10).coerceIn(168, 220)
        return Tones(
            mood = mood,
            glass = glass,
            glassBorder = border,
            weatherGlass = withAlpha(chipFill, (alpha + 8).coerceAtMost(232)),
            ink = ink,
            inkMuted = withAlpha(muted, 0xE6),
            bareInk = ink,
            bareInkMuted = withAlpha(muted, 0xCC),
            lightWallpaper = recipe.light,
            accent = recipe.accent,
            onAccent = ink,
            accentSoft = recipe.ring,
            clockFace = withAlpha(fill, clockAlpha),
            clockRing = recipe.ring,
            clockHand = recipe.accent,
            clockHandAlt = recipe.accent,
            onClock = recipe.date,
            darkText = recipe.light,
            glance = GlanceTokens(
                pill = withAlpha(fill, glanceAlpha),
                pillBorder = border,
                chip = withAlpha(chipFill, 0xEC),
                ink = ink,
                inkMuted = withAlpha(muted, 0xE6),
                onChip = ink,
            ),
        )
    }

    /**
     * Fallback when nothing has been sampled yet (tests, first boot).
     * Still not a design source — wallpaper probe wins as soon as it exists.
     */
    fun forPart(part: DayPart): Tones {
        val (lum, tint, sat) = when (part) {
            DayPart.MORNING -> Triple(0.80f, 0xFFD0C8CE.toInt(), 0.08f)
            DayPart.DAY -> Triple(0.57f, 0xFF79979A.toInt(), 0.18f)
            DayPart.AFTERNOON -> Triple(0.49f, 0xFF6F8078.toInt(), 0.14f)
            DayPart.EVENING -> Triple(0.36f, 0xFF5D5D5F.toInt(), 0.04f)
            DayPart.SUNSET -> Triple(0.31f, 0xFF554A67.toInt(), 0.22f)
            DayPart.NIGHT -> Triple(0.22f, 0xFF2A3348.toInt(), 0.16f)
            DayPart.SILENT -> Triple(0.08f, 0xFF12141A.toInt(), 0.04f)
        }
        return dimIfSilent(fromSample(lum, tint, sat, part.toMood()), part)
    }

    fun fromSample(
        luminance: Float,
        tintArgb: Int,
        saturation: Float = 0.12f,
        mood: NimbuleMood = NimbuleMood.DAY,
    ): Tones {
        val light = isLightFamily(luminance, saturation)
        val wash = desaturate(tintArgb, 0.48f)
        if (light) {
            val fill = mixToward(LIGHT_BASE, wash, 0.16f)
            // Brighter wallpaper → slightly more of it showing through (70–82%).
            val t = ((luminance - 0.45f) / 0.45f).coerceIn(0f, 1f)
            val alpha = lerp(209, 179, t) // 82% → 70%
            val glass = withAlpha(fill, alpha)
            val chipFill = mixToward(fill, 0xFFFFFFFF.toInt(), 0.10f)
            val border = withAlpha(mixToward(wash, LIGHT_INK, 0.22f), 0x3A)
            val muted = mixToward(LIGHT_INK, wash, 0.28f)
            val accent = mixToward(wash, LIGHT_INK, 0.18f)
            val glanceAlpha = (alpha - 22).coerceIn(160, 210)
            return Tones(
                mood = mood,
                glass = glass,
                glassBorder = border,
                weatherGlass = withAlpha(chipFill, (alpha + 10).coerceAtMost(230)),
                ink = LIGHT_INK,
                inkMuted = withAlpha(muted, 0xE6),
                bareInk = LIGHT_INK,
                bareInkMuted = withAlpha(muted, 0xCC),
                lightWallpaper = true,
                accent = accent,
                onAccent = LIGHT_INK,
                accentSoft = mixToward(fill, wash, 0.20f),
                clockFace = withAlpha(fill, (alpha + 14).coerceAtMost(232)),
                clockRing = mixToward(fill, wash, 0.22f),
                clockHand = mixToward(LIGHT_INK, wash, 0.12f),
                clockHandAlt = mixToward(LIGHT_INK, 0xFF4A5560.toInt(), 0.35f),
                onClock = LIGHT_INK,
                darkText = true,
                glance = GlanceTokens(
                    pill = withAlpha(fill, glanceAlpha),
                    pillBorder = border,
                    chip = withAlpha(chipFill, 0xE8),
                    ink = LIGHT_INK,
                    inkMuted = withAlpha(muted, 0xE6),
                    onChip = LIGHT_INK,
                ),
            )
        }

        val fill = mixToward(DARK_BASE, wash, 0.18f)
        val t = ((0.48f - luminance) / 0.48f).coerceIn(0f, 1f)
        val alpha = lerp(204, 230, t) // 80% → 90%
        val glass = withAlpha(fill, alpha)
        val chipFill = mixToward(fill, 0xFFFFFFFF.toInt(), 0.10f)
        val highlight = mixToward(fill, 0xFFB8C0C8.toInt(), 0.42f)
        val ink = 0xFFF7F7F5.toInt()
        val muted = mixToward(0xFFC8CDD2.toInt(), wash, 0.22f)
        val border = withAlpha(highlight, 0x66)
        val glanceAlpha = (alpha - 18).coerceIn(168, 220)
        return Tones(
            mood = mood,
            glass = glass,
            glassBorder = border,
            weatherGlass = withAlpha(chipFill, 0xEE),
            ink = ink,
            inkMuted = withAlpha(muted, 0xE6),
            bareInk = ink,
            bareInkMuted = withAlpha(muted, 0xCC),
            lightWallpaper = false,
            accent = mixToward(highlight, wash, 0.25f),
            onAccent = ink,
            accentSoft = highlight,
            clockFace = withAlpha(fill, (alpha + 12).coerceAtMost(242)),
            clockRing = highlight,
            clockHand = highlight,
            clockHandAlt = mixToward(highlight, wash, 0.20f),
            onClock = ink,
            darkText = false,
            glance = GlanceTokens(
                pill = withAlpha(fill, glanceAlpha),
                pillBorder = border,
                chip = withAlpha(chipFill, 0xF0),
                ink = ink,
                inkMuted = withAlpha(muted, 0xE6),
                onChip = ink,
            ),
        )
    }

    fun moodForHour(hour24: Int = app.nimbule.data.NimbuleTime.hour24()): NimbuleMood =
        DayPartResolver.fromHour(hour24).toMood()

    fun moodForDayPart(part: DayPart = DayPartResolver.fromEpoch()): NimbuleMood =
        part.toMood()

    fun composeAccent(tones: Tones) = Color(tones.accent)

    fun luminance(argb: Int): Float {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    internal fun contrastRatio(fg: Int, bg: Int): Float {
        val l1 = luminance(fg) + 0.05f
        val l2 = luminance(bg) + 0.05f
        return if (l1 > l2) l1 / l2 else l2 / l1
    }

    private fun desaturate(argb: Int, amount: Float): Int {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        val gray = (0.2126f * r + 0.7152f * g + 0.0722f * b).toInt()
        return mixRgb(r, g, b, gray, gray, gray, amount)
    }

    private fun mixToward(from: Int, toward: Int, towardWeight: Float): Int {
        fun ch(c: Int, shift: Int) = (c shr shift) and 0xFF
        return mixRgb(
            ch(from, 16), ch(from, 8), ch(from, 0),
            ch(toward, 16), ch(toward, 8), ch(toward, 0),
            towardWeight,
        )
    }

    private fun mixRgb(
        r1: Int, g1: Int, b1: Int,
        r2: Int, g2: Int, b2: Int,
        t: Float,
    ): Int {
        fun mix(a: Int, b: Int) = (a * (1f - t) + b * t).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (mix(r1, r2) shl 16) or (mix(g1, g2) shl 8) or mix(b1, b2)
    }

    private fun lerp(a: Int, b: Int, t: Float): Int =
        (a + (b - a) * t).toInt().coerceIn(0, 255)

    private fun withAlpha(argb: Int, alpha: Int): Int =
        (argb and 0x00FFFFFF) or ((alpha and 0xFF) shl 24)

    private fun dimIfSilent(tones: Tones, part: DayPart): Tones {
        if (part != DayPart.SILENT) return tones
        return tones.copy(
            glass = withAlpha(tones.glass, 0x6E),
            weatherGlass = withAlpha(tones.weatherGlass, 0x66),
            clockFace = withAlpha(tones.clockFace, 0x5A),
            glance = tones.glance.copy(
                pill = withAlpha(tones.glance.pill, 0x6A),
                chip = withAlpha(tones.glance.chip, 0x60),
            ),
        )
    }
}
