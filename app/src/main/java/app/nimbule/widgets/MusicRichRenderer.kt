package app.nimbule.widgets

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import app.nimbule.data.AlbumArtPalette
import kotlin.math.cos
import kotlin.math.sin

object MusicRichRenderer {
    fun background(
        art: Bitmap?,
        palette: AlbumArtPalette.Colors,
        width: Int,
        height: Int,
        cornerPx: Float,
    ): Bitmap {
        val bmp = WidgetSurfaceFactory.musicPosterCard(art, palette, width, height, cornerPx)
        val canvas = Canvas(bmp)
        val rect = RectF(0f, 0f, width.toFloat(), height.toFloat())
        val scrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                width.toFloat(),
                height.toFloat(),
                intArrayOf(0x6B07110F, 0x3B07110F, 0x6A07110F),
                floatArrayOf(0f, 0.54f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(rect, cornerPx, cornerPx, scrim)
        val topShade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                0f,
                height * 0.52f,
                intArrayOf(0x66000000, 0x00000000),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(rect, cornerPx, cornerPx, topShade)
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x55FFFFFF
            style = Paint.Style.STROKE
            strokeWidth = 1.4f
        }
        canvas.drawRoundRect(RectF(0.75f, 0.75f, width - 0.75f, height - 0.75f), cornerPx, cornerPx, border)
        return bmp
    }

    fun badge(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val center = size / 2f
        val radius = size * 0.43f
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF4EFAF.toInt() }
        canvas.drawCircle(center, center, radius, fill)
        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xB6384032.toInt()
            style = Paint.Style.STROKE
            strokeWidth = size * 0.075f
        }
        canvas.drawCircle(center, center, radius * 0.58f, rim)
        val note = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF5E6841.toInt()
            style = Paint.Style.STROKE
            strokeWidth = size * 0.085f
            strokeCap = Paint.Cap.ROUND
        }
        val stemX = center + size * 0.10f
        canvas.drawLine(stemX, center - size * 0.17f, stemX, center + size * 0.12f, note)
        canvas.drawLine(stemX, center - size * 0.17f, center - size * 0.02f, center - size * 0.23f, note)
        canvas.drawCircle(center - size * 0.02f, center + size * 0.15f, size * 0.10f, note)
        return bmp
    }

    fun pauseButton(icon: Bitmap, width: Int, height: Int, radius: Float): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF6F0B4.toInt() }
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), radius, radius, fill)
        val left = (width - icon.width) / 2f
        val top = (height - icon.height) / 2f
        canvas.drawBitmap(icon, left, top, Paint(Paint.FILTER_BITMAP_FLAG))
        return bmp
    }

    fun withPauseButton(base: Bitmap, button: Bitmap, top: Int, end: Int): Bitmap {
        val canvas = Canvas(base)
        val left = (base.width - button.width - end).coerceAtLeast(0)
        canvas.drawBitmap(button, left.toFloat(), top.toFloat(), Paint(Paint.FILTER_BITMAP_FLAG))
        return base
    }

    fun sideThumb(art: Bitmap?, width: Int, height: Int): Bitmap? {
        if (art == null) return null
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val radius = width * 0.42f
        val path = Path().apply {
            addRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), radius, radius, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(path)
        val scale = maxOf(width.toFloat() / art.width, height.toFloat() / art.height)
        val drawWidth = art.width * scale
        val drawHeight = art.height * scale
        canvas.drawBitmap(
            art,
            null,
            RectF((width - drawWidth) / 2f, (height - drawHeight) / 2f, (width + drawWidth) / 2f, (height + drawHeight) / 2f),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
        )
        canvas.drawRect(
            0f,
            0f,
            width.toFloat(),
            height.toFloat(),
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66000000 },
        )
        canvas.restore()
        return bmp
    }

    fun waveform(width: Int, height: Int, playing: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF2F4E9.toInt()
            style = Paint.Style.STROKE
            strokeWidth = (height * 0.105f).coerceAtLeast(1.8f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val path = Path()
        val points = 28
        // The reference waveform is decorative; keep it deterministic so it does
        // not force periodic widget redraws just to animate a static control.
        val phase = if (playing) 0.0 else 0.7
        for (i in 0 until points) {
            val x = width * i / (points - 1f)
            val wave = 0.28 + 0.72 * (0.5 + 0.5 * sin(i * 1.23 + phase))
            val envelope = 0.42 + 0.58 * (0.5 + 0.5 * cos(i * 0.46))
            val y = (height * 0.51f - height * 0.38f * (wave * envelope)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        canvas.drawPath(path, line)
        val progress = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF2F4E9.toInt()
            strokeWidth = (height * 0.12f).coerceAtLeast(2f)
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(width * 0.98f, height * 0.12f, width * 0.98f, height * 0.88f, progress)
        return bmp
    }
}
