package app.nimbule.widgets

import android.content.Context
import android.content.ComponentName
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.drawable.toBitmap
import app.nimbule.data.CalendarRepository
import app.nimbule.data.CalendarReader
import app.nimbule.data.GlanceSourceState
import app.nimbule.data.NotificationSnapshotStatus
import app.nimbule.notifications.NotificationListenerRuntime
import app.nimbule.data.canClaimCaughtUp
import app.nimbule.data.notificationGlanceState
import app.nimbule.data.resolveGlanceSourceState
import app.nimbule.data.GlancePageAssembler
import app.nimbule.data.GlancePageKind
import app.nimbule.data.GlancePageRanker
import app.nimbule.data.Bus165Schedule
import app.nimbule.data.BusPlaceStore
import app.nimbule.data.BusPlaces
import app.nimbule.data.MusicIdleCopy
import app.nimbule.data.NimbuleTime
import app.nimbule.data.SmartGlanceState
import app.nimbule.data.SmartGlancePalette
import app.nimbule.data.WeatherFormatter
import app.nimbule.data.WeatherRepository
import app.nimbule.data.MissedCallRepository
import app.nimbule.data.WhatsAppRepository
import app.nimbule.ui.WallpaperTone

internal data class AtAGlanceModel(
    val title: String,
    val timeLine: String,
    val tempLabel: String,
    val weatherCode: Int?,
    val glance: WallpaperTone.GlanceTokens,
    val kind: GlancePageKind = GlancePageKind.GREETING,
    val pageId: String = "${kind.name}:$title",
    val priority: Int = 0,
    val sourcePackage: String? = null,
)

internal suspend fun loadAtAGlancePages(context: Context): List<AtAGlanceModel> {
    val now = System.currentTimeMillis()
    val calendarRepository = CalendarRepository(context)
    val calendarEnabled = SmartGlanceState.calendarCardsEnabled(context)
    val calendarAccess = CalendarReader(context).hasPermission()
    val calendarData = if (calendarEnabled && calendarAccess) calendarRepository.latestItems() else emptyList()
    val calendarLastSuccess = if (calendarEnabled && calendarAccess) calendarRepository.lastSuccessfulSyncEpochMs() else 0L
    val calendarState = resolveGlanceSourceState(
        enabled = calendarEnabled,
        accessGranted = calendarAccess,
        syncing = false,
        connected = calendarAccess,
        failed = false,
        lastSuccessEpochMs = calendarLastSuccess,
        itemCount = calendarData.size,
        nowEpochMs = now,
        freshForMs = CalendarRepository.SOURCE_FRESHNESS_MS,
    )
    val calendar = calendarData.takeIf {
        calendarState == GlanceSourceState.FRESH_EMPTY || calendarState == GlanceSourceState.FRESH_ITEMS
    }.orEmpty()
    val weather = WeatherRepository(context).latest()
    val whatsappRepository = WhatsAppRepository(context)
    val whatsappInfo = whatsappRepository.snapshotInfo()
    val notificationManager = context.getSystemService(NotificationManager::class.java)
    val listenerComponent = ComponentName(context, app.nimbule.notifications.WhatsAppNotificationListener::class.java)
    val notificationAccess = runCatching {
        notificationManager?.isNotificationListenerAccessGranted(listenerComponent) == true
    }.getOrDefault(false)
    val notificationState = notificationGlanceState(
        enabled = SmartGlanceState.whatsappCardsEnabled(context),
        accessGranted = notificationAccess,
        status = whatsappInfo.status,
        listenerConnected = NotificationListenerRuntime.snapshotReady,
        lastSuccessEpochMs = whatsappInfo.lastSuccessEpochMs,
        itemCount = whatsappInfo.activePreviewCount,
        nowEpochMs = now,
    )
    val whatsapp = if (notificationState == GlanceSourceState.FRESH_ITEMS) whatsappRepository.latestAll() else emptyList()
    val missedCall = if (SmartGlanceState.missedCallCardsEnabled(context)) MissedCallRepository(context).latest() else null
    val forecast = WeatherRepository(context).latestForecast()
    val tones = WallpaperTone.resolve(context)
    val hour = NimbuleTime.hour24(now)
    val pages = GlancePageAssembler.assemble(
        displayName = "",
        hour24 = hour,
        weather = weather,
        whatsapp = whatsapp.firstOrNull(),
        nowEpochMs = now,
        calendarItems = calendar,
        whatsappPreviews = whatsapp,
        missedCall = missedCall,
        forecast = forecast,
        weatherFetchedAtEpochMs = weather?.fetchedAtEpochMs ?: 0L,
        canClaimCaughtUp = canClaimCaughtUp(
            calendar = calendarState,
            notifications = notificationState,
        ),
    ).toMutableList()
    if (SmartGlanceState.commuteActive(context, now)) {
        val place = BusPlaceStore.get(context)
        val nowMinutes = Bus165Schedule.minutesNow(now)
        val transit = BusPlaces.widgetLines(BusPlaces.glance(place, nowMinutes))
        transit.forEach { line ->
            if (line.doneToday) return@forEach
            if (line.line.equals("metro", ignoreCase = true) && !SmartGlanceState.metroCommuteEnabled(context)) return@forEach
            if (!line.line.equals("metro", ignoreCase = true) && !SmartGlanceState.busCommuteEnabled(context)) return@forEach
            val isMetro = line.line.equals("metro", ignoreCase = true)
            val subtitle = when {
                isMetro -> "Metro toward ${line.to} · Timetable estimate"
                line.featuredStop != null -> "${place.stopName} → ${line.featuredStop} · continues to ${line.to}"
                else -> "${place.stopName} → ${line.to} · Scheduled"
            }
            pages += app.nimbule.data.GlancePage(
                kind = GlancePageKind.COMMUTE,
                title = "${if (isMetro) "Metro" else "Bus ${line.line}"} · ${line.nextLabel}",
                subtitle = subtitle,
                priority = 70,
                id = "commute:${place.name}:${line.line}",
            )
        }
    }
    if (pages.size > 1) {
        val greetingIndex = pages.indexOfFirst { it.kind == GlancePageKind.GREETING }
        if (greetingIndex >= 0 && pages[greetingIndex].subtitle == "You're all caught up") {
            pages[greetingIndex] = pages[greetingIndex].copy(subtitle = "Your day at a glance")
        }
    }
    val visible = SmartGlanceState.visiblePages(context, pages, now)
    return GlancePageRanker.orderedForCarousel(visible).map { page ->
        val baseGlance = tones.glance
        AtAGlanceModel(
            title = page.title,
            timeLine = page.subtitle,
            tempLabel = weather?.let { WeatherFormatter.tempCLabel(it.temperatureC) } ?: "—°C",
            weatherCode = weather?.weatherCode,
            glance = glanceCardPalette(
                page.kind,
                page.title,
                hour,
                baseGlance,
                SmartGlanceState.palette(context),
            ),
            kind = page.kind,
            pageId = page.id,
            priority = page.priority,
            sourcePackage = page.sourcePackage,
        )
    }
}

