package app.nimbule.data

import android.content.Context
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import android.Manifest
import android.content.pm.PackageManager

class CalendarReader(private val context: Context) {
    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Upcoming events in the next [horizonMs] window (default 48h), limited to [limit].
     */
    fun upcoming(nowEpochMs: Long, horizonMs: Long = 48L * 60 * 60 * 1000, limit: Int = 8): List<CalendarItem> {
        if (!hasPermission()) return emptyList()
        val end = nowEpochMs + horizonMs
        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
        )
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(nowEpochMs.toString())
            .appendPath(end.toString())
            .build()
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
            val allDayIdx = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)
            val calIdx = cursor.getColumnIndex(CalendarContract.Instances.CALENDAR_DISPLAY_NAME)
            while (cursor.moveToNext() && items.size < limit) {
                val title = cursor.getString(titleIdx)?.trim().orEmpty()
                if (title.isEmpty()) continue
                val begin = cursor.getLong(beginIdx)
                val allDay = cursor.getInt(allDayIdx) == 1
                val calName = cursor.getString(calIdx).orEmpty()
                val birthday = CalendarGlanceMapper.detectBirthday(title) ||
                    CalendarGlanceMapper.detectBirthday(calName)
                items += CalendarItem(title, begin, allDay, birthday)
            }
        }
        return items
    }
}
