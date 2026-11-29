package app.nimbule.m0bench

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.os.Bundle
import android.util.Log
import android.util.SizeF
import android.widget.ScrollView
import android.widget.TextView

/** Local-only M1 diagnostic for host-reported widget sizes in the isolated benchmark package. */
class M0BenchWidgetOptionsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val manager = AppWidgetManager.getInstance(this)
        val lines = manager.installedProviders
            .filter { it.provider.packageName == packageName }
            .sortedBy { it.provider.className }
            .flatMap { provider ->
                manager.getAppWidgetIds(provider.provider).map { widgetId ->
                    val options = manager.getAppWidgetOptions(widgetId)
                    @Suppress("DEPRECATION")
                    val sizes = options
                        .getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                        ?.joinToString { "${it.width}x${it.height}dp" }
                        ?: "unavailable"
                    "${provider.provider.className} id=$widgetId sizes=[$sizes] " +
                        "min=${options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, -1)}x" +
                        "${options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, -1)}dp " +
                        "max=${options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, -1)}x" +
                        "${options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, -1)}dp"
                }
            }
        val report = lines.joinToString("\n").ifEmpty { "No benchmark widget instances found." }
        Log.i(TAG, report)

        val text = TextView(this).apply {
            text = report
            textSize = 14f
            setPadding(24, 24, 24, 24)
        }
        setContentView(ScrollView(this).apply { addView(text) })
    }

    private companion object {
        const val TAG = "NimbuleM0WidgetOptions"
    }
}
