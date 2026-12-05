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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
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
        enableEdgeToEdge()
        setContent {
            var appearanceMode by remember { mutableStateOf(AppAppearanceMode.read(this@MainActivity)) }
            NimbuleTheme(appearanceMode) {
                NimbuleAppShell(
                    settingsContent = { initialCategory, onCategoryChange, onAppearanceChange ->
                        SettingsHome(initialCategory, onCategoryChange, appearanceMode, onAppearanceChange)
                    },
                    onAppearanceChange = { mode ->
                        AppAppearanceMode.save(this@MainActivity, mode)
                        appearanceMode = mode
                    },
                )
            }
        }
    }

}
private enum class SettingsCategory(val label: String) {
    ACCESS("Access"),
    WIDGETS("Widgets"),
    APPEARANCE("Style"),
}

@Composable
private fun SettingsHome(
    initialCategory: String,
    onCategoryChange: (String) -> Unit,
    appearanceMode: AppAppearanceMode,
    onAppearanceChange: (AppAppearanceMode) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var category by remember(initialCategory) {
        mutableStateOf(SettingsCategory.entries.firstOrNull { it.name == initialCategory } ?: SettingsCategory.ACCESS)
    }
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
    var selectedManualWallpaperId by rememberSaveable { mutableStateOf<String?>(null) }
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
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "SETTINGS",
            fontSize = 12.sp,
            letterSpacing = 1.4.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = "Your preferences",
            fontSize = 30.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = "Control what Nimbule can access and how your widgets behave.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsCategory.entries.forEach { option ->
                Surface(
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).selectable(
                        selected = category == option,
                        role = Role.Tab,
                        onClick = {
                            category = option
                            onCategoryChange(option.name)
                        },
                    ),
                    shape = RoundedCornerShape(15.dp),
                    color = if (category == option) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            option.label,
                            color = if (category == option) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (category == option) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
        if (category == SettingsCategory.ACCESS) {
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
                    text = "Notification access can provide optional message previews and current media details. You can change this at any time in system settings.",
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
                        "Bluetooth is available — music widgets can show connected audio devices when present."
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
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (hasPhotos) "Photo access is available. Nimbule uses it for the Polaroid widget and photo screen."
                    else "Photo access is optional. Grant it only if you want to use Polaroid.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!hasPhotos) {
                    Button(
                        onClick = {
                            photosPermissionLauncher.launch(app.nimbule.data.LatestPhotoReader.permissionsToRequest())
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Choose photo access") }
                }
            }
        }
        }
        if (category == SettingsCategory.WIDGETS) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            MusicWidgetsSection()
        }
        }
        if (category == SettingsCategory.APPEARANCE) {
        AppearancePresetSection(appearanceMode, onAppearanceChange)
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
                    text = "Choose a wallpaper to preview. Your current wallpaper changes only when you apply it.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                NimbuleWallpaper.pack.filter { it.dayPart == null }.forEach { option ->
                    val selected = selectedManualWallpaperId == option.id
                    Surface(
                        modifier = Modifier.fillMaxWidth().selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            onClick = { selectedManualWallpaperId = option.id },
                        ),
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surface,
                        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(option.title, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                            Text(option.blurb, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            if (selected) Text("Selected", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
                        }
                    }
                }
                selectedManualWallpaperId?.let { selectedId ->
                    val option = NimbuleWallpaper.byId(selectedId)
                    if (option != null) {
                        WallpaperAssetPreview(option)
                        Button(
                            onClick = {
                                scope.launch(Dispatchers.IO) {
                                    WallpaperScheduleStore(context).setManualOverride()
                                    val ok = NimbuleWallpaper.apply(context, option)
                                    if (ok) WidgetRefresh.request(context, WidgetRefreshReason.WALLPAPER_APPLIED)
                                    withContext(Dispatchers.Main) {
                                        if (ok) selectedManualWallpaperId = null
                                        Toast.makeText(
                                            context,
                                            if (ok) "${option.title} set (automatic changes paused)"
                                            else "Couldn't set wallpaper",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Apply ${option.title}") }
                    }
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
        }
        if (category == SettingsCategory.WIDGETS) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Add the Bus or Polaroid widget from the gallery. Your launcher confirms placement.",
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
                    text = if (hasPhotos) "Your Polaroid widget can show a recent photo."
                    else "Grant photo access in the Access section to use gallery photos.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
        }
        Spacer(modifier = Modifier.height(32.dp))
    }
}

@Composable
private fun AppearancePresetSection(
    selected: AppAppearanceMode,
    onSelected: (AppAppearanceMode) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("App appearance", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Choose colors for Nimbule. Widget appearance remains independently controlled by your wallpaper.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AppAppearanceMode.entries.forEach { mode ->
            val isSelected = selected == mode
            val swatches = when (mode) {
                AppAppearanceMode.SOFT -> listOf(Color(0xFFF7F0E4), Color(0xFFE9DFCE), Color(0xFF52644B))
                AppAppearanceMode.OBSIDIAN -> listOf(Color(0xFF171A21), Color(0xFF303543), Color(0xFFC8DBA4))
                AppAppearanceMode.ADAPTIVE -> listOf(Color(0xFF20242C), Color(0xFF39434A), Color(0xFFB7D1C2))
            }
            Surface(
                modifier = Modifier.fillMaxWidth().selectable(
                    selected = isSelected,
                    role = Role.RadioButton,
                    onClick = { onSelected(mode) },
                ),
                shape = RoundedCornerShape(20.dp),
                color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surface,
                border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                else null,
            ) {
                Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        swatches.forEach { color ->
                            Box(
                                Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(12.dp)).background(color),
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(mode.label, fontWeight = FontWeight.SemiBold)
                            Text(mode.description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        }
                        if (isSelected) Text("Selected", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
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
    var previewPart by remember { mutableStateOf<DayPart?>(null) }
    val clockPart = remember { DayPartResolver.fromEpoch() }
    val part = if (autoOn) clockPart else pinnedPart
    val selectedPart = previewPart ?: part
    val slotTitle = remember(family, selectedPart) {
        NimbuleWallpaper.byId(family.wallpaperIdFor(selectedPart))?.title ?: "—"
    }
    val nextChange = remember { DayPartResolver.nextChangeLabel() }

    LaunchedEffect(Unit) {
        autoOn = store.autoEnabled()
        family = store.family()
        pinnedPart = store.lastAppliedPart() ?: DayPart.SUNSET
    }

    fun previewSlot(p: DayPart) {
        previewPart = p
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
            current = selectedPart,
            onPreview = ::previewSlot,
        )
        Text(
            text = "${if (previewPart == null) "Current" else "Preview"}: ${selectedPart.label} · $slotTitle · ${selectedPart.glassHint}",
            color = Color(selectedPart.accentColor),
            fontSize = 14.sp,
        )
        NimbuleWallpaper.byId(family.wallpaperIdFor(selectedPart))?.let { option ->
            WallpaperAssetPreview(option)
        }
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
                modifier = Modifier.fillMaxWidth().selectable(
                    selected = selected,
                    role = Role.RadioButton,
                    onClick = {
                    family = f
                    scope.launch {
                        store.setFamily(f)
                    }
                    },
                ),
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
                    val ok = WallpaperDayPartEngine.applyPartNow(context, selectedPart)
                    val msg = if (ok) {
                        pinnedPart = selectedPart
                        autoOn = false
                        previewPart = null
                        "Set ${selectedPart.label} · ${family.wallpaperIdFor(selectedPart)}"
                    } else {
                        "Couldn't apply ${selectedPart.label}"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Apply ${selectedPart.label} wallpaper")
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
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(p.stripColor))
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) accent else Color(0x33FFFFFF),
                        shape = RoundedCornerShape(12.dp),
                    )
                    .selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = { onPreview(p) },
                    )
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
