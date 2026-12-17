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

    private data class FaceKey(
        val sizePx: Int,
        val face: Int,
        val ring: Int,
        val accent: Int,
        val date: Int,
        val dateLabel: String,
    )

    private val faceLock = Any()
    private var faceCache: Pair<FaceKey, Bitmap>? = null

    fun invalidate() {
        trimMemory()
    }

    /** Releases the cached face; a currently rendering caller owns its separate copy. */
    fun trimMemory(): Int {
        synchronized(faceLock) {
            val bitmap = faceCache?.second
            val bytes = bitmap?.allocationByteCount ?: 0
            bitmap?.takeIf { !it.isRecycled }?.recycle()
            faceCache = null
            return bytes
        }
    }

    fun render(
        context: Context,
        sizePx: Int = 512,
        cal: Calendar = app.nimbule.data.NimbuleTime.calendar(),
    ): Bitmap {
        val istCal = app.nimbule.data.NimbuleTime.istCalendar(cal)
        val colors = resolveColors(context)
        val dateLabel = app.nimbule.data.NimbuleTime.clockDateLabel(istCal.timeInMillis)
        val key = FaceKey(
            sizePx = sizePx,
            face = colors.face,
            ring = colors.ring,
            accent = colors.accent,
            date = colors.date,
            dateLabel = dateLabel,
        )
        val face = synchronized(faceLock) {
            val hit = faceCache
            if (hit != null && hit.first == key && !hit.second.isRecycled) {
                hit.second
            } else {
                hit?.second?.takeIf { !it.isRecycled }?.recycle()
                val built = renderFace(context, sizePx, istCal, colors)
                faceCache = key to built
                built
            }
        }
        val bitmap = face.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(bitmap)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val outer = sizePx * 0.48f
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

    private fun renderFace(
        context: Context,
        sizePx: Int,
        istCal: Calendar,
        colors: ClockColors,
    ): Bitmap {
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
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = sizePx * 0.012f
            color = withAlpha(colors.ring, 70)
        }
        canvas.drawCircle(cx, cy, outer * 0.72f, ringPaint)
        drawCurvedDate(context, canvas, cx, cy, outer * 0.78f, istCal, colors.date, sizePx)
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
