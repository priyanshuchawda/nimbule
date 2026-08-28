package app.nimbule.widgets

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

object MusicArtThumb {
    /** Pre-rendered square thumb — avoids Glance squishing vector art into slivers. */
    fun square(src: Bitmap, sizePx: Int, radiusPx: Float): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val path = Path().apply {
            addRoundRect(RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()), radiusPx, radiusPx, Path.Direction.CW)
        }
        canvas.clipPath(path)
        drawCover(canvas, src, 0f, 0f, sizePx.toFloat(), sizePx.toFloat())
        return out
    }

    /**
     * HyperOS-style upright square: center-crop photo, rounded corners, hairline rim.
     * Faces stay readable — never rotated. No circular disc treatment.
     */
    fun squareGlow(
        src: Bitmap,
        sizePx: Int,
        radiusPx: Float,
        glowArgb: Int,
    ): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val inset = (sizePx * 0.03f).coerceAtLeast(2f)
        val artRect = RectF(inset, inset, sizePx - inset, sizePx - inset)
        val artRadius = radiusPx.coerceAtMost(artRect.width() * 0.18f)

        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (glowArgb and 0x00FFFFFF) or (0x55 shl 24)
            maskFilter = BlurMaskFilter(
                sizePx * 0.06f,
                BlurMaskFilter.Blur.NORMAL,
            )
        }
        canvas.drawRoundRect(
            RectF(artRect.left, artRect.top + 2f, artRect.right, artRect.bottom + 2f),
            artRadius,
            artRadius,
            shadow,
        )

        canvas.save()
        val clip = Path().apply {
            addRoundRect(artRect, artRadius, artRadius, Path.Direction.CW)
        }
        canvas.clipPath(clip)
        drawCover(canvas, src, artRect.left, artRect.top, artRect.width(), artRect.height())
        canvas.restore()

        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x88FFFFFF.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 1.8f
        }
        canvas.drawRoundRect(artRect, artRadius, artRadius, rim)

        val badgeR = sizePx * 0.11f
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = glowArgb
            style = Paint.Style.FILL
        }
        canvas.drawCircle(
            artRect.right - badgeR * 0.85f,
            artRect.bottom - badgeR * 0.85f,
            badgeR,
            badgePaint,
        )
        return out
    }

    private fun drawCover(
        canvas: Canvas,
        src: Bitmap,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
    ) {
        val scale = maxOf(width / src.width, height / src.height)
        val dw = src.width * scale
        val dh = src.height * scale
        val dx = left + (width - dw) / 2f
        val dy = top + (height - dh) / 2f
        canvas.drawBitmap(src, null, RectF(dx, dy, dx + dw, dy + dh), Paint(Paint.FILTER_BITMAP_FLAG))
    }
}
