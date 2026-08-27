package app.nimbule.widgets

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF

object WidgetSurfaceFactory {
    /**
     * Frosted glass pill — translucent fill + soft highlight + hairline border.
     * App widgets can't do true backdrop blur; alpha lets the wallpaper read through.
     */
    fun glassPill(
        fillArgb: Int,
        borderArgb: Int,
        width: Int,
        height: Int,
        cornerPx: Float,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillArgb
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), cornerPx, cornerPx, fill)

        // Top frost sheen
        val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x2AFFFFFF
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(
            RectF(3f, 3f, width - 3f, height * 0.40f),
            cornerPx * 0.85f,
            cornerPx * 0.85f,
            sheen,
        )

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderArgb
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        canvas.drawRoundRect(
            RectF(1.5f, 1.5f, width - 1.5f, height - 1.5f),
            cornerPx,
            cornerPx,
            border,
        )
        return bmp
    }

    fun roundedRect(color: Int, width: Int, height: Int, cornerPx: Float): Bitmap =
        glassPill(color, 0x40FFFFFF, width, height, cornerPx)
}
