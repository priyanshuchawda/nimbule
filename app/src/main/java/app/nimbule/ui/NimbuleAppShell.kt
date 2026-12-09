package app.nimbule.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.nimbule.data.Bus165Schedule
import app.nimbule.data.BusPlaceStore
import app.nimbule.data.BusPlaces
import app.nimbule.widgets.BusLineReceiver
import app.nimbule.widgets.GlanceCapsuleReceiver
import app.nimbule.widgets.MusicCardReceiver
import app.nimbule.widgets.MusicHeroReceiver
import app.nimbule.widgets.MusicPosterReceiver
import app.nimbule.widgets.MusicRichReceiver
import app.nimbule.widgets.NowWidgetReceiver
import app.nimbule.widgets.PolaroidReceiver
import app.nimbule.widgets.ScallopClockReceiver
import app.nimbule.widgets.WeatherBubbleReceiver
import app.nimbule.widgets.WidgetPin
import kotlinx.coroutines.delay

private enum class AppDestination(val title: String, val glyph: String) {
    HOME("Home", "⌂"),
    WIDGETS("Widgets", "▦"),
    SETTINGS("Settings", "⚙"),
}

@Composable
fun NimbuleAppShell(
    settingsContent: @Composable (String, (String) -> Unit, (AppAppearanceMode) -> Unit) -> Unit,
    onAppearanceChange: (AppAppearanceMode) -> Unit,
) {
    var destination by rememberSaveable { mutableStateOf(AppDestination.HOME) }
    var settingsCategory by rememberSaveable { mutableStateOf("ACCESS") }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                AppDestination.entries.forEach { item ->
                    NavigationBarItem(
                        selected = destination == item,
                        onClick = { destination = item },
                        icon = {
                            Text(
                                item.glyph,
                                fontSize = 21.sp,
                                color = if (destination == item) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        label = { Text(item.title) },
                    )
                }
            }
        },
    ) { innerPadding ->
        when (destination) {
            AppDestination.HOME -> HomeScreen(
                contentPadding = innerPadding,
                openWidgets = { destination = AppDestination.WIDGETS },
                openSettings = { destination = AppDestination.SETTINGS },
                openAppearance = {
                    settingsCategory = "APPEARANCE"
                    destination = AppDestination.SETTINGS
                },
            )
            AppDestination.WIDGETS -> WidgetGalleryScreen(contentPadding = innerPadding)
            AppDestination.SETTINGS -> Box(
                Modifier.fillMaxSize().padding(innerPadding),
            ) {
                settingsContent(settingsCategory, { settingsCategory = it }, onAppearanceChange)
            }
        }
    }
}

@Composable
private fun HomeScreen(
    contentPadding: PaddingValues,
    openWidgets: () -> Unit,
    openSettings: () -> Unit,
    openAppearance: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var placedCount by rememberSaveable { mutableIntStateOf(0) }
    var now by rememberSaveable { mutableIntStateOf(Bus165Schedule.minutesNow()) }

    LaunchedEffect(lifecycleOwner, context) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            placedCount = widgetCatalog.sumOf { item ->
                AppWidgetManager.getInstance(context)
                    .getAppWidgetIds(ComponentName(context, item.receiver)).size
            }
            while (true) {
                now = Bus165Schedule.minutesNow()
                val wait = (60_000L - (System.currentTimeMillis() % 60_000L)).coerceAtLeast(1L)
                delay(wait)
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding)
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Eyebrow("YOUR PERSONAL SPACE")
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Nimbule", Modifier.weight(1f), fontSize = 32.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Surface(
                        Modifier.clickable {
                            context.startActivity(android.content.Intent(context, PuneMetroNetworkActivity::class.java))
                        },
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = .68f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Row(Modifier.padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("⌖", color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 16.sp)
                            Text("Full map", color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
                Text("Make your home yours.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            Modifier.size(48.dp).clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("▦", color = MaterialTheme.colorScheme.onPrimary, fontSize = 24.sp)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Your home screen", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                            Text("$placedCount widgets placed", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Button(onClick = openWidgets, modifier = Modifier.fillMaxWidth()) {
                        Text("Explore widgets  →")
                    }
                }
            }
        }
        item {
            SectionTitle("A quick look")
            Spacer(Modifier.height(10.dp))
            TransitSummaryCard(now = now)
        }
        item {
            SectionTitle("Quick access")
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickAccessCard("Transit", "Next departures", "↗", Modifier.weight(1f)) {
                        context.startActivity(android.content.Intent(context, Bus165Activity::class.java))
                    }
                    QuickAccessCard("Appearance", "Wallpaper and style", "◉", Modifier.weight(1f), openAppearance)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickAccessCard("Photos", "Your Polaroid", "▧", Modifier.weight(1f)) {
                        context.startActivity(android.content.Intent(context, PolaroidActivity::class.java))
                    }
                    QuickAccessCard("Settings", "Access and privacy", "⚙", Modifier.weight(1f), openSettings)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickAccessCard("Metro map", "Train estimates", "↗", Modifier.weight(1f)) {
                        context.startActivity(android.content.Intent(context, MetroMapActivity::class.java))
                    }
                    QuickAccessCard("Full Metro map", "Pune network", "⌖", Modifier.weight(1f)) {
                        context.startActivity(android.content.Intent(context, PuneMetroNetworkActivity::class.java))
                    }
                }
                QuickAccessCard("Bus map", "Offline estimates · live option", "↗", Modifier.fillMaxWidth()) {
                    context.startActivity(android.content.Intent(context, PmpmlBusMapActivity::class.java))
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = openSettings).padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Your privacy, your choice", fontWeight = FontWeight.SemiBold)
                        Text("Review permissions whenever you need.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                    Text("→", color = MaterialTheme.colorScheme.primary, fontSize = 22.sp)
                }
            }
        }
    }
}

