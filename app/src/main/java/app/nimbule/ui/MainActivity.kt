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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Switch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import app.nimbule.R
import app.nimbule.data.AudioDeviceReader
import app.nimbule.data.CalendarReader
import app.nimbule.data.LocationResolver
import app.nimbule.data.WallpaperScheduleStore
import app.nimbule.widgets.WallpaperDayPartScheduler
import app.nimbule.widgets.WidgetRefresh
import app.nimbule.widgets.WidgetRefreshReason
import app.nimbule.workers.CalendarRefreshWorker
import app.nimbule.workers.WeatherRefreshWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onResume() {
        super.onResume()
        // Selected-photo access can change in Settings without changing the permission grant bits.
        app.nimbule.data.LatestPhotoReader.clearThumbnailCache()
        ioScope.launch {
            if (app.nimbule.data.LatestPhotoReader.storedPhotoAccess(this@MainActivity) ==
                app.nimbule.data.LatestPhotoReader.StoredPhotoAccess.UNAVAILABLE
            ) {
                WidgetRefresh.request(this@MainActivity, WidgetRefreshReason.PHOTO_PERMISSION_CHANGED)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyWallpaperExtra(intent)
        enableEdgeToEdge()
        setContent {
            NimbuleTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    SettingsHome()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        applyWallpaperExtra(intent)
    }

    private fun applyWallpaperExtra(intent: Intent?) {
        if (intent == null) return
        if (intent.hasExtra(EXTRA_DEMO_HOUR)) {
            val hour = intent.getIntExtra(EXTRA_DEMO_HOUR, -1)
            app.nimbule.data.NimbuleTime.demoHour24 = hour.takeIf { it in 0..23 }
        }
        val id = intent.getStringExtra(EXTRA_APPLY_WALLPAPER)
        val file = intent.getStringExtra(EXTRA_APPLY_FILE)
        if (id == null && file == null && !intent.hasExtra(EXTRA_DEMO_HOUR)) return
        ioScope.launch {
            var title: String? = null
            if (id != null) {
                val option = NimbuleWallpaper.pack.firstOrNull { it.id == id }
                if (option != null && NimbuleWallpaper.apply(this@MainActivity, option)) {
                    title = option.title
                }
            }
            if (file != null && NimbuleWallpaper.applyFile(this@MainActivity, file)) {
                title = title ?: "Wallpaper"
            }
            WidgetRefresh.request(this@MainActivity, WidgetRefreshReason.WALLPAPER_APPLIED)
            val shown = title
            if (shown != null) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@MainActivity, "$shown set", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    companion object {
        const val EXTRA_APPLY_WALLPAPER = "apply_wallpaper"
        const val EXTRA_DEMO_HOUR = "demo_hour"
        const val EXTRA_APPLY_FILE = "apply_wallpaper_file"
    }
}

@Composable
private fun SettingsHome() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var hasLocation by remember {
        mutableStateOf(LocationResolver.hasLocationPermission(context))
    }
    var hasCalendar by remember {
        mutableStateOf(CalendarReader(context).hasPermission())
    }
    var hasBluetooth by remember {
        mutableStateOf(AudioDeviceReader.hasBtConnect(context))
    }
    var hasPhotos by remember {
        mutableStateOf(app.nimbule.data.LatestPhotoReader.hasPermission(context))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        hasLocation = result.values.any { it }
        WeatherRefreshWorker.enqueue(context)
        WeatherRefreshWorker.enqueuePeriodic(context)
    }
    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCalendar = granted
        if (granted) {
            CalendarRefreshWorker.enqueue(context)
            CalendarRefreshWorker.enqueuePeriodic(context)
        }
    }
    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasBluetooth = granted || AudioDeviceReader.hasBtConnect(context)
        WidgetRefresh.request(context, WidgetRefreshReason.BLUETOOTH_PERMISSION_CHANGED)
    }
    val photosPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        app.nimbule.data.LatestPhotoReader.clearThumbnailCache()
        hasPhotos = result.values.any { it } || app.nimbule.data.LatestPhotoReader.hasPermission(context)
        WidgetRefresh.request(context, WidgetRefreshReason.PHOTO_PERMISSION_CHANGED)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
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
            text = "Wallpaper ↔ color engine ↔ contextual Now.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        ) {
            Text(
                text = "Add one: Nimbule Context (morphs). Optional: Weather bubble · Clock. Skip stacking Calendar+Music forever.",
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
                    text = if (hasBluetooth) {
                        "Bluetooth allowed — Music Poster shows a lime chip with earbuds and battery when they connect."
                    } else {
                        "Allow Bluetooth so idle Music / Context can show connected earbuds."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!hasBluetooth) {
                    Button(
                        onClick = {
                            bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Allow Bluetooth connect")
                    }
                } else {
                    Button(
                        onClick = {
                            WidgetRefresh.request(context, WidgetRefreshReason.EARBUD_STATUS_REFRESH)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Refresh earbuds status")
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
            MusicWidgetsSection()
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            DynamicWallpaperSection()
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Manual wallpapers — picking one pauses auto day/night until you turn it back on.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                NimbuleWallpaper.pack.filter { it.dayPart == null }.forEach { option ->
                    Button(
                        onClick = {
                            scope.launch(Dispatchers.IO) {
                                WallpaperScheduleStore(context).setManualOverride()
                                val ok = NimbuleWallpaper.apply(context, option)
                                if (ok) {
                                    WidgetRefresh.request(context, WidgetRefreshReason.WALLPAPER_APPLIED)
                                }
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(
                                        context,
                                        if (ok) "${option.title} set (auto paused)"
                                        else "Couldn't set wallpaper",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(option.title)
                    }
                    Text(
                        text = option.blurb,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
                TextButton(
                    onClick = {
                        WidgetRefresh.request(context, WidgetRefreshReason.EXPLICIT_REFRESH_ALL)
                    },
                ) {
                    Text("Refresh all widgets")
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.new_widgets_hint),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = { app.nimbule.widgets.WidgetPin.request(context, app.nimbule.widgets.BusLineReceiver::class.java) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Pin bus") }
                Button(
                    onClick = {
                        context.startActivity(Intent(context, Bus165Activity::class.java))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Open bus list") }
            }
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (hasPhotos) {
                        "Photos allowed — Polaroid shows a random gallery shot (screenshots skipped)."
                    } else {
                        "Allow photos so Polaroid can show a random gallery shot."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!hasPhotos) {
                    Button(
                        onClick = {
                            photosPermissionLauncher.launch(
                                app.nimbule.data.LatestPhotoReader.permissionsToRequest(),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Allow photos") }
                }
                Button(
                    onClick = { app.nimbule.widgets.WidgetPin.request(context, app.nimbule.widgets.PolaroidReceiver::class.java) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Pin Polaroid") }
                Button(
                    onClick = {
                        context.startActivity(Intent(context, PolaroidActivity::class.java))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Open photos") }
                if (hasPhotos) {
                    Button(
                        onClick = {
                            app.nimbule.widgets.PolaroidFastPush.show(context, shuffle = true)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Shuffle Polaroid") }
                }
            }
        }
        Spacer(modifier = Modifier.height(32.dp))
    }
}

@Composable
private fun MusicWidgetsSection() {
  Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      text = "Music widgets",
      fontWeight = FontWeight.Medium,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
      text = stringResource(R.string.music_widgets_pick_hint),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      fontSize = 13.sp,
    )
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
    ) {
      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Music Capsule", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Text(
          stringResource(R.string.widget_music_capsule_description),
          fontSize = 12.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
    ) {
      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Music Vinyl", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Text(
          stringResource(R.string.widget_music_hero_description),
          fontSize = 12.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
    ) {
      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Music Poster", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Text(
          stringResource(R.string.widget_music_poster_description),
          fontSize = 12.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
    ) {
      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Music Rich Banner", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Text(
          stringResource(R.string.widget_music_rich_description),
          fontSize = 12.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun DynamicWallpaperSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { WallpaperScheduleStore(context) }
    var autoOn by remember { mutableStateOf(false) }
    var family by remember { mutableStateOf(WallpaperFamily.HYBRID) }
    var pinnedPart by remember { mutableStateOf(DayPart.SUNSET) }
    val clockPart = remember { DayPartResolver.fromEpoch() }
    val part = if (autoOn) clockPart else pinnedPart
    val slotTitle = remember(family, part) {
        NimbuleWallpaper.byId(family.wallpaperIdFor(part))?.title ?: "—"
    }
    val nextChange = remember { DayPartResolver.nextChangeLabel() }

    LaunchedEffect(Unit) {
        autoOn = store.autoEnabled()
        family = store.family()
        pinnedPart = store.lastAppliedPart() ?: DayPart.SUNSET
    }

    fun previewSlot(p: DayPart) {
        scope.launch(Dispatchers.IO) {
            val ok = WallpaperDayPartEngine.applyPartNow(context, p)
            withContext(Dispatchers.Main) {
                if (ok) {
                    pinnedPart = p
                    autoOn = false
                }
                Toast.makeText(
                    context,
                    if (ok) "${p.label} · ${family.wallpaperIdFor(p)}" else "Couldn't apply",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Wallpaper theme",
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = if (autoOn) {
                "Auto slideshow is on — wallpaper changes at IST day-part boundaries."
            } else {
                "Slideshow is off. Sunset stays put until you turn Auto switch back on."
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Auto switch", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Switch(
                checked = autoOn,
                onCheckedChange = { on ->
                    autoOn = on
                    scope.launch {
                        store.setAutoEnabled(on)
                        if (on) {
                            WallpaperDayPartScheduler.runNow(context, force = true)
                        } else {
                            WallpaperDayPartScheduler.cancel(context)
                        }
                    }
                },
            )
        }
        DayPartTimeline(
            family = family,
            current = part,
            onPreview = ::previewSlot,
        )
        Text(
            text = "Now: ${part.label} · $slotTitle · ${part.glassHint}",
            color = Color(part.accentColor),
            fontSize = 14.sp,
        )
        Text(
            text = if (autoOn) "Next: $nextChange" else "Pinned · no automatic change",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
        )
        Text(
            text = "Theme family",
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
        )
        WallpaperFamily.entries.forEach { f ->
            val selected = f == family
            Surface(
                onClick = {
                    family = f
                    scope.launch {
                        store.setFamily(f)
                        if (autoOn) {
                            WallpaperDayPartScheduler.runNow(context, force = true)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = if (selected) {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f)
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
                },
                border = if (selected) {
                    BorderStroke(1.5.dp, Color(part.accentColor))
                } else {
                    null
                },
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = if (selected) "✓ ${f.label}" else f.label,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = f.blurb,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DayPart.entries.forEach { p ->
                            val accent = Color(p.accentColor)
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(accent),
                            )
                        }
                    }
                }
            }
        }
        Button(
            onClick = {
                scope.launch {
                    val result = WallpaperDayPartEngine.applyCurrentIfNeeded(context, force = true)
                    val msg = when (result) {
                        is WallpaperDayPartEngine.ApplyResult.Applied ->
                            "Set ${result.title} for ${result.part.label}"
                        is WallpaperDayPartEngine.ApplyResult.Unchanged ->
                            "Already on ${result.title}"
                        is WallpaperDayPartEngine.ApplyResult.Failed ->
                            "Couldn't apply ${result.title}"
                        is WallpaperDayPartEngine.ApplyResult.Skipped ->
                            result.reason
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Apply current slot now")
        }
    }
}

@Composable
private fun DayPartTimeline(
    family: WallpaperFamily,
    current: DayPart,
    onPreview: (DayPart) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        DayPart.entries.forEach { p ->
            val accent = Color(p.accentColor)
            val selected = p == current
            val wpTitle = NimbuleWallpaper.byId(family.wallpaperIdFor(p))?.title ?: "—"
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(p.stripColor))
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) accent else Color(0x33FFFFFF),
                        shape = RoundedCornerShape(12.dp),
                    )
                    .clickable { onPreview(p) }
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
                Text(
                    text = p.label,
                    fontSize = 9.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) accent else Color(0xCCF8FAFC),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = wpTitle,
                    fontSize = 8.sp,
                    color = Color(0x99E5E7EB),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
        onPrimary = Color(app.nimbule.data.AlbumArtPalette.inkOn(tones.accent)),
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
