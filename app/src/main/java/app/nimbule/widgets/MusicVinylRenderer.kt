package app.nimbule.widgets

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import app.nimbule.data.AlbumArtPalette
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Baked “stage” visuals — widgets cannot spin at 60fps, so we redraw a rotated
 * vinyl + living waveform on each music tick (~2s while playing).
 */
object MusicVinylRenderer {

    fun spinDegrees(playing: Boolean, nowMs: Long = System.currentTimeMillis()): Float =
        if (playing) ((nowMs / 70L) % 360L).toFloat() else 12f

    fun stage(
        art: Bitmap?,
        palette: AlbumArtPalette.Colors,
        width: Int,
        height: Int,
        cornerPx: Float,
        playing: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(0f, 0f, width.toFloat(), height.toFloat())
        val clip = Path().apply { addRoundRect(rect, cornerPx, cornerPx, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clip)

        canvas.drawColor(0xFF0A0B10.toInt())

        val glow = palette.vibrant
        val cx = width * 0.50f
        val cy = height * 0.42f
        val discR = min(width, height) * 0.36f

        val bloom = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, discR * 1.85f,
                intArrayOf(
                    (glow and 0x00FFFFFF) or (0x66 shl 24),
                    (glow and 0x00FFFFFF) or (0x22 shl 24),
                    0x00000000,
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, discR * 1.85f, bloom)

        val angle = spinDegrees(playing, nowMs)
        canvas.save()
        canvas.rotate(angle, cx, cy)
        drawGrooves(canvas, cx, cy, discR, glow)
        canvas.restore()
        drawCover(canvas, art, cx, cy, discR * 0.78f)

        drawWaveform(
            canvas = canvas,
            left = width * 0.08f,
            baseline = height * 0.86f,
            barWidth = width * 0.84f,
            maxH = height * 0.08f,
            color = glow,
            playing = playing,
            nowMs = nowMs,
        )

        val frost = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, height * 0.28f,
                intArrayOf(0x33FFFFFF, 0x00000000),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(rect, frost)

        canvas.restore()

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x44FFFFFF
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
        }
        canvas.drawRoundRect(
            RectF(0.8f, 0.8f, width - 0.8f, height - 0.8f),
            cornerPx,
            cornerPx,
            border,
        )
        return bmp
    }

    /** Circular vinyl thumb for the capsule — glow ring + grooves + label art. */
    fun discThumb(
        art: Bitmap?,
        sizePx: Int,
        glowArgb: Int,
        playing: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val r = sizePx / 2f - 1f
        val bloom = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, r,
                intArrayOf(
                    (glowArgb and 0x00FFFFFF) or (0x55 shl 24),
                    0x00000000,
                ),
                floatArrayOf(0.72f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, r, bloom)
        canvas.save()
        canvas.rotate(spinDegrees(playing, nowMs), cx, cy)
        drawGrooves(canvas, cx, cy, r * 0.92f, glowArgb)
        canvas.restore()
        drawCover(canvas, art, cx, cy, r * 0.70f)
        return out
    }

    private fun drawGrooves(canvas: Canvas, cx: Float, cy: Float, r: Float, glow: Int) {
        val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, r,
                intArrayOf(0xFF1A1A1E.toInt(), 0xFF0B0B0D.toInt(), 0xFF16161A.toInt()),
                floatArrayOf(0f, 0.72f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, r, disc)

        val groove = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x22FFFFFF
            style = Paint.Style.STROKE
            strokeWidth = 1.1f
        }
        var g = r * 0.96f
        val inner = r * 0.74f
        while (g > inner) {
            canvas.drawCircle(cx, cy, g, groove)
            g -= r * 0.045f
        }

        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (glow and 0x00FFFFFF) or (0xAA shl 24)
            style = Paint.Style.STROKE
            strokeWidth = r * 0.04f
        }
        canvas.drawCircle(cx, cy, r * 0.97f, ring)

        val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - r, cy - r, cx + r * 0.2f, cy,
                intArrayOf(0x33FFFFFF, 0x00000000),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
            style = Paint.Style.STROKE
            strokeWidth = r * 0.16f
        }
        canvas.drawArc(
            RectF(cx - r * 0.82f, cy - r * 0.82f, cx + r * 0.82f, cy + r * 0.82f),
            200f,
            70f,
            false,
            sheen,
        )
    }

    /** Upright center-crop circle — same photo the system player shows, not a spinning diamond. */
    private fun drawCover(canvas: Canvas, art: Bitmap?, cx: Float, cy: Float, r: Float) {
        if (art == null) {
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2A2438.toInt() }
            canvas.drawCircle(cx, cy, r, fill)
            return
        }
        val layer = canvas.saveLayer(cx - r, cy - r, cx + r, cy + r, null)
        val cover = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val scale = maxOf((r * 2) / art.width, (r * 2) / art.height)
        val dw = art.width * scale
        val dh = art.height * scale
        canvas.drawBitmap(
            art,
            null,
            RectF(cx - dw / 2f, cy - dh / 2f, cx + dw / 2f, cy + dh / 2f),
            cover,
        )
        val punch = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        canvas.drawCircle(cx, cy, r, punch)
        canvas.restoreToCount(layer)

        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x66FFFFFF
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawCircle(cx, cy, r - 1f, rim)
    }

    private fun drawWaveform(
        canvas: Canvas,
        left: Float,
        baseline: Float,
        barWidth: Float,
        maxH: Float,
        color: Int,
        playing: Boolean,
        nowMs: Long,
    ) {
        val n = 22
        val gap = barWidth / n
        val w = gap * 0.45f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = (color and 0x00FFFFFF) or (0xCC shl 24)
        }
        val t = nowMs / 280.0
        for (i in 0 until n) {
            val phase = i * 0.55 + t
            val live = if (playing) {
                0.28 + 0.72 * (0.5 + 0.5 * sin(phase)) * (0.55 + 0.45 * cos(phase * 0.37))
            } else {
                0.18 + 0.12 * sin(i * 0.8)
            }
            val h = (maxH * live).toFloat().coerceAtLeast(2f)
            val x = left + i * gap + (gap - w) / 2f
            canvas.drawRoundRect(RectF(x, baseline - h, x + w, baseline), 2f, 2f, paint)
        }
    }
}