/** The weather control stays on the right; semantic capsule colors distinguish card types. */
private fun glanceCardPalette(
    kind: GlancePageKind,
    title: String,
    hour24: Int,
    base: WallpaperTone.GlanceTokens,
    preferred: SmartGlancePalette,
): WallpaperTone.GlanceTokens {
    val night = hour24 >= 22 || hour24 < 5
    val colors = when {
        night -> SmartGlancePalette.DARK_GRAPHITE
        kind == GlancePageKind.GREETING || kind == GlancePageKind.FALLBACK -> preferred
        kind == GlancePageKind.COMMUTE && title.startsWith("Metro", ignoreCase = true) -> SmartGlancePalette.GLACIER_BLUE
        kind == GlancePageKind.COMMUTE -> SmartGlancePalette.SAGE_GREEN
        kind == GlancePageKind.REMINDER -> SmartGlancePalette.WARM_SAND
        kind == GlancePageKind.BIRTHDAY -> SmartGlancePalette.DUSTY_PEACH
        kind == GlancePageKind.WHATSAPP -> SmartGlancePalette.GLACIER_BLUE
        kind == GlancePageKind.WEATHER -> SmartGlancePalette.GLACIER_BLUE
        kind == GlancePageKind.MISSED_CALL -> SmartGlancePalette.DUSTY_PEACH
        else -> preferred
    }
    return base.copy(
        pill = colors.background,
        pillBorder = if (colors == SmartGlancePalette.DARK_GRAPHITE) 0xFF46526A.toInt() else 0x22000000,
        chip = colors.badge,
        ink = colors.foreground,
        inkMuted = colors.foreground,
        onChip = 0xFFFFFFFF.toInt(),
    )
}

internal suspend fun loadAtAGlance(context: Context): AtAGlanceModel {
    val models = loadAtAGlancePages(context)
    if (models.isEmpty()) return AtAGlanceModel(
        title = "Nimbule",
        timeLine = "Your day at a glance",
        tempLabel = "—°C",
        weatherCode = null,
        glance = WallpaperTone.resolve(context).glance,
        kind = GlancePageKind.FALLBACK,
    )
    val now = System.currentTimeMillis()
    val selectedId = SmartGlanceState.currentPage(context, models.map { model ->
        app.nimbule.data.GlancePage(
            kind = model.kind,
            title = model.title,
            subtitle = model.timeLine,
            id = model.pageId,
            priority = model.priority,
        )
    }, now).id
    return models.firstOrNull { it.pageId == selectedId } ?: models.first()
}

