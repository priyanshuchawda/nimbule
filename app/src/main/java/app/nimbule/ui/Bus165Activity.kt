package app.nimbule.ui

import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.nimbule.data.BusDeparture
import app.nimbule.data.BusDepartureCountdown
import app.nimbule.data.Bus165Schedule
import app.nimbule.data.BusPlace
import app.nimbule.data.BusPlaceStore
import app.nimbule.data.BusPlaces
import app.nimbule.data.BusRoute
import app.nimbule.data.BusRouteFilterStore
import app.nimbule.data.BusRouteFilters
import app.nimbule.data.MetroAqua
import app.nimbule.data.NimbuleTime
import app.nimbule.widgets.BusLineFastPush
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class Bus165Activity : ComponentActivity() {
    private var nowMinutes by mutableIntStateOf(Bus165Schedule.minutesNow())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    nowMinutes = Bus165Schedule.minutesNow()
                    val waitMs = (NimbuleTime.nextMinuteEpochMs() - System.currentTimeMillis())
                        .coerceAtLeast(1L)
                    delay(waitMs)
                }
            }
        }
        setContent {
            NimbuleTheme(AppAppearanceMode.read(this@Bus165Activity)) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    BusPlaceList(now = nowMinutes)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        nowMinutes = Bus165Schedule.minutesNow()
    }
}

private enum class TransitKind { BUS, METRO }

private object BusTimetablePalette {
    val text = Color(0xFFF4EFE7)
    val secondaryText = Color(0xFFC3C6D0)
    val pastText = Color(0xFF9299A5)
    val selectedFill = Color(0xFFC8DBA4)
    val selectedText = Color(0xFF263126)
    val unselectedFill = Color(0xFF303543)
}

