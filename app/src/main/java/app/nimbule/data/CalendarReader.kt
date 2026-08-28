package app.nimbule.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat

class CalendarReader(private val context: Context) {
    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Upcoming events in the next [horizonMs] window (default 48h), limited to [limit].
     * Dedupes the same holiday synced across multiple Google accounts.
     */
    fun upcoming(nowEpochMs: Long, horizonMs: Long = 48L * 60 * 60 * 1000, limit: Int = 8): List<CalendarItem> {
        if (!hasPermission()) return emptyList()
        val end = nowEpochMs + horizonMs
        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
        )
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(nowEpochMs.toString())
            .appendPath(end.toString())
            .build()
        val seen = linkedSetOf<String>()
        val items = mutableListOf<CalendarItem>()
        context.contentResolver.query(
            uri,
            projection,
            null,
            null,
            "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { cursor ->
            val titleIdx = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
            val beginIdx = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
            val endIdx = cursor.getColumnIndex(CalendarContract.Instances.END)
            val allDayIdx = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)
            val calIdx = cursor.getColumnIndex(CalendarContract.Instances.CALENDAR_DISPLAY_NAME)
            while (cursor.moveToNext() && items.size < limit) {
                val title = cursor.getString(titleIdx)?.trim().orEmpty()
                if (title.isEmpty()) continue
                val begin = cursor.getLong(beginIdx)
                val end = if (endIdx >= 0) cursor.getLong(endIdx) else 0L
                val allDay = cursor.getInt(allDayIdx) == 1
                val calName = cursor.getString(calIdx).orEmpty()
                val dayKey = begin / (24L * 60 * 60 * 1000)
                val key = "${title.lowercase()}|$dayKey|$allDay"
                if (!seen.add(key)) continue
                val birthday = CalendarGlanceMapper.detectBirthday(title) ||
                    CalendarGlanceMapper.detectBirthday(calName)
                val holiday = CalendarGlanceMapper.detectHoliday(title, calName)
                items += CalendarItem(
                    title = title,
                    beginEpochMs = begin,
                    allDay = allDay,
                    isBirthday = birthday,
                    calendarName = calName,
                    isHoliday = holiday && !birthday,
                    endEpochMs = end,
                )
            }
        }
        return items
    }
}
