package app.nimbule.widgets

import app.nimbule.data.AlbumArtPalette
import app.nimbule.M1Trace
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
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
    ): Bitmap = M1Trace.section("WidgetSurfaceFactory.glassCard") {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(0f, 0f, width.toFloat(), height.toFloat())

        val base = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillArgb
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, cornerPx, cornerPx, base)

        val lightFill = app.nimbule.ui.WallpaperTone.luminance(fillArgb) > 0.50f

        // Soft vertical frost — light glass stays airy, dark glass densifies at the bottom
        val frost = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                if (lightFill) {
                    intArrayOf(0x28FFFFFF, 0x14FFFFFF, 0x0A000000)
                } else {
                    intArrayOf(0x33FFFFFF, 0x12FFFFFF, 0x22000000)
                },
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(rect, cornerPx, cornerPx, frost)

        // Extra opacity behind title/body so wallpaper can't wash out glyphs
        if (textScrim) {
            val fillRgb = fillArgb and 0x00FFFFFF
            val scrimW = width * 0.72f
            val scrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, scrimW, 0f,
                    if (lightFill) {
                        intArrayOf((0x4D shl 24) or fillRgb, (0x1A shl 24) or fillRgb, 0x00000000)
                    } else {
                        intArrayOf(0x66081018, 0x33081018, 0x00000000)
                    },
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

        bmp
    }

    /**
     * Art-tinted frosted capsule — horizontal bloom from album colors (reference-style).
     */
    fun musicGlassCard(
        glassStart: Int,
        glassEnd: Int,
        borderArgb: Int,
        width: Int,
        height: Int,
        cornerPx: Float,
        vibrantArgb: Int,
    ): Bitmap {
        val w = width.coerceIn(320, 1080)
        val h = height.coerceIn(120, 400)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())

        val base = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), 0f,
                intArrayOf(
                    ((vibrantArgb and 0xFFFFFF) or (0x99 shl 24)),
                    glassStart,
                    glassEnd,
                ),
                floatArrayOf(0f, 0.35f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(rect, cornerPx, cornerPx, base)

        val frost = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(0x38FFFFFF, 0x14FFFFFF, 0x30000000),
                floatArrayOf(0f, 0.38f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(rect, cornerPx, cornerPx, frost)

        val noise = Paint().apply { isAntiAlias = false }
        val rng = Random(w * 47L + h + vibrantArgb)
        val samples = (w * h * 0.008f).toInt().coerceIn(48, 2_800)
        repeat(samples) {
            noise.color = if (rng.nextBoolean()) 0x14FFFFFF else 0x10000000
            canvas.drawPoint(rng.nextInt(w).toFloat(), rng.nextInt(h).toFloat(), noise)
        }

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderArgb
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        canvas.drawRoundRect(
            RectF(0.75f, 0.75f, w - 0.75f, h - 0.75f),
            cornerPx,
            cornerPx,
            border,
        )
        return bmp
    }

    /** HyperOS status pill — chartreuse, black ink. */
    const val HEADSET_LIME = 0xFFDFFF4F.toInt()
    const val HEADSET_LIME_INK = 0xFF15202B.toInt()

    /**
     * Stadium output chip — headphone + truncated name + optional battery that never ellipsizes.
     */
    fun outputChip(
        context: android.content.Context,
        label: String,
        fillArgb: Int,
        inkArgb: Int,
        heightPx: Int,
        maxWidthPx: Int,
        headset: Bitmap,
        trailing: String? = null,
    ): Bitmap {
        val h = heightPx.coerceIn(28, 72)
        val pad = h * 0.28f
        val icon = (h * 0.52f).toInt().coerceAtLeast(12)
        val paint = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkArgb
            textSize = h * 0.40f
            typeface = WidgetType.medium(context)
        }
        val trail = trailing?.takeIf { it.isNotBlank() }.orEmpty()
        val trailGap = if (trail.isNotEmpty()) 8f else 0f
        val trailW = if (trail.isNotEmpty()) paint.measureText(trail) else 0f
        val textMax = (maxWidthPx - pad * 2 - icon - 8f - trailGap - trailW).coerceAtLeast(24f)
        val text = android.text.TextUtils.ellipsize(
            label,
            paint,
            textMax,
            android.text.TextUtils.TruncateAt.END,
        ).toString()
        val textW = paint.measureText(text)
        val w = (pad + icon + 6f + textW + trailGap + trailW + pad).toInt()
            .coerceAtLeast(h)
            .coerceAtMost(maxWidthPx.coerceAtLeast(h))
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillArgb
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, h / 2f, h / 2f, fill)
        val iconTop = (h - icon) / 2f
        canvas.drawBitmap(
            headset,
            null,
            RectF(pad, iconTop, pad + icon, iconTop + icon),
            Paint(Paint.FILTER_BITMAP_FLAG),
        )
        val fm = paint.fontMetrics
        val baseline = h / 2f - (fm.ascent + fm.descent) / 2f
        val nameX = pad + icon + 6f
        canvas.drawText(text, nameX, baseline, paint)
        if (trail.isNotEmpty()) {
            canvas.drawText(trail, nameX + textW + trailGap, baseline, paint)
        }
        return bmp
    }

    /** Lime HyperOS headphone pill with remaining battery when known. */
    fun limeHeadsetChip(
        context: android.content.Context,
        name: String,
        batteryPercent: Int?,
        density: Float,
        heightDp: Float = 22f,
        maxWidthDp: Float = 176f,
    ): Bitmap? {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return null
        val heightPx = (heightDp * density).toInt()
        val iconPx = (heightPx * 0.52f).toInt().coerceAtLeast(12)
        val headset = WidgetIcons.tinted(
            context,
            app.nimbule.R.drawable.ic_headset,
            HEADSET_LIME_INK,
            iconPx,
        )
        return outputChip(
            context = context,
            label = trimmed,
            fillArgb = HEADSET_LIME,
            inkArgb = HEADSET_LIME_INK,
            heightPx = heightPx,
            maxWidthPx = (maxWidthDp * density).toInt(),
            headset = headset,
            trailing = batteryPercent?.takeIf { it in 0..100 }?.let { "$it%" },
        )
    }

    /** Full-bleed hero card — album art + bottom title scrim (reference square). */
    fun musicHeroCard(
        art: Bitmap?,
        palette: AlbumArtPalette.Colors,
        width: Int,
        height: Int,
        cornerPx: Float,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(0f, 0f, width.toFloat(), height.toFloat())
        val clip = Path().apply { addRoundRect(rect, cornerPx, cornerPx, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clip)

        if (art != null) {
            drawBitmapCover(canvas, art, width, height)
        } else {
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    intArrayOf(palette.glassStart, palette.glassEnd),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(rect, fill)
        }

        val topScrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, height * 0.28f,
                intArrayOf(0x55000000.toInt(), 0x00000000),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(rect, topScrim)

        val bottomScrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, height * 0.52f, 0f, height.toFloat(),
                intArrayOf(0x00000000, 0x66000000.toInt(), 0xB3000000.toInt()),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(rect, bottomScrim)

        canvas.restore()

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.border
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        canvas.drawRoundRect(
            RectF(0.75f, 0.75f, width - 0.75f, height - 0.75f),
            cornerPx,
            cornerPx,
            border,
        )
        return bmp
    }

    /**
     * Editorial poster — full-bleed upright cover, light bottom fade, room for title on the image.
     */
    fun musicPosterCard(
        art: Bitmap?,
        palette: AlbumArtPalette.Colors,
        width: Int,
        height: Int,
        cornerPx: Float,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(0f, 0f, width.toFloat(), height.toFloat())
        val clip = Path().apply { addRoundRect(rect, cornerPx, cornerPx, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clip)

        if (art != null) {
            drawBitmapCover(canvas, art, width, height)
        } else {
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    intArrayOf(palette.glassStart, palette.glassEnd),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(rect, fill)
        }

        val topFrost = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, height * 0.22f,
                intArrayOf(0x28FFFFFF, 0x00000000),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(rect, topFrost)

        // Light fade — art stays visible; title sits on the photo, not a black bar.
        val bottomFade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, height * 0.42f, 0f, height.toFloat(),
                intArrayOf(0x00000000, 0x33000000.toInt(), 0x8C000000.toInt()),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(rect, bottomFade)

        canvas.restore()

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.border
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        canvas.drawRoundRect(
            RectF(0.75f, 0.75f, width - 0.75f, height - 0.75f),
            cornerPx,
            cornerPx,
            border,
        )
        return bmp
    }

    private fun drawBitmapCover(canvas: Canvas, src: Bitmap, width: Int, height: Int) {
        val scale = maxOf(width.toFloat() / src.width, height.toFloat() / src.height)
        val dw = src.width * scale
        val dh = src.height * scale
        val left = (width - dw) / 2f
        val top = (height - dh) / 2f
        canvas.drawBitmap(src, null, RectF(left, top, left + dw, top + dh), Paint(Paint.FILTER_BITMAP_FLAG))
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

    /** Soft accent disc for type glyphs (WhatsApp / buds / calendar). */
    fun accentDisc(
        size: Int,
        fillArgb: Int,
        accentArgb: Int,
        borderArgb: Int = 0x33FFFFFF,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f
        val r = size / 2f - 1f

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillArgb
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, r, fill)

        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (accentArgb and 0x00FFFFFF) or (0x88 shl 24)
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
        }
        canvas.drawCircle(cx, cy, r - 1.5f, ring)

        val gloss = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x28FFFFFF.toInt() }
        canvas.drawCircle(cx - r * 0.2f, cy - r * 0.25f, r * 0.42f, gloss)

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderArgb
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
        }
        canvas.drawCircle(cx, cy, r - 0.5f, border)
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
