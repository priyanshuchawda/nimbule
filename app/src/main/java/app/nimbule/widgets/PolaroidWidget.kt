package app.nimbule.widgets

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.size
import app.nimbule.data.LatestPhotoCopy
import app.nimbule.data.LatestPhotoReader

class PolaroidWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val density = context.resources.displayMetrics.density
        val sizePx = (148f * density).toInt().coerceIn(280, 640)
        val picked = LatestPhotoReader.current(context) ?: LatestPhotoReader.random(context)
        val photo = picked?.second?.let { LatestPhotoReader.thumbnail(context, it, sizePx) }
        val stamp = picked?.first?.let { LatestPhotoCopy.dateStamp(it.takenEpochMs) }.orEmpty()
        val bitmap = PolaroidRenderer.render(context, photo, stamp, sizePx)
        if (photo != null && photo != bitmap && !photo.isRecycled) photo.recycle()
        val view = LatestPhotoReader.viewIntent(context, picked?.second)
        provideContent {
            GlanceTheme {
                PolaroidContent(bitmap, view)
            }
        }
    }
}

@Composable
private fun PolaroidContent(bitmap: android.graphics.Bitmap, intent: Intent) {
    Box(
        modifier = GlanceModifier
            .size(140.dp)
            .fillMaxSize()
            .clickable(actionStartActivity(intent)),
    ) {
        Image(
            provider = ImageProvider(bitmap),
            contentDescription = "Random photo",
            modifier = GlanceModifier.fillMaxSize(),
        )
    }
}

class PolaroidReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PolaroidWidget()

    companion object {
        const val ACTION_SHUFFLE = "app.nimbule.action.POLAROID_SHUFFLE"
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        PolaroidFastPush.show(context, shuffle = true)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_SHUFFLE -> PolaroidFastPush.show(context, shuffle = true)
            Intent.ACTION_USER_PRESENT -> PolaroidUnlock.onUnlocked(context)
        }
    }
}
