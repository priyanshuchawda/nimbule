package app.nimbule.widgets

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF

object WidgetSurfaceFactory {
    fun roundedRect(color: Int, width: Int, height: Int, cornerPx: Float): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), cornerPx, cornerPx, paint)
        // Soft inner top highlight
        val hi = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = 0x33FFFFFF
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(
            RectF(2f, 2f, width - 2f, height * 0.45f),
            cornerPx * 0.9f,
            cornerPx * 0.9f,
            hi,
        )
        return bmp
    }

    /** Album-art tinted banner background (rich media vibe). */
    fun artTintedBanner(art: Bitmap?, fallbackColor: Int, width: Int, height: Int, cornerPx: Float): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val clip = android.graphics.Path().apply {
            addRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), cornerPx, cornerPx, android.graphics.Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clip)
        if (art != null) {
            val scale = maxOf(width.toFloat() / art.width, height.toFloat() / art.height)
            val dw = art.width * scale
            val dh = art.height * scale
            val left = (width - dw) / 2f
            val top = (height - dh) / 2f
            canvas.drawBitmap(art, null, RectF(left, top, left + dw, top + dh), Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.drawColor(0x99000000.toInt()) // dark scrim for white text readability
        } else {
            canvas.drawColor(fallbackColor)
        }
        canvas.restore()
        return bmp
    }
}
