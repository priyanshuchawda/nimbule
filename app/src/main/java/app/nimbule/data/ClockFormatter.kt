package app.nimbule.data

import java.util.Calendar

object ClockFormatter {
    fun timeLabel(cal: Calendar = NimbuleTime.calendar(), use24Hour: Boolean = false): String {
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        return if (use24Hour) {
            String.format(NimbuleTime.locale, "%02d:%02d", hour, minute)
        } else {
            val h12 = when (val h = hour % 12) {
                0 -> 12
                else -> h
            }
            String.format(NimbuleTime.locale, "%d:%02d", h12, minute)
        }
    }

    fun periodLabel(cal: Calendar = NimbuleTime.calendar()): String =
        if (cal.get(Calendar.HOUR_OF_DAY) < 12) "AM" else "PM"

    fun dateLine(cal: Calendar = NimbuleTime.calendar()): String {
        val day = NimbuleTime.format("EEE", cal.timeInMillis)
        val date = NimbuleTime.format("MMM d", cal.timeInMillis)
        return "$day · $date"
    }
}
