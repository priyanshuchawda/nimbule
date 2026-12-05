package app.nimbule.ui

import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nimbule.data.LatestPhotoCopy
import app.nimbule.data.LatestPhotoReader
import app.nimbule.widgets.PolaroidFastPush
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex

class PolaroidActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NimbuleTheme(AppAppearanceMode.read(this@PolaroidActivity)) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    PolaroidScreen()
                }
            }
        }
    }
}

@Composable
private fun PolaroidScreen() {
    val context = LocalContext.current
    var frame by remember { mutableStateOf(PhotoFrame(null, "", null)) }
    var loading by remember { mutableStateOf(true) }
    val loadMutex = remember { Mutex(locked = true) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(context) {
        try {
            frame = withContext(Dispatchers.IO) { loadFrame(context, shuffle = false) }
        } finally {
            loading = false
            loadMutex.unlock()
        }
    }
    val bmp = frame.bitmap
    Column(
        modifier = Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("PHOTOS", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold)
                Text("Little moments", color = MaterialTheme.colorScheme.onBackground, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
                Text(frame.stamp.ifBlank { "A photo from your collection" }, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
            Text(
                "‹",
                modifier = Modifier
                    .clickable { (context as? android.app.Activity)?.finish() }
                    .padding(10.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 28.sp,
            )
        }

        Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            if (bmp != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable {
                        context.startActivity(LatestPhotoReader.viewIntent(context, frame.uri))
                    },
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFFEDE3D3),
                    shadowElevation = 3.dp,
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Open photo${frame.stamp.takeIf(String::isNotBlank)?.let { ": $it" }.orEmpty()}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(5.dp)),
                        )
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(frame.stamp.ifBlank { "A little moment" }, color = Color(0xFF453D36), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("↗", color = Color(0xFF453D36), fontSize = 20.sp)
                        }
                    }
                }
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("▧", color = MaterialTheme.colorScheme.primary, fontSize = 32.sp)
                        Text("Your photo space", color = MaterialTheme.colorScheme.onSurface, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (!LatestPhotoReader.hasPermission(context)) {
                                "Allow photo access in Settings to show a gallery image here."
                            } else {
                                LatestPhotoCopy.emptyLabel()
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    if (!loadMutex.tryLock()) return@Button
                    loading = true
                    scope.launch {
                        try {
                            val next = withContext(Dispatchers.IO) { loadFrame(context, shuffle = true) }
                            if (next.bitmap != null) frame = next
                        } finally {
                            loading = false
                            loadMutex.unlock()
                        }
                    }
                },
                modifier = Modifier.weight(1f).height(52.dp),
                enabled = LatestPhotoReader.hasPermission(context) && !loading,
                shape = RoundedCornerShape(17.dp),
            ) {
                Text(if (loading) "Finding a photo…" else "Shuffle photo")
            }
            OutlinedButton(
                onClick = { context.startActivity(LatestPhotoReader.viewIntent(context, frame.uri)) },
                modifier = Modifier.height(52.dp),
                enabled = frame.uri != null,
                shape = RoundedCornerShape(17.dp),
            ) { Text("Open") }
        }
    }
}

private data class PhotoFrame(
    val bitmap: Bitmap?,
    val stamp: String,
    val uri: android.net.Uri?,
)

private fun loadFrame(context: android.content.Context, shuffle: Boolean): PhotoFrame {
    val picked = if (shuffle) {
        LatestPhotoReader.nextRandom(context)
    } else {
        LatestPhotoReader.current(context)
    }
    val thumb = picked?.let { (photo, uri) -> LatestPhotoReader.thumbnail(context, uri, 1080, photo) }
    val displayed = picked?.takeIf { thumb != null }
    if (displayed != null) LatestPhotoReader.rememberDisplayed(context, displayed.first)
    val stamp = displayed?.first?.let { LatestPhotoCopy.dateStamp(it.takenEpochMs) }.orEmpty()
    if (displayed != null) PolaroidFastPush.show(context, shuffle = false)
    return PhotoFrame(thumb, stamp, displayed?.second)
}
