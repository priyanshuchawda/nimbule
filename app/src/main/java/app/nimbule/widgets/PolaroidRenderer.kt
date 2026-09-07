package app.nimbule.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import app.nimbule.data.LatestPhotoCopy
import kotlin.math.cos
import kotlin.math.sin

object PolaroidRenderer {
    private const val TILT = -5.5f

    fun whiteHit(sizePx: Int): RectF {
        val layout = layout(sizePx)
        val band = RectF(
            layout.card.left,
            layout.photo.bottom + sizePx * 0.012f,
            layout.card.right,
            layout.card.bottom,
        )
        val mid = sizePx / 2f
        val rad = Math.toRadians(TILT.toDouble())
        fun rot(x: Float, y: Float): Pair<Float, Float> {
            val dx = x - mid
            val dy = y - mid
            return mid + (dx * cos(rad) - dy * sin(rad)).toFloat() to
                mid + (dx * sin(rad) + dy * cos(rad)).toFloat()
        }
        val pts = listOf(
            rot(band.left, band.top),
            rot(band.right, band.top),
            rot(band.left, band.bottom),
            rot(band.right, band.bottom),
        )
        return RectF(
            pts.minOf { it.first },
            pts.minOf { it.second },
            pts.maxOf { it.first },
            pts.maxOf { it.second },
        )
    }

    fun render(
        context: Context,
        photo: Bitmap?,
        dateStamp: String,
        sizePx: Int,
    ): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.TRANSPARENT)

        val layout = layout(sizePx)
        val card = layout.card
        canvas.save()
        canvas.rotate(TILT, sizePx / 2f, sizePx / 2f)

        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x33000000
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(
            RectF(card.left + 6f, card.top + 10f, card.right + 6f, card.bottom + 10f),
            10f,
            10f,
            shadow,
        )

        val paper = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF4EFE6.toInt()
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(card, 10f, 10f, paper)

        val dest = Rect(
            layout.photo.left.toInt(),
            layout.photo.top.toInt(),
            layout.photo.right.toInt(),
            layout.photo.bottom.toInt(),
        )
        if (photo != null) {
            canvas.drawBitmap(
                photo,
                squareCrop(photo),
                dest,
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
            )
        } else {
            val empty = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFE4DDD2.toInt()
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(layout.photo, 6f, 6f, empty)
        }

        val stamp = if (photo != null) dateStamp else LatestPhotoCopy.emptyLabel()
        val label = WidgetType.label(
            context = context,
            text = stamp,
            sizePx = sizePx * 0.055f,
            colorArgb = 0xFF5A534C.toInt(),
            mediumWeight = true,
            maxWidthPx = (dest.width() - (layout.pipR * 2.8f).toInt()).coerceAtLeast(8),
        )
        canvas.drawBitmap(
            label,
            card.centerX() - label.width / 2f,
            layout.photo.bottom + sizePx * 0.025f,
            null,
        )
        if (!label.isRecycled) label.recycle()
        drawShufflePip(canvas, layout)
        canvas.restore()
        return out
    }

    private data class Layout(
        val card: RectF,
        val photo: RectF,
        val pipCx: Float,
        val pipCy: Float,
        val pipR: Float,
    )

    private fun layout(sizePx: Int): Layout {
        val pad = sizePx * 0.10f
        val card = RectF(pad, pad * 0.7f, sizePx - pad, sizePx - pad * 0.55f)
        val inset = sizePx * 0.055f
        val photo = RectF(
            card.left + inset,
            card.top + inset,
            card.right - inset,
            card.bottom - sizePx * 0.16f,
        )
        val pipR = sizePx * 0.036f
        val pipCx = card.right - inset * 0.55f - pipR
        val pipCy = photo.bottom + (card.bottom - photo.bottom) / 2f
        return Layout(card, photo, pipCx, pipCy, pipR)
    }

    private fun drawShufflePip(canvas: Canvas, layout: Layout) {
        val cx = layout.pipCx
        val cy = layout.pipCy
        val r = layout.pipR
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE8E0D4.toInt()
            style = Paint.Style.FILL
        }
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF5A534C.toInt()
            style = Paint.Style.STROKE
            strokeWidth = r * 0.12f
        }
        canvas.drawCircle(cx, cy, r, fill)
        canvas.drawCircle(cx, cy, r, ring)
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF5A534C.toInt()
            style = Paint.Style.STROKE
            strokeWidth = r * 0.16f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val arc = r * 0.42f
        canvas.drawArc(cx - arc, cy - arc, cx + arc, cy + arc, -40f, 140f, false, ink)
        canvas.drawArc(cx - arc, cy - arc, cx + arc, cy + arc, 140f, 140f, false, ink)
        val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF5A534C.toInt()
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx + arc * 0.72f, cy - arc * 0.55f, r * 0.13f, tick)
        canvas.drawCircle(cx - arc * 0.72f, cy + arc * 0.55f, r * 0.13f, tick)
    }

    private fun squareCrop(photo: Bitmap): Rect {
        val side = minOf(photo.width, photo.height)
        val left = (photo.width - side) / 2
        val top = (photo.height - side) / 2
        return Rect(left, top, left + side, top + side)
    }
}