@Composable
private fun BusPlaceList(now: Int) {
    val context = LocalContext.current
    var place by remember { mutableStateOf(BusPlaceStore.get(context)) }
    var kind by remember { mutableStateOf(TransitKind.BUS) }
    var selectedRouteFilter by remember(place) {
        mutableStateOf(BusRouteFilterStore.get(context, place))
    }
    val metroHere = BusPlaces.metroRoutes(place).isNotEmpty()
    val availableRoutes = if (kind == TransitKind.METRO) {
        BusPlaces.metroRoutes(place)
    } else {
        BusPlaces.busRoutes(place)
    }
    val routeFilterOptions = remember(availableRoutes) { BusRouteFilters.options(availableRoutes) }
    val activeRouteFilter = routeFilterOptions.firstOrNull { it.id == selectedRouteFilter }
        ?: routeFilterOptions.first()
    val routes = if (kind == TransitKind.BUS) {
        BusRouteFilters.filteredRoutes(availableRoutes, activeRouteFilter.id)
    } else {
        availableRoutes
    }
    val rows = remember(place, kind, activeRouteFilter.id) {
        BusRouteFilters.departures(routes)
    }
    val nextByLine = remember(place, kind, activeRouteFilter.id, now) {
        routes.associate { route ->
            route.line to BusPlaces.upcoming(route, now, 1).firstOrNull()
        }
    }
    val nextDeparture = remember(rows, nextByLine) {
        BusRouteFilters.nextDeparture(rows, nextByLine)
    }
    val listState = rememberLazyListState()

    LaunchedEffect(place) {
        if (!metroHere) kind = TransitKind.BUS
        if (BusPlaceStore.get(context) != place) {
            BusPlaceStore.set(context, place)
            BusLineFastPush.show(context.applicationContext)
        }
    }
    LaunchedEffect(place, kind, activeRouteFilter.id) {
        if (rows.isNotEmpty()) {
            listState.scrollToItem(BusRouteFilters.scrollStartIndex(rows, nextByLine))
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.size(44.dp).clickable { (context as? android.app.Activity)?.finish() },
                    shape = RoundedCornerShape(15.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("‹", color = MaterialTheme.colorScheme.onSurface, fontSize = 28.sp)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "TRANSIT",
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.2.sp,
                    )
                    Text("Scheduled departures", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
            }
            Text(
                text = place.stopName,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
            )
            Text(
                text = if (kind == TransitKind.BUS) activeRouteFilter.description else routeSubtitle(routes),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                maxLines = 2,
                modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BusPlace.entries.forEach { option ->
                    BusChoiceButton(
                        selected = place == option,
                        onClick = { place = option },
                        label = option.title,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (kind == TransitKind.BUS && BusRouteFilters.shouldShowFilters(availableRoutes)) {
                Text(
                    text = "Filter by bus route",
                    color = BusTimetablePalette.secondaryText,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    routeFilterOptions.forEach { option ->
                        BusChoiceButton(
                            selected = activeRouteFilter.id == option.id,
                            onClick = {
                                selectedRouteFilter = option.id
                                BusRouteFilterStore.set(context, place, option.id)
                            },
                            label = option.label,
                            modifier = Modifier.weight(1f),
                            compact = true,
                        )
                    }
                }
            }
            if (metroHere || kind == TransitKind.METRO) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BusChoiceButton(
                        selected = kind == TransitKind.BUS,
                        onClick = { kind = TransitKind.BUS },
                        label = "Bus",
                        modifier = Modifier.weight(1f),
                    )
                    BusChoiceButton(
                        selected = kind == TransitKind.METRO,
                        onClick = { kind = TransitKind.METRO },
                        enabled = metroHere,
                        label = "Metro",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        if (kind == TransitKind.BUS) {
            if (nextDeparture != null) {
                NextDepartureCard(
                    departure = nextDeparture,
                    now = now,
                    title = "NEXT SCHEDULED BUS",
                    modifier = Modifier.padding(horizontal = 20.dp),
                    onClick = { openDeparture(context, place, nextDeparture, now) },
                )
            } else if (rows.isNotEmpty()) {
                Text(
                    text = "No more scheduled departures today",
                    color = BusTimetablePalette.secondaryText,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
        } else if (nextDeparture != null) {
            NextDepartureCard(
                departure = nextDeparture,
                now = now,
                title = "NEXT SCHEDULED METRO",
                modifier = Modifier.padding(horizontal = 20.dp),
                onClick = { openDeparture(context, place, nextDeparture, now) },
            )
        }
        val displayedRows = remember(rows, nextDeparture) { rows.filterNot { it == nextDeparture } }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(displayedRows, key = { "${kind}-${it.line}-${it.destination}-${it.minutes}" }) { row ->
                DepartureRow(
                    line = row.line,
                    to = row.destination,
                    minutes = row.minutes,
                    now = now,
                    isNext = row == nextDeparture,
                    onClick = { openDeparture(context, place, row, now) },
                )
            }
        }
    }
}

@Composable
private fun BusChoiceButton(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    enabled: Boolean = true,
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .selectable(
                selected = selected,
                onClick = onClick,
                enabled = enabled,
                role = Role.RadioButton,
            ),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = when {
            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
            selected -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.onSurface
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (compact) 3.dp else 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                fontSize = if (compact) 12.sp else 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private fun routeSubtitle(routes: List<BusRoute>): String = when {
    routes.isEmpty() -> "no times here"
    routes.size == 1 -> "towards ${routes.first().to}"
    else -> routes.joinToString("  ·  ") { "${BusPlaces.displayLine(it.line)} → ${it.to}" }
}

@Composable
private fun NextDepartureCard(
    departure: BusDeparture,
    now: Int,
    title: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier
            .clickable(onClick = onClick)
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 8.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
                Text(BusPlaces.displayLine(departure.line), color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(departure.destination, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(Bus165Schedule.formatHm(departure.minutes), color = MaterialTheme.colorScheme.primary, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
                Text(BusDepartureCountdown.label(departure.minutes, now), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun DepartureRow(
    line: String,
    to: String,
    minutes: Int,
    now: Int,
    isNext: Boolean,
    onClick: () -> Unit,
) {
    val past = minutes < now
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = BusPlaces.displayLine(line),
                    color = if (past) BusTimetablePalette.pastText else MaterialTheme.colorScheme.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = to,
                    color = if (past) BusTimetablePalette.pastText else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = Bus165Schedule.formatHm(minutes),
                    color = when {
                        past -> BusTimetablePalette.pastText
                        isNext -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    fontSize = 19.sp,
                    fontWeight = if (isNext) FontWeight.Medium else FontWeight.SemiBold,
                )
                Text(
                    text = BusDepartureCountdown.label(minutes, now),
                    color = if (past) BusTimetablePalette.pastText else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

private fun openDeparture(context: android.content.Context, place: BusPlace, departure: BusDeparture, nowMinutes: Int) {
    // Departures passed less than two hours ago may still be in service; older times
    // in the daily timetable refer to their next-day occurrence.
    val serviceDayOffset = if (departure.minutes < nowMinutes && nowMinutes - departure.minutes > 120) 1 else 0
    val serviceDate = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"))
        .plusDays(serviceDayOffset.toLong())
    val metro = departure.line.equals(MetroAqua.LINE, ignoreCase = true)
    val boardingStop = if (!metro) place.stopName else when (place) {
        BusPlace.HOME -> "Ramwadi"
        BusPlace.MANAPA -> "District Court"
        BusPlace.RAMWADI -> place.stopName
    }
    val target = if (metro) MetroMapActivity::class.java else PmpmlBusMapActivity::class.java
    context.startActivity(Intent(context, target).apply {
        putExtra("transit_selection_mode", if (metro) "metro" else "bus")
        putExtra("transit_selection_route", departure.line)
        putExtra("transit_selection_stop", boardingStop)
        putExtra("transit_selection_destination", departure.destination)
        putExtra("transit_selection_minutes", departure.minutes)
        putExtra("transit_selection_service_day", serviceDate.toEpochDay())
    })
}
