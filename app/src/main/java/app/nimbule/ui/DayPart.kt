package app.nimbule.ui

import app.nimbule.data.NimbuleTime
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Seven IST moods — one living color sequence, not a wallpaper pack.
 * 05 orchid · 11 sea · 15 jade · 17 violet · 19 sunset · 21 navy · 23 silent
 */
enum class DayPart(val label: String, val glassHint: String) {
    MORNING("Morning", "Orchid · dusty mauve"),
    DAY("Day", "Sea · deep teal"),
    AFTERNOON("Afternoon", "Jade · forest + lime"),
    EVENING("Evening", "Violet glass"),
    SUNSET("Sunset", "Warm charcoal"),
    NIGHT("Night", "Navy + muted violet"),
    SILENT("Silent", "Almost black · dim glass"),
    ;

    val accentColor: Long
        get() = when (this) {
            MORNING -> 0xFFE8B7D4
            DAY -> 0xFF6FDBD0
            AFTERNOON -> 0xFFC5E84D
            EVENING -> 0xFFB9A8C4
            SUNSET -> 0xFFE5DFDC
            NIGHT -> 0xFF9AA4C0
            SILENT -> 0xFF6B7280
        }

    val stripColor: Long
        get() = when (this) {
            MORNING -> 0xFF3D2E38
            DAY -> 0xFF17343C
            AFTERNOON -> 0xFF1A3328
            EVENING -> 0xFF181C23
            SUNSET -> 0xFF302B2B
            NIGHT -> 0xFF1C2232
            SILENT -> 0xFF0B0C10
        }

    fun toMood(): NimbuleMood = when (this) {
        MORNING, DAY, AFTERNOON -> NimbuleMood.DAY
        EVENING, SUNSET -> NimbuleMood.EVENING
        NIGHT, SILENT -> NimbuleMood.NIGHT
    }
}

object DayPartResolver {
    /** IST: 5 orchid · 11 sea · 15 jade · 17 violet · 19 sunset · 21 navy · 23 silent */
    fun fromHour(hour24: Int = NimbuleTime.hour24()): DayPart = when (hour24) {
        in 5..10 -> DayPart.MORNING
        in 11..14 -> DayPart.DAY
        in 15..16 -> DayPart.AFTERNOON
        in 17..18 -> DayPart.EVENING
        in 19..20 -> DayPart.SUNSET
        in 21..22 -> DayPart.NIGHT
        else -> DayPart.SILENT // 23:00–04:59
    }

    fun isSilentHour(hour24: Int = NimbuleTime.hour24()): Boolean =
        fromHour(hour24) == DayPart.SILENT

    fun fromEpoch(epochMs: Long = System.currentTimeMillis()): DayPart =
        fromHour(NimbuleTime.hour24(epochMs))

    fun nextBoundaryEpochMs(epochMs: Long = System.currentTimeMillis()): Long {
        val cal = NimbuleTime.calendar(epochMs)
        val h = cal.get(Calendar.HOUR_OF_DAY)
        val nextHour = when (h) {
            in 5..10 -> 11
            in 11..14 -> 15
            in 15..16 -> 17
            in 17..18 -> 19
            in 19..20 -> 21
            in 21..22 -> 23
            else -> 5
        }
        cal.set(Calendar.HOUR_OF_DAY, nextHour)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (nextHour == 5 && h >= 23) {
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