internal suspend fun loadMusicIdleCopy(context: Context): MusicIdleCopy {
    val now = System.currentTimeMillis()
    return MusicIdleCopy.from(
        hour24 = NimbuleTime.hour24(now),
        items = CalendarRepository(context).latestItems(),
        weather = WeatherRepository(context).latest(),
        nowEpochMs = now,
    )
}

/**
 * Pixel At a Glance layout: theme glass stadium, event on the left, wallpaper weather chip.
 */
object AtAGlanceRenderer {

    fun render(
        context: Context,
        width: Int,
        height: Int,
        title: String,
        timeLine: String,
        tempLabel: String,
        weatherCode: Int?,
        glance: WallpaperTone.GlanceTokens,
        kind: GlancePageKind = GlancePageKind.GREETING,
    ): Bitmap {
        val w = width.coerceAtLeast(200)
        val h = height.coerceAtLeast(56)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val stadium = RectF(0.75f, 0.75f, w - 0.75f, h - 0.75f)
        val radius = h / 2f
        val clip = Path().apply { addRoundRect(stadium, radius, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clip)
        canvas.drawRoundRect(stadium, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = glance.pill
        })
        val lightPill = WallpaperTone.luminance(glance.pill) > 0.50f
        canvas.drawRoundRect(stadium, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                if (lightPill) {
                    intArrayOf(0x28FFFFFF, 0x14FFFFFF, 0x0A000000)
                } else {
                    intArrayOf(0x33FFFFFF, 0x12FFFFFF, 0x22000000)
                },
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
        })
        canvas.drawRoundRect(stadium, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = glance.pillBorder
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        })

        val inset = h * 0.10f
        val chip = h - inset * 2f
        val chipRect = RectF(w - inset - chip, inset, w - inset, h - inset)
        val chipRadius = chip * 0.28f
        canvas.drawRoundRect(chipRect, chipRadius, chipRadius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = glance.chip
        })

        drawWeatherGlyph(canvas, chipRect, weatherCode, glance.onChip)
        val tempSize = chip * 0.26f
        val tempBmp = WidgetType.label(
            context,
            tempLabel,
            tempSize,
            glance.onChip,
            mediumWeight = true,
            maxWidthPx = (chip * 0.88f).toInt(),
        )
        canvas.drawBitmap(
            tempBmp,
            chipRect.centerX() - tempBmp.width / 2f,
            chipRect.bottom - tempBmp.height - chip * 0.12f,
            null,
        )

        // Reserve the same compact overflow-menu lane used by the Glance layout.
        val textRight = chipRect.left - h * 0.44f
        val textLeft = h * 0.22f
        val maxText = (textRight - textLeft).toInt().coerceAtLeast(40)
        val titleSize = h * 0.28f
        val titleBmp = WidgetType.label(
            context, title, titleSize, glance.ink, mediumWeight = true, maxWidthPx = maxText,
        )
        val timeSize = h * 0.22f
        val timeBmp = WidgetType.label(
            context, timeLine, timeSize, glance.inkMuted, mediumWeight = false, maxWidthPx = (maxText - h * 0.28f).toInt().coerceAtLeast(40),
        )

        val titleY = h * 0.18f
        canvas.drawBitmap(titleBmp, textLeft, titleY, null)

        val markSize = h * 0.26f
        val markY = h * 0.58f
        when (kind) {
            GlancePageKind.WHATSAPP -> drawWhatsAppIcon(context, canvas, textLeft, markY, markSize, glance.ink)
            GlancePageKind.MISSED_CALL -> drawMissedCallIcon(canvas, textLeft, markY, markSize, glance.ink)
            GlancePageKind.WEATHER -> drawWeatherGlyph(canvas, RectF(textLeft, markY, textLeft + markSize, markY + markSize), weatherCode, glance.ink)
            else -> drawCalendarMark(canvas, textLeft, markY, markSize, glance.ink)
        }
        canvas.drawBitmap(timeBmp, textLeft + markSize + h * 0.08f, markY + (markSize - timeBmp.height) / 2f, null)

        canvas.restore()
        return bmp
    }

    private fun drawMissedCallIcon(canvas: Canvas, x: Float, y: Float, size: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = size * 0.13f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val path = Path().apply {
            moveTo(x + size * 0.30f, y + size * 0.10f)
            cubicTo(x + size * 0.05f, y + size * 0.28f, x + size * 0.35f, y + size * 0.82f, x + size * 0.68f, y + size * 0.88f)
            lineTo(x + size * 0.85f, y + size * 0.70f)
            moveTo(x + size * 0.57f, y + size * 0.12f)
            lineTo(x + size * 0.92f, y + size * 0.12f)
            lineTo(x + size * 0.92f, y + size * 0.46f)
        }
        canvas.drawPath(path, paint)
    }

    private fun drawWhatsAppIcon(
        context: Context,
        canvas: Canvas,
        x: Float,
        y: Float,
        size: Float,
        fallbackColor: Int,
    ) {
        val icon = whatsappLauncherIcon(context, size.toInt().coerceAtLeast(1))
        if (icon == null) {
            drawWhatsAppMark(canvas, x, y, size, fallbackColor)
            return
        }
        val dest = RectF(x, y, x + size, y + size)
        canvas.save()
        canvas.clipPath(Path().apply {
            addRoundRect(dest, size * 0.22f, size * 0.22f, Path.Direction.CW)
        })
        canvas.drawBitmap(
            icon,
            null,
            dest,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true },
        )
        canvas.restore()
    }

    private fun whatsappLauncherIcon(context: Context, sizePx: Int): Bitmap? {
        val pm = context.packageManager
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            try {
                return pm.getApplicationIcon(pkg).toBitmap(sizePx, sizePx)
            } catch (_: PackageManager.NameNotFoundException) {
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun drawWhatsAppMark(canvas: Canvas, x: Float, y: Float, size: Float, color: Int) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val bubble = RectF(x, y, x + size * 0.92f, y + size * 0.72f)
        canvas.drawRoundRect(bubble, size * 0.22f, size * 0.22f, fill)
        val tail = Path().apply {
            moveTo(x + size * 0.18f, y + size * 0.62f)
            lineTo(x + size * 0.08f, y + size * 0.98f)
            lineTo(x + size * 0.42f, y + size * 0.70f)
            close()
        }
        canvas.drawPath(tail, fill)
    }

    private fun drawCalendarMark(canvas: Canvas, x: Float, y: Float, size: Float, color: Int) {
        val r = size * 0.18f
        val rect = RectF(x, y, x + size, y + size)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = size * 0.10f
        }
        canvas.drawRoundRect(rect, r, r, stroke)
        val header = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        canvas.drawRoundRect(RectF(x, y, x + size, y + size * 0.28f), r, r, header)
        canvas.drawCircle(x + size * 0.5f, y + size * 0.62f, size * 0.10f, header)
    }

    private fun drawWeatherGlyph(canvas: Canvas, chip: RectF, code: Int?, onChip: Int) {
        val cx = chip.centerX()
        val cy = chip.top + chip.height() * 0.36f
        val s = chip.width() * 0.16f
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = onChip }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onChip
            style = Paint.Style.STROKE
            strokeWidth = s * 0.28f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        when {
            code == null -> canvas.drawCircle(cx, cy, s * 0.35f, fill)
            code in 0..1 -> {
                canvas.drawCircle(cx, cy, s * 0.72f, fill)
                for (i in 0 until 6) {
                    val a = Math.toRadians(i * 60.0 - 90.0)
                    val x1 = cx + (kotlin.math.cos(a) * s * 1.05).toFloat()
                    val y1 = cy + (kotlin.math.sin(a) * s * 1.05).toFloat()
                    val x2 = cx + (kotlin.math.cos(a) * s * 1.45).toFloat()
                    val y2 = cy + (kotlin.math.sin(a) * s * 1.45).toFloat()
                    canvas.drawLine(x1, y1, x2, y2, stroke)
                }
            }
            code in 51..67 || code in 80..82 || code in 95..99 -> {
                drawCloud(canvas, cx, cy - s * 0.15f, s, fill)
                val drop = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = onChip }
                canvas.drawCircle(cx - s * 0.45f, cy + s * 1.05f, s * 0.16f, drop)
                canvas.drawCircle(cx + s * 0.15f, cy + s * 1.22f, s * 0.16f, drop)
            }
            else -> drawCloud(canvas, cx, cy, s * 1.05f, fill)
        }
    }

    private fun drawCloud(canvas: Canvas, cx: Float, cy: Float, s: Float, paint: Paint) {
        canvas.drawCircle(cx - s * 0.55f, cy + s * 0.15f, s * 0.62f, paint)
        canvas.drawCircle(cx + s * 0.45f, cy + s * 0.22f, s * 0.52f, paint)
        canvas.drawCircle(cx, cy - s * 0.28f, s * 0.70f, paint)
        canvas.drawRoundRect(
            RectF(cx - s * 1.05f, cy + s * 0.05f, cx + s * 0.95f, cy + s * 0.78f),
            s * 0.4f,
            s * 0.4f,
            paint,
        )
    }
}
