package app.nimbule.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import app.nimbule.data.BusLineGlance
import app.nimbule.data.BusPlace
import app.nimbule.data.BusPlaceGlance
import app.nimbule.data.BusPlaces
import app.nimbule.M1Trace
import app.nimbule.ui.WallpaperTone

object BusLineRenderer {
    fun chipInset(height: Int): Float = height * 0.10f

    fun chipPx(height: Int): Int =
        (height * 0.34f).toInt().coerceAtLeast(20)

    fun render(
        context: Context,
        width: Int,
        height: Int,
        glance: BusPlaceGlance,
    ): Bitmap = M1Trace.section("BusLineRenderer.render") {
        val w = width.coerceIn(220, 980)
        val h = height.coerceIn(88, 280)
        val tones = WallpaperTone.resolve(context)
        val tokens = tones.glance
        val glass = WidgetSurfaceFactory.glassCard(
            fillArgb = tokens.pill,
            borderArgb = tokens.pillBorder,
            width = w,
            height = h,
            cornerPx = h / 2f,
            textScrim = true,
        )
        val canvas = Canvas(glass)
        val inset = chipInset(h)
        val chip = chipPx(h).toFloat()
        val chipTop = (h - chip) / 2f
        val chipRect = RectF(w - inset - chip, chipTop, w - inset, chipTop + chip)
        val textRight = chipRect.left - h * 0.08f
        val pad = h * 0.20f
        val maxW = (textRight - pad).toInt().coerceAtLeast(120)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)

        val chipBmp = nextChip(chip.toInt(), tokens)
        canvas.drawBitmap(chipBmp, chipRect.left, chipRect.top, paint)

        val many = glance.lines.size >= 3
        val place = WidgetType.label(
            context,
            glance.place.title,
            sizePx = if (many) h * 0.12f else h * 0.155f,
            colorArgb = tokens.inkMuted,
            mediumWeight = false,
            maxWidthPx = maxW,
        )
        val headerY = if (many) h * 0.10f else h * 0.16f
        canvas.drawBitmap(place, pad, headerY, paint)
        drawDots(
            canvas = canvas,
            startX = pad + place.width + h * 0.07f,
            centerY = headerY + place.height / 2f,
            selected = glance.place.ordinal,
            count = BusPlace.entries.size,
            radius = (h * 0.036f).coerceIn(3.2f, 5.4f),
            ink = tones.accent,
            muted = tokens.inkMuted,
        )

        val countdown = WidgetType.label(
            context,
            glance.nextCountdownLabel,
            sizePx = if (many) h * 0.105f else h * 0.125f,
            colorArgb = tones.accent,
            mediumWeight = true,
            maxWidthPx = (maxW * 0.48f).toInt().coerceAtLeast(44),
        )
        val countdownX = textRight - countdown.width
        val dotsEnd = pad + place.width + h * 0.07f +
            (BusPlace.entries.size - 1) * (h * 0.036f).coerceIn(3.2f, 5.4f) * 3.2f
        if (countdownX > dotsEnd + h * 0.08f) {
            canvas.drawBitmap(countdown, countdownX, headerY + (place.height - countdown.height) / 2f, paint)
        }

