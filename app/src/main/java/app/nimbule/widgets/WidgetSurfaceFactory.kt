package app.nimbule.widgets

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import kotlin.random.Random

object WidgetSurfaceFactory {
    /**
     * Frosted glass card: denser fill, left text scrim, vertical sheen,
     * 1–2% noise, hairline border. App widgets cannot backdrop-blur.
     */
    fun glassCard(
        fillArgb: Int,
        borderArgb: Int,
        width: Int,
        height: Int,
        cornerPx: Float,
        textScrim: Boolean = true,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(0f, 0f, width.toFloat(), height.toFloat())

        val base = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillArgb
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, cornerPx, cornerPx, base)

        // Soft vertical frost (brighter top → denser bottom)
        val frost = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                intArrayOf(0x33FFFFFF, 0x12FFFFFF, 0x22000000),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(rect, cornerPx, cornerPx, frost)

        // Extra opacity behind title/body so wallpaper can't wash out glyphs
        if (textScrim) {
            val scrimW = width * 0.72f
            val scrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, scrimW, 0f,
                    intArrayOf(0x660A0614, 0x330A0614, 0x00000000),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(rect, cornerPx, cornerPx, scrim)
        }

        // Barely-there glass noise (seeded so frames don't shimmer)
        val noise = Paint().apply { isAntiAlias = false }
        val rng = Random(width * 31L + height)
        val samples = (width * height * 0.012f).toInt().coerceIn(80, 4_000)
        repeat(samples) {
            val x = rng.nextInt(width)
            val y = rng.nextInt(height)
            val a = if (rng.nextBoolean()) 0x14FFFFFF else 0x10000000
            noise.color = a
            canvas.drawPoint(x.toFloat(), y.toFloat(), noise)
        }

        // Specular highlight strip
        val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x28FFFFFF
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(
            RectF(2f, 2f, width - 2f, height * 0.34f),
            cornerPx * 0.9f,
            cornerPx * 0.9f,
            sheen,
        )

        // Hairline border ~15–20% white
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderArgb
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        canvas.drawRoundRect(
            RectF(0.75f, 0.75f, width - 0.75f, height - 0.75f),
            cornerPx,
            cornerPx,
            border,
        )

        // Soft outer shadow baked in (very subtle)
        // drawn inside as bottom edge darken
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, height * 0.78f, 0f, height.toFloat(),
                intArrayOf(0x00000000, 0x28000000),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(rect, cornerPx, cornerPx, shadow)

        return bmp
    }

    /** Small weather glass disc — not a loud scallop. */
    fun weatherGlassDisc(
        size: Int,
        fillArgb: Int,
        borderArgb: Int,
        accentArgb: Int,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f
        val r = size / 2f - 1.5f

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillArgb
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, r, fill)

        val gloss = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x33FFFFFF
        }
        canvas.drawCircle(cx - r * 0.18f, cy - r * 0.22f, r * 0.55f, gloss)

        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderArgb
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        canvas.drawCircle(cx, cy, r - 0.75f, ring)

        // Tiny accent tick so it still feels “alive”
        val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentArgb and 0x00FFFFFF or 0x55000000
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawArc(
            RectF(cx - r + 4f, cy - r + 4f, cx + r - 4f, cy + r - 4f),
            -40f,
            55f,
            false,
            tick,
        )
        return bmp
    }

    @Deprecated("Use glassCard", ReplaceWith("glassCard(fillArgb, borderArgb, width, height, cornerPx)"))
    fun glassPill(
        fillArgb: Int,
        borderArgb: Int,
        width: Int,
        height: Int,
        cornerPx: Float,
    ): Bitmap = glassCard(fillArgb, borderArgb, width, height, cornerPx)

    fun roundedRect(color: Int, width: Int, height: Int, cornerPx: Float): Bitmap =
        glassCard(color, 0x33FFFFFF, width, height, cornerPx)
}
