package app.nimbule.widgets

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager

object WidgetPlacements {
  /** True when any dedicated music widget is placed — Context should not duplicate music. */
  suspend fun hasDedicatedMusicWidget(context: Context): Boolean {
    val mgr = GlanceAppWidgetManager(context.applicationContext)
    return try {
      mgr.getGlanceIds(MusicCardWidget::class.java).isNotEmpty() ||
        mgr.getGlanceIds(MusicHeroWidget::class.java).isNotEmpty() ||
        mgr.getGlanceIds(MusicPosterWidget::class.java).isNotEmpty()
          || mgr.getGlanceIds(MusicRichWidget::class.java).isNotEmpty()
    } catch (_: Exception) {
      false
    }
  }
}
