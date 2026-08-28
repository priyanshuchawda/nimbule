package app.nimbule.data

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor

/** Dominant colors from album art → frosted capsule tint + ink. */
object AlbumArtPalette {
    data class Colors(
        val vibrant: Int,
        val muted: Int,
        val glassStart: Int,
        val glassEnd: Int,
        val border: Int,
        val ink: Int,
        val inkMuted: Int,
        val control: Int,
        val light: Boolean,
    )

    /** Dark ink on light fills (lime / cream), light ink on dark fills. */
    fun inkOn(fillArgb: Int): Int =
        if (luminance(fillArgb) > 0.48f) 0xFF15202B.toInt() else 0xFFF8FAFC.toInt()

    fun from(bitmap: Bitmap?, fallbackAccent: Int = 0xFFE8A0BF.toInt()): Colors {
        if (bitmap == null) return fallback(fallbackAccent)
        val sample = Bitmap.createScaledBitmap(bitmap, 32, 32, false)
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0
        var bestSat = -1f
        var vR = 128
        var vG = 128
        var vB = 128
        for (x in 0 until sample.width) {
            for (y in 0 until sample.height) {
                val c = sample.getPixel(x, y)
                if (AndroidColor.alpha(c) < 96) continue
                val r = AndroidColor.red(c)
                val g = AndroidColor.green(c)
                val b = AndroidColor.blue(c)
                rSum += r
                gSum += g
                bSum += b
                count++
                val sat = saturation(r, g, b)
                if (sat > bestSat) {
                    bestSat = sat
                    vR = r
                    vG = g
                    vB = b
                }
            }
        }
        if (sample !== bitmap) sample.recycle()
        if (count == 0) return fallback(fallbackAccent)

        val avgR = (rSum / count).toInt()
        val avgG = (gSum / count).toInt()
        val avgB = (bSum / count).toInt()
        val vibrant = AndroidColor.rgb(vR, vG, vB)
        val muted = AndroidColor.rgb(avgR, avgG, avgB)
        val lum = luminance(vibrant)
        val light = lum > 0.52f

        val glassStart = if (light) {
            withAlpha(mixToward(vibrant, 0xFFFFFFFF.toInt(), 0.28f), 0xC4)
        } else {
            withAlpha(mixToward(vibrant, 0xFF141018.toInt(), 0.38f), 0xC8)
        }
        val glassEnd = if (light) {
            withAlpha(mixToward(muted, 0xFFE8ECF0.toInt(), 0.22f), 0xB8)
        } else {
            withAlpha(mixToward(muted, 0xFF0A0C14.toInt(), 0.48f), 0xD0)
        }

        return Colors(
            vibrant = vibrant,
            muted = muted,
            glassStart = glassStart,
            glassEnd = glassEnd,
            border = if (light) 0x55FFFFFF else 0x44FFFFFF,
            ink = if (light) 0xFF15202B.toInt() else 0xFFF8FAFC.toInt(),
            inkMuted = if (light) 0xCC3D4F63.toInt() else 0xCCE5E7EB.toInt(),
            control = if (light) 0xFF15202B.toInt() else 0xF2FFFFFF.toInt(),
            light = light,
        )
    }

    private fun fallback(accent: Int): Colors {
        val base = mixToward(accent, 0xFF1A1428.toInt(), 0.72f)
        return Colors(
            vibrant = accent,
            muted = base,
            glassStart = withAlpha(mixToward(base, 0xFF2A2438.toInt(), 0.35f), 0xD6),
            glassEnd = withAlpha(mixToward(base, 0xFF0A0812.toInt(), 0.55f), 0xE8),
            border = 0x44FFFFFF,
            ink = 0xFFF8FAFC.toInt(),
            inkMuted = 0xCCE5E7EB.toInt(),
            control = 0xF2FFFFFF.toInt(),
            light = false,
        )
    }

    private fun saturation(r: Int, g: Int, b: Int): Float {
        val max = maxOf(r, g, b) / 255f
        val min = minOf(r, g, b) / 255f
        val delta = max - min
        return if (max == 0f) 0f else delta / max
    }

    private fun luminance(argb: Int): Float {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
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
}
