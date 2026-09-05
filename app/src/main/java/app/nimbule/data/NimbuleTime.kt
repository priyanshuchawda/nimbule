package app.nimbule.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * All widget clocks / calendar labels use India Standard Time (UTC+05:30).
 */
object NimbuleTime {
    val IST: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")
    val locale: Locale = Locale.forLanguageTag("en-IN")

    /** Preview-only hour for theme demos. Null = real IST clock. */
    @Volatile
    var demoHour24: Int? = null

    fun calendar(epochMs: Long = System.currentTimeMillis()): Calendar =
        Calendar.getInstance(IST).apply { timeInMillis = epochMs }

    /** Next IST minute boundary — used to redraw the analog face without waking the device. */
    fun nextMinuteEpochMs(epochMs: Long = System.currentTimeMillis()): Long =
        calendar(epochMs).apply {
            add(Calendar.MINUTE, 1)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    /** Reinterprets the same instant in IST, regardless of the source calendar's time zone. */
    fun istCalendar(calendar: Calendar): Calendar = calendar(calendar.timeInMillis)

    fun hour24(epochMs: Long = System.currentTimeMillis()): Int =
        demoHour24 ?: calendar(epochMs).get(Calendar.HOUR_OF_DAY)

    fun format(pattern: String, epochMs: Long): String =
        SimpleDateFormat(pattern, locale).apply { timeZone = IST }.format(Date(epochMs))

    fun time12h(epochMs: Long): String = format("h:mm a", epochMs)

    fun weekday(epochMs: Long): String = format("EEEE", epochMs)

    fun dayMonth(epochMs: Long): String = format("d MMM", epochMs)

    /** Pixel-style clock date, e.g. "Fri 28". */
    fun clockDateLabel(epochMs: Long = System.currentTimeMillis()): String {
        val day = format("EEE", epochMs)
        val date = format("d", epochMs)
        return "$day $date"
    }

    /** Bare home-clock time, e.g. "19:31". */
    fun clockTime(epochMs: Long = System.currentTimeMillis()): String = format("HH:mm", epochMs)

    /** Bare home-clock date, e.g. "THU · 27 AUG". */
    fun clockDayLine(epochMs: Long = System.currentTimeMillis()): String {
        val day = format("EEE", epochMs).uppercase(Locale.US)
        val date = format("d MMM", epochMs).uppercase(Locale.US)
        return "$day · $date"
    }
}
