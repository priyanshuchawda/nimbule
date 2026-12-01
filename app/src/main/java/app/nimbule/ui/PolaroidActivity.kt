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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.Brush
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
            NimbuleTheme {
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
    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val bmp = frame.bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Random photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable {
                        context.startActivity(LatestPhotoReader.viewIntent(context, frame.uri))
                    },
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent)))
                .padding(start = 24.dp, end = 24.dp, top = 48.dp, bottom = 28.dp),
        ) {
            Text(
                text = "Photos",
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            Text(
                text = frame.stamp.ifBlank { LatestPhotoCopy.emptyLabel() },
                color = Color(0xCCFFFFFF),
                fontSize = 14.sp,
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000))))
                .padding(start = 24.dp, end = 24.dp, top = 36.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (bmp == null) {
                Text(
                    text = if (!LatestPhotoReader.hasPermission(context)) {
                        "Allow photos in Nimbule settings to see a random shot here."
                    } else {
                        LatestPhotoCopy.emptyLabel()
                    },
                    color = Color.White,
                )
            }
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
                modifier = Modifier.fillMaxWidth(),
                enabled = LatestPhotoReader.hasPermission(context) && !loading,
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("Next random photo")
            }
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
