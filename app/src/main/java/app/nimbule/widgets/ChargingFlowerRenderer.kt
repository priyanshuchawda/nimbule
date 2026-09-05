package app.nimbule.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import app.nimbule.data.BatteryFlower
import app.nimbule.data.BatteryFlowerModel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object ChargingFlowerRenderer {
    fun render(
        context: Context,
        model: BatteryFlowerModel,
        sizePx: Int,
        faceArgb: Int,
        ringArgb: Int,
        fillArgb: Int,
        inkArgb: Int,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT)

        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val outer = sizePx * 0.46f
        val filled = BatteryFlower.petalsFilled(model.phonePercent)

        val dim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = faceArgb
        }
        canvas.drawPath(scallopPath(cx, cy, outer, BatteryFlower.PETALS, 0.13f), dim)

        if (filled > 0) {
            val live = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = fillArgb
            }
            canvas.save()
            canvas.clipPath(fillSweep(cx, cy, outer * 1.15f, filled, BatteryFlower.PETALS))
            canvas.drawPath(scallopPath(cx, cy, outer, BatteryFlower.PETALS, 0.13f), live)
            canvas.restore()
        }

        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = sizePx * 0.012f
            color = ringArgb
        }
        canvas.drawPath(scallopPath(cx, cy, outer, BatteryFlower.PETALS, 0.13f), ring)

        val pct = WidgetType.label(
            context = context,
            text = BatteryFlower.phoneLabel(model),
            sizePx = sizePx * 0.16f,
            colorArgb = inkArgb,
            mediumWeight = true,
            maxWidthPx = (sizePx * 0.55f).toInt(),
        )
        canvas.drawBitmap(pct, cx - pct.width / 2f, cy - pct.height * 0.72f, null)

        val sub = WidgetType.label(
            context = context,
            text = BatteryFlower.statusLine(model),
            sizePx = sizePx * 0.055f,
            colorArgb = inkArgb,
            mediumWeight = false,
            maxWidthPx = (sizePx * 0.62f).toInt(),
        )
        canvas.drawBitmap(sub, cx - sub.width / 2f, cy + sizePx * 0.06f, null)
        return bitmap
    }

    private fun fillSweep(cx: Float, cy: Float, radius: Float, filled: Int, total: Int): Path {
        val path = Path()
        val sweep = 360f * (filled / total.toFloat())
        // Start at 6 o'clock and grow clockwise so the flower "fills up".
        path.moveTo(cx, cy)
        val start = 90f
        val steps = (filled * 16).coerceAtLeast(8)
        for (i in 0..steps) {
            val deg = start + sweep * (i / steps.toFloat())
            val rad = Math.toRadians(deg.toDouble())
            path.lineTo(cx + radius * cos(rad).toFloat(), cy + radius * sin(rad).toFloat())
        }
        path.close()
        return path
    }

    private fun scallopPath(cx: Float, cy: Float, radius: Float, petals: Int, depth: Float): Path {
        val path = Path()
        val steps = petals * 24
        for (i in 0..steps) {
            val t = (i.toFloat() / steps) * (2.0 * PI)
            val r = radius * (1f + depth * cos(petals * t).toFloat())
            val x = cx + r * cos(t - PI / 2).toFloat()
            val y = cy + r * sin(t - PI / 2).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }
}
