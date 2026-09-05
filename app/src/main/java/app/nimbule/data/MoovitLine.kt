package app.nimbule.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Saved path to PMPML 165's schedule in Moovit.
 *
 * Moovit does not publish this screen. We keep the line/metro ids and the
 * in-app `moovit://` URI so a tap still works after the app is swiped away
 * (cold start). Locked to [PACKAGE] so it never opens a browser.
 */
object MoovitLine {
    const val PACKAGE = "com.tranzmate"
    const val SCHEDULE_CLASS = "com.moovit.app.lineschedule.LineScheduleActivity"
    const val LINE_NUMBER = "165"
    const val AGENCY = "PMPML"
    const val STOP_NAME = "Vadgaon Sheri"
    const val LINE_ID = 41_821_328
    const val METRO_ID = 5_884
    const val SCHEDULE_URI = "moovit://line_schedule?lineId=$LINE_ID&metroId=$METRO_ID"

    fun scheduleUri(): Uri = Uri.parse(SCHEDULE_URI)

    fun openIntent(context: Context): Intent {
        val view = Intent(Intent.ACTION_VIEW, scheduleUri()).apply {
            component = ComponentName(PACKAGE, SCHEDULE_CLASS)
            `package` = PACKAGE
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra("extra_line_id", LINE_ID)
            putExtra("lineId", LINE_ID)
            putExtra("metroId", METRO_ID)
        }
        val resolved = view.resolveActivity(context.packageManager)
        if (resolved != null) return view
        return context.packageManager.getLaunchIntentForPackage(PACKAGE)
            ?.apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
            ?: view
    }
}
