package app.nimbule.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF

object LockLineRenderer {
    fun render(
        context: Context,
        line: String,
        width: Int,
        height: Int,
        fillArgb: Int,
        inkArgb: Int,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT)
        val rect = RectF(0f, 0f, width.toFloat(), height.toFloat())
        val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillArgb
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, height / 2f, height / 2f, glass)
        val label = WidgetType.label(
            context = context,
            text = line,
            sizePx = height * 0.38f,
            colorArgb = inkArgb,
            mediumWeight = true,
            maxWidthPx = (width * 0.88f).toInt(),
        )
        canvas.drawBitmap(
            label,
            (width - label.width) / 2f,
            (height - label.height) / 2f,
            null,
        )
        return bitmap
    }
}
