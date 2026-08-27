package app.nimbule.data

import java.util.Calendar
import java.util.Locale

object ClockFormatter {
    private val dayFormat = java.text.SimpleDateFormat("EEE", Locale.getDefault())
    private val dateFormat = java.text.SimpleDateFormat("MMM d", Locale.getDefault())

    fun timeLabel(cal: Calendar = Calendar.getInstance(), use24Hour: Boolean = false): String {
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        return if (use24Hour) {
            String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
        } else {
            val h12 = when (val h = hour % 12) {
                0 -> 12
                else -> h
            }
            String.format(Locale.getDefault(), "%d:%02d", h12, minute)
        }
    }

    fun periodLabel(cal: Calendar = Calendar.getInstance()): String =
        if (cal.get(Calendar.HOUR_OF_DAY) < 12) "AM" else "PM"

    fun dateLine(cal: Calendar = Calendar.getInstance()): String =
        "${dayFormat.format(cal.time)} · ${dateFormat.format(cal.time)}"
}
