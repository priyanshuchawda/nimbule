package app.nimbule.ui

import android.os.Bundle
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nimbule.data.Bus165Schedule
import app.nimbule.data.BusPlace
import app.nimbule.data.BusPlaceStore
import app.nimbule.data.BusPlaces
import app.nimbule.data.BusRoute
import app.nimbule.data.BusRouteFilterStore
import app.nimbule.data.BusRouteFilters
import app.nimbule.widgets.BusLineFastPush

class Bus165Activity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NimbuleTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    BusPlaceList()
                }
            }
        }
    }
}

private enum class TransitKind { BUS, METRO }

private object BusTimetablePalette {
    val text = Color(0xFFF4F0FA)
    val secondaryText = Color(0xFFD0C9DA)
    val pastText = Color(0xFFAAA3B5)
    val selectedFill = Color(0xFFDCC6FF)
    val selectedText = Color(0xFF241B32)
    val unselectedFill = Color(0xFF30283A)
}

@Composable
private fun BusPlaceList() {
    val context = LocalContext.current
    var place by remember { mutableStateOf(BusPlaceStore.get(context)) }
    var kind by remember { mutableStateOf(TransitKind.BUS) }
    var selectedRouteFilter by remember(place) {
        mutableStateOf(BusRouteFilterStore.get(context, place))
    }
    val now = remember { Bus165Schedule.minutesNow() }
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
    val soonest = nextByLine.values.filterNotNull().minOrNull()
    val listState = rememberLazyListState()

    LaunchedEffect(place) {
        if (!metroHere) kind = TransitKind.BUS
        BusPlaceStore.set(context, place)
        BusLineFastPush.show(context.applicationContext)
    }
    LaunchedEffect(place, kind, activeRouteFilter.id, soonest) {
        val index = soonest?.let { target ->
            rows.indexOfFirst { row ->
                row.minutes == target && nextByLine[row.line] == target
            }
        } ?: 0
        if (index > 0) listState.scrollToItem((index - 1).coerceAtLeast(0))
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 48.dp, bottom = 12.dp)) {
            Text(
                text = if (kind == TransitKind.METRO) "Metro" else "PMPML",
                color = BusTimetablePalette.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            Text(
                text = place.stopName,
                color = BusTimetablePalette.text,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                text = if (kind == TransitKind.BUS) activeRouteFilter.description else routeSubtitle(routes),
                color = BusTimetablePalette.secondaryText,
                fontSize = 13.sp,
                maxLines = 1,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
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
            if (kind == TransitKind.BUS) {
                Text(
                    text = "Filter by bus route",
                    color = BusTimetablePalette.secondaryText,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                        .padding(top = 8.dp),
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
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(rows, key = { "${kind}-${it.line}-${it.destination}-${it.minutes}" }) { row ->
                DepartureRow(
                    line = row.line,
                    to = row.destination,
                    minutes = row.minutes,
                    now = now,
                    isNext = row.minutes == nextByLine[row.line],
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
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(if (compact) 44.dp else 48.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) BusTimetablePalette.selectedFill else BusTimetablePalette.unselectedFill,
        contentColor = when {
            !enabled -> BusTimetablePalette.pastText
            selected -> BusTimetablePalette.selectedText
            else -> BusTimetablePalette.text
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
    else -> routes.joinToString("  ·  ") { "${it.line} → ${it.to}" }
}

@Composable
private fun DepartureRow(
    line: String,
    to: String,
    minutes: Int,
    now: Int,
    isNext: Boolean,
) {
    val past = minutes < now
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = line,
                color = if (past) BusTimetablePalette.pastText else BusTimetablePalette.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = to,
                color = if (past) BusTimetablePalette.pastText else BusTimetablePalette.secondaryText,
                fontSize = 13.sp,
            )
        }
        Text(
            text = Bus165Schedule.formatHm(minutes),
            color = when {
                past -> BusTimetablePalette.pastText
                isNext -> BusTimetablePalette.selectedFill
                else -> BusTimetablePalette.text
            },
            fontSize = 20.sp,
            fontWeight = if (isNext) FontWeight.Medium else FontWeight.Normal,
        )
    }
}