@Composable
private fun TransitSummaryCard(now: Int) {
    val context = LocalContext.current
    val place = BusPlaceStore.get(context)
    val snapshot = BusPlaces.glance(place, now)
    val next = snapshot.lines.filterNot { it.doneToday }.minByOrNull { it.nextMinutes }
    Surface(
        modifier = Modifier.fillMaxWidth().clickable {
            context.startActivity(android.content.Intent(context, Bus165Activity::class.java))
        },
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Eyebrow("${place.title.uppercase()} · TRANSIT")
                Text("›", fontSize = 24.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (next != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        BusPlaces.displayLine(next.line),
                        modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary).padding(horizontal = 10.dp, vertical = 5.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(next.shortTo, Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(snapshot.nextCountdownLabel, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Text("No more departures today", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val metro = BusPlaces.metroRoutes(place).firstOrNull()?.let { route ->
                route.departures.firstOrNull { it >= now }?.let { route to it }
            }
            if (metro != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("◉  ${BusPlaces.displayLine(metro.first.line)} · ${metro.first.to}", color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(Bus165Schedule.formatHm(metro.second), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun QuickAccessCard(title: String, subtitle: String, glyph: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.heightIn(min = 156.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.fillMaxSize().padding(15.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(glyph, color = MaterialTheme.colorScheme.tertiary, fontSize = 22.sp)
            Column {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private data class WidgetCatalogItem(
    val name: String,
    val description: String,
    val group: String,
    val glyph: String,
    val receiver: Class<*>,
)

private val widgetCatalog = listOf(
    WidgetCatalogItem("Context", "A compact glance at the day", "Context", "◉", GlanceCapsuleReceiver::class.java),
    WidgetCatalogItem("Now", "Weather and upcoming context", "Context", "✦", NowWidgetReceiver::class.java),
    WidgetCatalogItem("Transit", "Bus and Metro departures", "Transit", "↗", BusLineReceiver::class.java),
    WidgetCatalogItem("Clock", "Scalloped analog clock", "Clock", "◷", ScallopClockReceiver::class.java),
    WidgetCatalogItem("Music Card", "Compact playback controls", "Music", "♫", MusicCardReceiver::class.java),
    WidgetCatalogItem("Music Vinyl", "Large artwork and controls", "Music", "◉", MusicHeroReceiver::class.java),
    WidgetCatalogItem("Music Poster", "Artwork-led player", "Music", "▧", MusicPosterReceiver::class.java),
    WidgetCatalogItem("Music Rich", "Detailed player banner", "Music", "♫", MusicRichReceiver::class.java),
    WidgetCatalogItem("Polaroid", "A photo from your gallery", "Photos", "▧", PolaroidReceiver::class.java),
    WidgetCatalogItem("Weather", "A small local forecast", "Weather", "☼", WeatherBubbleReceiver::class.java),
)

@Composable
private fun WidgetGalleryScreen(contentPadding: PaddingValues) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshEpoch by rememberSaveable { mutableIntStateOf(0) }
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshEpoch++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding)
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Eyebrow("MAKE IT YOURS")
                Text("Your widgets", fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
                Text("Choose a widget, then add it from your launcher.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        widgetCatalog.groupBy { it.group }.forEach { (group, groupItems) ->
            item(key = "group-$group") { SectionTitle(group) }
            items(groupItems, key = { it.name }) { catalogItem -> WidgetCatalogCard(catalogItem, refreshEpoch) }
        }
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Text(
                    "To place a widget, choose Add. Your launcher will confirm where it goes.",
                    Modifier.fillMaxWidth().padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

@Composable
private fun WidgetCatalogCard(item: WidgetCatalogItem, refreshEpoch: Int) {
    val context = LocalContext.current
    val count = remember(item, refreshEpoch) {
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, item.receiver)).size
    }
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
        Row(
            Modifier.fillMaxWidth().padding(15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) { Text(item.glyph, color = MaterialTheme.colorScheme.primary, fontSize = 22.sp) }
            Column(Modifier.weight(1f)) {
                Text(item.name, fontWeight = FontWeight.SemiBold)
                Text(item.description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                Text(if (count == 0) "Not on your home screen" else "$count placed", color = MaterialTheme.colorScheme.tertiary, fontSize = 11.sp)
            }
            Button(onClick = {
                if (!WidgetPin.request(context, item.receiver)) {
                    Toast.makeText(context, "Open your launcher's Widgets list to add ${item.name}.", Toast.LENGTH_LONG).show()
                }
            }) { Text("Add") }
        }
    }
}

@Composable
private fun Eyebrow(text: String) {
    Text(text, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
}
