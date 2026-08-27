package app.nimbule.ui

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import app.nimbule.data.LocationResolver
import app.nimbule.data.CalendarReader
import app.nimbule.workers.CalendarRefreshWorker
import app.nimbule.workers.WeatherRefreshWorker

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NimbuleTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    SettingsHome()
                }
            }
        }
    }
}

@Composable
private fun SettingsHome() {
    val context = LocalContext.current
    var hasLocation by remember {
        mutableStateOf(LocationResolver.hasLocationPermission(context))
    }
    var hasCalendar by remember {
        mutableStateOf(CalendarReader(context).hasPermission())
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        hasLocation = result.values.any { it }
        WeatherRefreshWorker.enqueue(context)
    }
    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCalendar = granted
        if (granted) CalendarRefreshWorker.enqueue(context)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(modifier = Modifier.height(40.dp))
        Text(
            text = "Nimbule",
            fontSize = 34.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = "Premium home glance — built for your device.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        ) {
            Text(
                text = "Long-press home → Widgets → Android widgets → Nimbule Glance",
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (hasLocation) "Location allowed — weather uses your last fix."
                    else "Location optional — without it, weather uses Pune fallback.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!hasLocation) {
                    Button(
                        onClick = {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                ),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Allow location for weather")
                    }
                } else {
                    Button(
                        onClick = { WeatherRefreshWorker.enqueue(context) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Refresh weather now")
                    }
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Notification access powers WhatsApp previews and the music card. On HyperOS, allow Autostart / no battery restriction for Nimbule.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Open notification access")
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (hasCalendar) "Calendar allowed — birthdays and reminders feed the capsule."
                    else "Allow calendar so birthdays and upcoming events can appear.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!hasCalendar) {
                    Button(
                        onClick = {
                            calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Allow calendar access")
                    }
                } else {
                    Button(
                        onClick = { CalendarRefreshWorker.enqueue(context) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Refresh calendar now")
                    }
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Optional soft abstract wallpaper — calmer petals so glass widgets read cleaner. Keep yours if you prefer.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = {
                        val ok = NimbuleWallpaper.applySoftAbstract(context)
                        Toast.makeText(
                            context,
                            if (ok) "Wallpaper set" else "Couldn't set wallpaper",
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Try Nimbule wallpaper")
                }
            }
        }
    }
}

@Composable
fun NimbuleTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val tones = remember { WallpaperTone.resolve(context) }
    val scheme = darkColorScheme(
        primary = Color(tones.accent),
        onPrimary = Color(tones.onAccent),
        secondary = Color(tones.accentSoft),
        background = Color(0xFF0B0614),
        surface = Color(0xFF161022),
        surfaceVariant = Color(0xFF221A33),
        onBackground = Color(tones.ink),
        onSurface = Color(tones.ink),
        onSurfaceVariant = Color(tones.inkMuted),
    )
    MaterialTheme(colorScheme = scheme, content = content)
}
