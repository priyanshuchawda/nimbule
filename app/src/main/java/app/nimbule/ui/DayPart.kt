package app.nimbule.ui

import app.nimbule.data.NimbuleTime
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Four IST day parts — wallpaper + glass mood both key off this.
 */
enum class DayPart(val label: String, val glassHint: String) {
    MORNING("Morning", "Airy light · mint glass"),
    AFTERNOON("Afternoon", "Cool calm · sage glass"),
    EVENING("Evening", "Warm dusk · amber glass"),
    NIGHT("Night", "Deep cool · ice glass"),
    ;

    /** Widget accent tint — matches [WallpaperTone.accentForPart]. */
    val accentColor: Long
        get() = when (this) {
            MORNING -> 0xFFA7F3D0
            AFTERNOON -> 0xFF86EFAC
            EVENING -> 0xFFFCD34D
            NIGHT -> 0xFFC4B5FD
        }

    /** Subtle strip background behind each slot in settings preview. */
    val stripColor: Long
        get() = when (this) {
            MORNING -> 0xFF1A2E24
            AFTERNOON -> 0xFF142028
            EVENING -> 0xFF281E14
            NIGHT -> 0xFF12101E
        }

    fun toMood(): NimbuleMood = when (this) {
        MORNING, AFTERNOON -> NimbuleMood.DAY
        EVENING -> NimbuleMood.EVENING
        NIGHT -> NimbuleMood.NIGHT
    }
}

object DayPartResolver {
    /** IST boundaries: 5 morning · 12 afternoon · 17 evening · 21 night */
    fun fromHour(hour24: Int = NimbuleTime.hour24()): DayPart = when (hour24) {
        in 5..11 -> DayPart.MORNING
        in 12..16 -> DayPart.AFTERNOON
        in 17..20 -> DayPart.EVENING
        else -> DayPart.NIGHT // 21:00–04:59
    }

    fun fromEpoch(epochMs: Long = System.currentTimeMillis()): DayPart =
        fromHour(NimbuleTime.hour24(epochMs))

    /** Next IST boundary after [epochMs]. */
    fun nextBoundaryEpochMs(epochMs: Long = System.currentTimeMillis()): Long {
        val cal = NimbuleTime.calendar(epochMs)
        val h = cal.get(Calendar.HOUR_OF_DAY)
        val nextHour = when (h) {
            in 5..11 -> 12
            in 12..16 -> 17
            in 17..20 -> 21
            in 21..23 -> 5
            else -> 5 // 0–4 → 05:00 today
        }
        cal.set(Calendar.HOUR_OF_DAY, nextHour)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (nextHour == 5 && h >= 21) {
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        if (cal.timeInMillis <= epochMs) {
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        return cal.timeInMillis
    }

    fun nextChangeLabel(epochMs: Long = System.currentTimeMillis()): String {
        val at = nextBoundaryEpochMs(epochMs)
        val part = fromEpoch(at)
        val time = NimbuleTime.format("h:mm a", at)
        return "${part.label} · $time"
    }

    fun msUntilNextBoundary(epochMs: Long = System.currentTimeMillis()): Long =
        (nextBoundaryEpochMs(epochMs) - epochMs).coerceAtLeast(TimeUnit.MINUTES.toMillis(1))
}