        if (glance.lines.size == 1) {
            drawSingle(context, canvas, glance.lines.first(), pad, headerY + place.height + 2f, maxW, h, tokens, paint)
        } else {
            var y = headerY + place.height + if (many) 1f else 4f
            for (line in glance.lines) {
                y += drawRouteRow(
                    context, canvas, line, pad, y, maxW, h, tokens, paint,
                    textPx = if (many) h * 0.145f else h * 0.195f,
                    badgePx = if (many) h * 0.12f else h * 0.145f,
                ) + if (many) 1f else 3f
            }
        }
        glass
    }

    fun nextChip(sizePx: Int, tokens: WallpaperTone.GlanceTokens): Bitmap {
        val size = sizePx.coerceAtLeast(16)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
        canvas.drawRoundRect(
            rect,
            size * 0.34f,
            size * 0.34f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tokens.chip },
        )
        drawChevron(
            canvas = canvas,
            cx = size * 0.54f,
            cy = size * 0.50f,
            size = size * 0.52f,
            color = tokens.onChip,
        )
        return bmp
    }

    private fun drawSingle(
        context: Context,
        canvas: Canvas,
        line: BusLineGlance,
        pad: Float,
        top: Float,
        maxW: Int,
        h: Int,
        tokens: WallpaperTone.GlanceTokens,
        paint: Paint,
    ) {
        val badge = lineBadge(context, line.line, h * 0.16f, tokens)
        val time = WidgetType.label(
            context,
            if (line.doneToday) "done" else line.nextLabel,
            sizePx = h * 0.30f,
            colorArgb = tokens.ink,
            mediumWeight = true,
            maxWidthPx = (maxW - badge.width - 10).coerceAtLeast(60),
        )
        val rowY = top + 2f
        canvas.drawBitmap(badge, pad, rowY + (time.height - badge.height) / 2f, paint)
        canvas.drawBitmap(time, pad + badge.width + h * 0.06f, rowY, paint)
        val sub = WidgetType.label(
            context,
            when {
                line.doneToday -> "first ${line.nextLabel} · ${line.widgetDestination}"
                line.thenLabel != null -> "then ${line.thenLabel} · ${line.widgetDestination}"
                else -> line.widgetDestination
            },
            sizePx = h * 0.145f,
            colorArgb = tokens.inkMuted,
            mediumWeight = false,
            maxWidthPx = maxW,
        )
        canvas.drawBitmap(sub, pad, rowY + time.height + 1f, paint)
    }

    private fun drawRouteRow(
        context: Context,
        canvas: Canvas,
        line: BusLineGlance,
        pad: Float,
        top: Float,
        maxW: Int,
        h: Int,
        tokens: WallpaperTone.GlanceTokens,
        paint: Paint,
        textPx: Float = h * 0.195f,
        badgePx: Float = h * 0.145f,
    ): Float {
        val badge = lineBadge(context, line.line, badgePx, tokens)
        val body = WidgetType.label(
            context,
            if (line.doneToday) "first ${line.nextLabel}" else "${line.nextLabel}  ${line.widgetDestination}",
            sizePx = textPx,
            colorArgb = tokens.ink,
            mediumWeight = true,
            maxWidthPx = (maxW - badge.width - 10).coerceAtLeast(80),
        )
        canvas.drawBitmap(badge, pad, top + (body.height - badge.height) / 2f, paint)
        canvas.drawBitmap(body, pad + badge.width + h * 0.055f, top, paint)
        return maxOf(badge.height, body.height).toFloat()
    }

    private fun lineBadge(
        context: Context,
        line: String,
        textPx: Float,
        tokens: WallpaperTone.GlanceTokens,
    ): Bitmap {
        val label = WidgetType.label(
            context,
            BusPlaces.displayLine(line),
            sizePx = textPx,
            colorArgb = tokens.onChip,
            mediumWeight = true,
            maxWidthPx = 120,
        )
        val padX = textPx * 0.42f
        val padY = textPx * 0.18f
        val w = (label.width + padX * 2).toInt().coerceAtLeast(1)
        val h = (label.height + padY * 2).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawRoundRect(
            RectF(0f, 0f, w.toFloat(), h.toFloat()),
            h / 2f,
            h / 2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tokens.chip },
        )
        canvas.drawBitmap(label, padX, padY, Paint(Paint.FILTER_BITMAP_FLAG))
        return bmp
    }

    private fun drawDots(
        canvas: Canvas,
        startX: Float,
        centerY: Float,
        selected: Int,
        count: Int,
        radius: Float,
        ink: Int,
        muted: Int,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val step = radius * 3.2f
        for (i in 0 until count) {
            paint.color = if (i == selected) ink else muted
            paint.alpha = if (i == selected) 255 else 100
            val r = if (i == selected) radius * 1.2f else radius
            canvas.drawCircle(startX + i * step, centerY, r, paint)
        }
    }

    private fun drawChevron(canvas: Canvas, cx: Float, cy: Float, size: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = (size * 0.14f).coerceIn(1.4f, 3.6f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val half = size * 0.36f
        val path = Path()
        path.moveTo(cx - half * 0.28f, cy - half)
        path.lineTo(cx + half * 0.42f, cy)
        path.lineTo(cx - half * 0.28f, cy + half)
        canvas.drawPath(path, paint)
    }
}
