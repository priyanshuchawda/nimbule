package app.nimbule.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import app.nimbule.data.LatestPhotoCopy

object PolaroidRenderer {
    fun render(
        context: Context,
        photo: Bitmap?,
        dateStamp: String,
        sizePx: Int,
    ): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.TRANSPARENT)

        val pad = sizePx * 0.10f
        val card = RectF(pad, pad * 0.7f, sizePx - pad, sizePx - pad * 0.55f)
        canvas.save()
        canvas.rotate(-5.5f, sizePx / 2f, sizePx / 2f)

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

        val inset = sizePx * 0.055f
        val photoRect = RectF(
            card.left + inset,
            card.top + inset,
            card.right - inset,
            card.bottom - sizePx * 0.16f,
        )
        val dest = Rect(
            photoRect.left.toInt(),
            photoRect.top.toInt(),
            photoRect.right.toInt(),
            photoRect.bottom.toInt(),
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
            canvas.drawRoundRect(photoRect, 6f, 6f, empty)
        }

        val stamp = if (photo != null) dateStamp else LatestPhotoCopy.emptyLabel()
        val label = WidgetType.label(
            context = context,
            text = stamp,
            sizePx = sizePx * 0.055f,
            colorArgb = 0xFF5A534C.toInt(),
            mediumWeight = true,
            maxWidthPx = dest.width().coerceAtLeast(8),
        )
        canvas.drawBitmap(
            label,
            card.centerX() - label.width / 2f,
            photoRect.bottom + sizePx * 0.025f,
            null,
        )
        if (!label.isRecycled) label.recycle()
        canvas.restore()
        return out
    }

    private fun squareCrop(photo: Bitmap): Rect {
        val side = minOf(photo.width, photo.height)
        val left = (photo.width - side) / 2
        val top = (photo.height - side) / 2
        return Rect(left, top, left + side, top + side)
    }
}
