package app.nimbule.widgets

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pixel-like Material You analog scallop clock, rendered to a bitmap for Glance.
 */
object AnalogScallopClockRenderer {

    data class ClockColors(
        val face: Int,
        val hourHand: Int,
        val minuteHand: Int,
        val accent: Int,
        val date: Int,
    )

    fun resolveColors(context: Context): ClockColors {
        // Prefer live wallpaper Material You tones when available
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                @Suppress("DEPRECATION")
                val colors = WallpaperManager.getInstance(context)
                    .getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                if (colors != null) {
                    val primary = colors.primaryColor.toArgb()
                    val secondary = colors.secondaryColor?.toArgb()
                    val tertiary = colors.tertiaryColor?.toArgb()
                    val face = softPastel(primary)
                    val hour = deepTone(secondary ?: primary)
                    val minute = deepTone(tertiary ?: secondary ?: primary, greenBias = true)
                    return ClockColors(
                        face = face,
                        hourHand = hour,
                        minuteHand = minute,
                        accent = hour,
                        date = hour,
                    )
                }
            } catch (_: SecurityException) {
                // fall through
            } catch (_: Exception) {
                // fall through
            }
        }
        // Soft lavender / plum / forest — matches the Pixel reference vibe
        return ClockColors(
            face = 0xFFD8CBE8.toInt(),
            hourHand = 0xFF4A3560.toInt(),
            minuteHand = 0xFF2F4A3C.toInt(),
            accent = 0xFF4A3560.toInt(),
            date = 0xFF4A3560.toInt(),
        )
    }

    fun render(
        context: Context,
        sizePx: Int = 512,
        cal: Calendar = Calendar.getInstance(),
    ): Bitmap {
        val colors = resolveColors(context)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT)

        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val outer = sizePx * 0.48f

        val facePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = colors.face
        }
        canvas.drawPath(scallopPath(cx, cy, outer, petals = 12, depth = 0.11f), facePaint)

        // Subtle inner shade ring
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = sizePx * 0.012f
            color = withAlpha(colors.hourHand, 28)
        }
        canvas.drawCircle(cx, cy, outer * 0.72f, ringPaint)

        drawCurvedDate(canvas, cx, cy, outer * 0.78f, cal, colors.date, sizePx)

        // Accent pip near 4–5 o'clock
        val pipAngle = Math.toRadians(35.0) // from 12, clockwise-ish in screen coords below
        // Screen: 0° at 3 o'clock, clockwise. Clock 5 o'clock ≈ 150° from 3? 
        // 12 = -90°, 5 = -90 + 150 = 60° in standard math from positive x
        val fiveOClock = Math.toRadians(60.0)
        val pipR = outer * 0.58f
        val pipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = colors.accent
        }
        canvas.drawCircle(
            cx + pipR * cos(fiveOClock).toFloat(),
            cy + pipR * sin(fiveOClock).toFloat(),
            sizePx * 0.028f,
            pipPaint,
        )

        val hour = cal.get(Calendar.HOUR_OF_DAY) % 12
        val minute = cal.get(Calendar.MINUTE)
        val second = cal.get(Calendar.SECOND)
        val minuteFrac = minute + second / 60f
        val hourFrac = hour + minuteFrac / 60f

        // Hands: 0° at 12 o'clock, clockwise
        val minuteAngle = (minuteFrac / 60f) * 360f
        val hourAngle = (hourFrac / 12f) * 360f

        drawHand(
            canvas = canvas,
            cx = cx,
            cy = cy,
            length = outer * 0.62f,
            width = sizePx * 0.055f,
            angleDeg = minuteAngle,
            color = colors.minuteHand,
        )
        drawHand(
            canvas = canvas,
            cx = cx,
            cy = cy,
            length = outer * 0.42f,
            width = sizePx * 0.070f,
            angleDeg = hourAngle,
            color = colors.hourHand,
        )

        // Center pivot (rounded square / soft blob)
        val pivot = sizePx * 0.035f
        val pivotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.minuteHand
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(
            RectF(cx - pivot, cy - pivot, cx + pivot, cy + pivot),
            pivot * 0.45f,
            pivot * 0.45f,
            pivotPaint,
        )

        return bitmap
    }

    private fun scallopPath(
        cx: Float,
        cy: Float,
        radius: Float,
        petals: Int,
        depth: Float,
    ): Path {
        val path = Path()
        val steps = petals * 24
        for (i in 0..steps) {
            val t = (i.toFloat() / steps) * (2.0 * PI)
            // Phase so a valley/peak sits nicely at top
            val r = radius * (1f + depth * cos(petals * t).toFloat())
            val x = cx + r * cos(t - PI / 2).toFloat()
            val y = cy + r * sin(t - PI / 2).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    private fun drawHand(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        length: Float,
        width: Float,
        angleDeg: Float,
        color: Int,
    ) {
        canvas.save()
        canvas.rotate(angleDeg, cx, cy)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }
        // Extend slightly past center for Pixel-like balance
        val back = length * 0.12f
        val rect = RectF(
            cx - width / 2f,
            cy - length,
            cx + width / 2f,
            cy + back,
        )
        canvas.drawRoundRect(rect, width / 2f, width / 2f, paint)
        canvas.restore()
    }

    private fun drawCurvedDate(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        cal: Calendar,
        color: Int,
        sizePx: Int,
    ) {
        val label = android.text.format.DateFormat.format("EEE d", cal).toString()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }

        // Arc in upper-left (roughly 10–12 o'clock region)
        val oval = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        val arc = Path()
        // from ~215° to ~255° (Android arc: 0=3 o'clock, clockwise)
        arc.addArc(oval, 218f, 48f)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = sizePx * 0.065f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            style = Paint.Style.FILL
            textAlign = Paint.Align.CENTER
        }
        val textWidth = paint.measureText(label)
        val hOffset = (arcLengthApprox(radius, 48f) - textWidth) / 2f
        canvas.drawTextOnPath(label, arc, maxOf(0f, hOffset), 0f, paint)
    }

    private fun arcLengthApprox(radius: Float, sweepDeg: Float): Float =
        (2f * PI.toFloat() * radius) * (sweepDeg / 360f)

    private fun softPastel(argb: Int): Int {
        val r = Color.red(argb)
        val g = Color.green(argb)
        val b = Color.blue(argb)
        // Blend toward light lavender-white
        fun mix(c: Int) = (c * 0.35f + 255 * 0.65f).toInt().coerceIn(0, 255)
        return Color.rgb(mix(r), mix(g), mix(b))
    }

    private fun deepTone(argb: Int, greenBias: Boolean = false): Int {
        val r = Color.red(argb)
        val g = Color.green(argb)
        val b = Color.blue(argb)
        fun dark(c: Int) = (c * 0.42f).toInt().coerceIn(0, 255)
        return if (greenBias) {
            Color.rgb(dark(r), (g * 0.55f).toInt().coerceIn(20, 255), dark(b))
        } else {
            Color.rgb(dark(r), dark(g), (b * 0.55f).toInt().coerceIn(20, 255))
        }
    }

    private fun withAlpha(argb: Int, alpha: Int): Int =
        (argb and 0x00FFFFFF) or ((alpha and 0xFF) shl 24)
}
