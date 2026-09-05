package app.nimbule.widgets

import android.content.Context
import android.content.Intent
import android.provider.MediaStore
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
import androidx.glance.appwidget.updateAll
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.size
import app.nimbule.data.LatestPhotoCopy
import app.nimbule.data.LatestPhotoReader
import kotlinx.coroutines.launch

class PolaroidWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val density = context.resources.displayMetrics.density
        val sizePx = (148f * density).toInt().coerceIn(280, 640)
        val latest = LatestPhotoReader.latest(context)
        val photo = latest?.second?.let { LatestPhotoReader.thumbnail(context, it, sizePx) }
        val stamp = latest?.first?.let { LatestPhotoCopy.dateStamp(it.takenEpochMs) }.orEmpty()
        val bitmap = PolaroidRenderer.render(context, photo, stamp, sizePx)
        val view = latest?.second?.let { uri ->
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "image/*")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } ?: Intent(Intent.ACTION_VIEW, MediaStore.Images.Media.EXTERNAL_CONTENT_URI).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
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
            contentDescription = "Last photo",
            modifier = GlanceModifier.fillMaxSize(),
        )
    }
}

class PolaroidReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PolaroidWidget()

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_SCREEN_ON) {
            ClockTicker.scope.launch {
                PolaroidWidget().updateAll(context.applicationContext)
            }
        }
    }
}
