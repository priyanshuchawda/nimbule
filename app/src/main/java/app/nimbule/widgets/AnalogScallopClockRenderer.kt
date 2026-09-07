package app.nimbule.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pixel-like Material You analog scallop clock, rendered to a bitmap for Glance.
 */
object AnalogScallopClockRenderer {

    data class HandAngles(val hourDeg: Float, val minuteDeg: Float)

    /** 0° at 12 o'clock, clockwise. */
    fun handAngles(hour24: Int, minute: Int, second: Int = 0): HandAngles {
        val minuteFrac = minute + second / 60f
        val hourFrac = (hour24 % 12) + minuteFrac / 60f
        return HandAngles(
            hourDeg = (hourFrac / 12f) * 360f,
            minuteDeg = (minuteFrac / 60f) * 360f,
        )
    }

    data class ClockColors(
        val face: Int,
        val ring: Int,
        val hourHand: Int,
        val minuteHand: Int,
        val accent: Int,
        val date: Int,
    )

    fun resolveColors(context: Context): ClockColors {
        val tones = app.nimbule.ui.WallpaperTone.resolve(context)
        return ClockColors(
            face = tones.clockFace,
            ring = tones.clockRing,
            hourHand = tones.clockHandAlt,
            minuteHand = tones.clockHand,
            accent = tones.accent,
            date = tones.onClock,
        )
    }

    fun render(
        context: Context,
        sizePx: Int = 512,
        cal: Calendar = app.nimbule.data.NimbuleTime.calendar(),
    ): Bitmap {
        // Callers may provide a device-zone calendar; the widget is always an IST clock.
        val istCal = app.nimbule.data.NimbuleTime.istCalendar(cal)
        val colors = resolveColors(context)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT)

        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val outer = sizePx * 0.48f

        val scallop = scallopPath(cx, cy, outer, petals = 12, depth = 0.11f)
        val facePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = colors.face
        }
        canvas.drawPath(scallop, facePaint)

        val ringStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = sizePx * 0.010f
            color = colors.ring
        }
        canvas.drawPath(scallop, ringStroke)

        // Subtle inner shade ring
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = sizePx * 0.012f
            color = withAlpha(colors.ring, 70)
        }
        canvas.drawCircle(cx, cy, outer * 0.72f, ringPaint)

        drawCurvedDate(context, canvas, cx, cy, outer * 0.78f, istCal, colors.date, sizePx)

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

        val angles = handAngles(
            hour24 = istCal.get(Calendar.HOUR_OF_DAY),
            minute = istCal.get(Calendar.MINUTE),
            second = istCal.get(Calendar.SECOND),
        )

        drawHand(
            canvas = canvas,
            cx = cx,
            cy = cy,
            length = outer * 0.62f,
            width = sizePx * 0.055f,
            angleDeg = angles.minuteDeg,
            color = colors.minuteHand,
        )
        drawHand(
            canvas = canvas,
            cx = cx,
            cy = cy,
            length = outer * 0.42f,
            width = sizePx * 0.070f,
            angleDeg = angles.hourDeg,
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
        context: Context,
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        cal: Calendar,
        color: Int,
        sizePx: Int,
    ) {
        val label = app.nimbule.data.NimbuleTime.clockDateLabel(cal.timeInMillis)

        // Pixel clock sits the date on the upper-right inner rim (12 → 2 o'clock).
        val oval = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        val arc = Path()
        val sweep = 58f
        arc.addArc(oval, 278f, sweep)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = sizePx * 0.078f
            typeface = WidgetType.medium(context)
            letterSpacing = 0.01f
            style = Paint.Style.FILL
            textAlign = Paint.Align.CENTER
            isSubpixelText = true
            isLinearText = true
        }
        val textWidth = paint.measureText(label)
        val hOffset = (arcLengthApprox(radius, sweep) - textWidth) / 2f
        val vOffset = sizePx * 0.012f
        canvas.drawTextOnPath(label, arc, maxOf(0f, hOffset), vOffset, paint)
    }

    private fun arcLengthApprox(radius: Float, sweepDeg: Float): Float =
        (2f * PI.toFloat() * radius) * (sweepDeg / 360f)

    private fun withAlpha(argb: Int, alpha: Int): Int =
        (argb and 0x00FFFFFF) or ((alpha and 0xFF) shl 24)
}
