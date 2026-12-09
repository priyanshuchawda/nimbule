package app.nimbule.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.nimbule.data.PmpmlLiveBus
import app.nimbule.data.PmpmlLiveScheduleMatch
import app.nimbule.data.PmpmlLiveScheduleMatcher
import app.nimbule.data.PmpmlMatchConfidence
import app.nimbule.data.PmpmlDirectionSchedule
import app.nimbule.data.PmpmlLiveDataSource
import app.nimbule.data.PmpmlOfflineBusEstimator
import app.nimbule.data.PmpmlMapPoint
import app.nimbule.data.PmpmlMapRoute
import app.nimbule.data.PmpmlMapStop
import app.nimbule.data.PmpmlRouteCatalogEntry
import app.nimbule.data.PmpmlRouteCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

class PmpmlBusMapActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NimbuleTheme(AppAppearanceMode.read(this)) {
                PmpmlBusMapScreen(onBack = ::finish)
            }
        }
    }
}

private val busMapBackground = Color(0xFF141C23)
private val busMapSurface = Color(0xFF1D2730)
private val busMapText = Color(0xFFF1F5F9)
private val busMapMuted = Color(0xFF9AA8B4)
private val bus165Color = Color(0xFF53D4AC)
private val bus133aColor = Color(0xFFFFBD61)
private val BUS_REFRESH_INTERVAL_MS = 30_000L
private val BUS_STALE_AFTER_SECONDS = 120L

private fun busLineColor(routeNumber: String) = if (routeNumber == "165") bus165Color else bus133aColor

@Composable
private fun PmpmlBusMapScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var liveEnabled by rememberSaveable { mutableStateOf(false) }
    var routes by remember { mutableStateOf<List<PmpmlMapRoute>>(emptyList()) }
    var localSchedules by remember { mutableStateOf<List<PmpmlDirectionSchedule>>(emptyList()) }
    val selectedTripByVehicle = remember { mutableStateMapOf<String, String>() }
    var routeCatalog by remember { mutableStateOf<List<PmpmlRouteCatalogEntry>>(emptyList()) }
    var dynamicRoutes by remember { mutableStateOf<List<PmpmlMapRoute>>(emptyList()) }
    var buses by remember { mutableStateOf<List<PmpmlLiveBus>>(emptyList()) }
    var selectedRoute by rememberSaveable { mutableStateOf("all") }
    var selectedOtherRouteNumber by rememberSaveable { mutableStateOf<String?>(null) }
    var routeSearch by rememberSaveable { mutableStateOf("") }
    var selectedBusKey by remember { mutableStateOf<String?>(null) }
    var expanded by rememberSaveable { mutableStateOf(true) }
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var mapSize by remember { mutableStateOf(Size.Zero) }
    var updatedAt by remember { mutableStateOf<Long?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var catalogLoading by remember { mutableStateOf(false) }
    var catalogError by remember { mutableStateOf<String?>(null) }
    var selectedRouteLoading by remember { mutableStateOf(false) }

    LaunchedEffect(context) {
        loading = true
        try {
            val loaded = withContext(Dispatchers.IO) { PmpmlLiveDataSource.loadBundledRoutes(context) }
            routes = loaded
            localSchedules = withContext(Dispatchers.IO) { PmpmlOfflineBusEstimator.schedulesForDetails(context) }
        } catch (failure: Exception) {
            error = failure.message?.take(120) ?: "Offline bus map could not be loaded"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(lifecycleOwner, liveEnabled, selectedRoute) {
        if (!liveEnabled || selectedRoute != "other") return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            catalogLoading = true
            catalogError = null
            try {
                routeCatalog = withContext(Dispatchers.IO) { PmpmlLiveDataSource.loadRouteCatalog(context) }
            } catch (failure: Exception) {
                catalogError = failure.message?.take(120) ?: "Route catalogue could not be loaded"
            } finally {
                catalogLoading = false
            }
        }
    }

    LaunchedEffect(lifecycleOwner, liveEnabled, selectedRoute, selectedOtherRouteNumber, routeCatalog) {
        val routeNumber = selectedOtherRouteNumber
        if (!liveEnabled || selectedRoute != "other" || routeNumber == null || routeCatalog.isEmpty()) {
            dynamicRoutes = emptyList()
            selectedRouteLoading = false
            return@LaunchedEffect
        }
        val variants = routeCatalog.filter { it.routeNumber == routeNumber }
        if (variants.isEmpty()) {
            dynamicRoutes = emptyList()
            catalogError = "Route $routeNumber is no longer in the catalogue. Search again."
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            selectedRouteLoading = true
            catalogError = null
            try {
                val details = withContext(Dispatchers.IO) {
                    variants.map(PmpmlLiveDataSource::loadRouteDetails)
                }
                dynamicRoutes = details
            } catch (failure: Exception) {
                catalogError = failure.message?.take(120) ?: "Route details could not be loaded"
            } finally {
                selectedRouteLoading = false
            }
        }
    }

    val visibleRoutes = remember(routes, dynamicRoutes, selectedRoute, selectedOtherRouteNumber) {
        when (selectedRoute) {
            "all" -> routes.filter { it.routeNumber == "165" || it.routeNumber == "133A" }
            "other" -> dynamicRoutes.filter { it.routeNumber == selectedOtherRouteNumber }
            else -> routes.filter { it.routeNumber == selectedRoute }
        }
    }
    val liveRouteNumbersById = remember(routes, routeCatalog, selectedRoute, selectedOtherRouteNumber) {
        if (selectedRoute == "other") {
            PmpmlRouteCatalog.routeNumbersById(routeCatalog, selectedOtherRouteNumber.orEmpty())
        } else {
            routes.filter {
                (selectedRoute == "all" && it.routeNumber in setOf("165", "133A")) || it.routeNumber == selectedRoute
            }.associate { it.routeId to it.routeNumber }
        }
    }
    val offlineVisibleRoutes = remember(routes, selectedRoute) {
        routes.filter {
            selectedRoute != "other" &&
                ((selectedRoute == "all" && it.routeNumber in setOf("165", "133A")) || it.routeNumber == selectedRoute)
        }
    }
    val visibleBuses = remember(buses, selectedRoute, selectedOtherRouteNumber) {
        when (selectedRoute) {
            "all" -> buses.filter { it.routeNumber == "165" || it.routeNumber == "133A" }
            "other" -> buses.filter { it.routeNumber == selectedOtherRouteNumber }
            else -> buses.filter { it.routeNumber == selectedRoute }
        }
    }

    LaunchedEffect(lifecycleOwner, liveEnabled, offlineVisibleRoutes, liveRouteNumbersById) {
        if (routes.isEmpty()) return@LaunchedEffect
        if (liveEnabled && liveRouteNumbersById.isEmpty()) {
            buses = emptyList()
            updatedAt = null
            error = null
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                if (liveEnabled) {
                    error = null
                    try {
                        val snapshot = withContext(Dispatchers.IO) {
                            PmpmlLiveDataSource.loadLiveSnapshot(liveRouteNumbersById)
                        }
                        buses = snapshot.buses
                        updatedAt = System.currentTimeMillis() / 1_000L
                    } catch (failure: Exception) {
                        error = failure.message?.take(120) ?: "Live data could not be refreshed"
                    }
                } else {
                    buses = withContext(Dispatchers.Default) {
                        PmpmlOfflineBusEstimator.estimate(context, offlineVisibleRoutes)
                    }
                    updatedAt = System.currentTimeMillis() / 1_000L
                    error = null
                }
                delay(if (liveEnabled) BUS_REFRESH_INTERVAL_MS else 1_000L)
            }
        }
    }
    val selectedBus = visibleBuses.firstOrNull { it.entityKey == selectedBusKey }
    val selectedScheduleMatch = remember(selectedBus, visibleRoutes, localSchedules, selectedTripByVehicle[selectedBus?.entityKey]) {
        selectedBus?.takeIf { liveEnabled && it.routeNumber in setOf("165", "133A") }?.let { bus ->
            visibleRoutes.firstOrNull { it.routeId == bus.routeId }?.let { route ->
                PmpmlLiveScheduleMatcher.match(
                    bus = bus,
                    route = route,
                    schedules = localSchedules,
                    nowEpochSeconds = System.currentTimeMillis() / 1_000L,
                    preferredTripId = selectedTripByVehicle[bus.entityKey],
                )
            }
        }
    }
    LaunchedEffect(selectedBus?.entityKey, selectedScheduleMatch?.tripId, selectedScheduleMatch?.confidence) {
        if (selectedBus != null && selectedScheduleMatch?.confidence != null && selectedScheduleMatch.confidence != PmpmlMatchConfidence.NONE) {
            selectedTripByVehicle[selectedBus.entityKey] = selectedScheduleMatch.tripId
        }
    }
    val projection = remember(visibleRoutes) { BusMapProjection.create(visibleRoutes) }
    val matchingRouteNumbers = remember(routeCatalog, routeSearch) {
        PmpmlRouteCatalog.matchingRouteNumbers(routeCatalog, routeSearch)
    }
    val detailRouteNumbers = when (selectedRoute) {
        "all" -> listOf("165", "133A")
        "other" -> listOfNotNull(selectedOtherRouteNumber)
        else -> listOf(selectedRoute)
    }
    val touchRadius = with(LocalDensity.current) { 26.dp.toPx() }

    fun zoomAround(factor: Float, focus: Offset) {
        val nextZoom = (zoom * factor).coerceIn(1f, 16f)
        val applied = nextZoom / zoom
        val center = Offset(mapSize.width / 2f, mapSize.height / 2f)
        pan = focus - center - (focus - center - pan) * applied
        zoom = nextZoom
    }

    Column(
        Modifier.fillMaxSize().background(busMapBackground).safeDrawingPadding()
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        BusMapToolbar(onBack = onBack)
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(if (liveEnabled) "Live tracking" else "Offline schedule estimates", color = if (liveEnabled) bus165Color else busMapText, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(if (liveEnabled) "On" else "Off", color = busMapMuted, fontSize = 12.sp)
            Switch(checked = liveEnabled, onCheckedChange = { enabled ->
                liveEnabled = enabled
                if (!enabled) {
                    if (selectedRoute == "other") {
                        selectedRoute = "all"
                        selectedOtherRouteNumber = null
                        routeSearch = ""
                        dynamicRoutes = emptyList()
                    }
                    selectedBusKey = null
                    buses = emptyList()
                    error = null
                }
            })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            val routeFilters = buildList {
                add("all" to "All routes")
                add("165" to "165")
                add("133A" to "133A")
                if (liveEnabled) add("other" to "Others")
            }
            routeFilters.forEach { (key, label) ->
                BusRouteFilter(label, key, selectedRoute == key, Modifier.weight(1f)) {
                    selectedRoute = key
                    if (key != "other") {
                        selectedOtherRouteNumber = null
                        routeSearch = ""
                        dynamicRoutes = emptyList()
                    } else {
                        selectedOtherRouteNumber = null
                        routeSearch = ""
                    }
                    selectedBusKey = null
                    expanded = false
                    zoom = 1f
                    pan = Offset.Zero
                }
            }
        }
        if (selectedRoute == "other" && liveEnabled) {
            Spacer(Modifier.height(7.dp))
            OutlinedTextField(
                value = routeSearch,
                onValueChange = { value ->
                    routeSearch = value
                    if (selectedOtherRouteNumber != null && normalizeRouteNumber(value) != normalizeRouteNumber(selectedOtherRouteNumber.orEmpty())) {
                        selectedOtherRouteNumber = null
                        dynamicRoutes = emptyList()
                        selectedBusKey = null
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Search bus number…", color = busMapMuted) },
                leadingIcon = { Text("⌕", color = busMapMuted, fontSize = 20.sp) },
                trailingIcon = if (routeSearch.isNotEmpty()) ({
                    Text("×", Modifier.clickable {
                        routeSearch = ""
                        selectedOtherRouteNumber = null
                        dynamicRoutes = emptyList()
                        selectedBusKey = null
                    }.padding(horizontal = 8.dp), color = busMapMuted, fontSize = 20.sp)
                }) else null,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = busMapText,
                    unfocusedTextColor = busMapText,
                    focusedBorderColor = bus165Color,
                    unfocusedBorderColor = busMapMuted.copy(alpha = .35f),
                    cursorColor = bus165Color,
                ),
            )
            when {
                catalogLoading -> Text("Loading route list…", Modifier.padding(start = 4.dp, top = 4.dp), color = busMapMuted, fontSize = 11.sp)
                catalogError != null -> Text(catalogError.orEmpty(), Modifier.padding(start = 4.dp, top = 4.dp), color = bus133aColor, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                selectedOtherRouteNumber != null && selectedRouteLoading -> Text("Loading Route $selectedOtherRouteNumber details…", Modifier.padding(start = 4.dp, top = 4.dp), color = busMapMuted, fontSize = 11.sp)
                matchingRouteNumbers.isNotEmpty() && selectedOtherRouteNumber == null -> Column(
                    Modifier.fillMaxWidth().heightIn(max = 185.dp).padding(top = 4.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    matchingRouteNumbers.forEach { number ->
                        val variants = routeCatalog.filter { it.routeNumber == number }
                        val endpoints = variants.firstOrNull()?.let { "${it.origin} ↔ ${it.destination}" }.orEmpty()
                        Surface(
                            Modifier.fillMaxWidth().clickable {
                                selectedOtherRouteNumber = number
                                routeSearch = number
                                selectedBusKey = null
                                dynamicRoutes = emptyList()
                                expanded = false
                                zoom = 1f
                                pan = Offset.Zero
                            },
                            shape = RoundedCornerShape(11.dp),
                            color = busMapSurface,
                        ) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(number, color = busMapText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(end = 12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(endpoints, color = busMapMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${variants.size} direction${if (variants.size == 1) "" else "s"} · view live buses", color = busMapMuted, fontSize = 10.sp)
                                }
                                Text("›", color = busMapMuted, fontSize = 20.sp)
                            }
                        }
                    }
                }
                routeSearch.isNotBlank() -> Text("No matching PMPML route number.", Modifier.padding(start = 4.dp, top = 4.dp), color = busMapMuted, fontSize = 11.sp)
                routeCatalog.isNotEmpty() -> Text("${routeCatalog.map(PmpmlRouteCatalogEntry::routeNumber).distinct().size} routes available · enter a number to search", Modifier.padding(start = 4.dp, top = 4.dp), color = busMapMuted, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(7.dp))

        if (visibleRoutes.isEmpty()) {
            Box(
                Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(busMapBackground),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    when {
                        selectedRoute == "other" && selectedOtherRouteNumber == null -> "Search for a route number, then select it to see only its directions and buses."
                        selectedRoute == "other" && selectedRouteLoading -> "Loading Route $selectedOtherRouteNumber…"
                        selectedRoute == "other" && catalogError != null -> catalogError.orEmpty()
                        loading -> "Loading route map…"
                        !liveEnabled -> "Offline timetables for Routes 165 and 133A could not be loaded."
                        else -> error ?: "Route map is unavailable. Check your connection and retry."
                    },
                    Modifier.padding(24.dp), color = busMapMuted,
                )
            }
        } else {
            BusMapCanvas(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                routes = visibleRoutes,
                buses = visibleBuses,
                liveEnabled = liveEnabled,
                selectedBusKey = selectedBusKey,
                projection = projection,
                zoom = zoom,
                pan = pan,
                onSizeChanged = { mapSize = Size(it.width.toFloat(), it.height.toFloat()) },
                onTransform = { factor, centroid, delta -> zoomAround(factor, centroid); pan += delta },
                onZoomBy = { factor -> zoomAround(factor, Offset(mapSize.width / 2f, mapSize.height / 2f)) },
                onReset = { zoom = 1f; pan = Offset.Zero },
                onTap = { point ->
                    val nearest = visibleBuses.map { bus ->
                        bus to distance(projection.screen(PmpmlMapPoint(bus.latitude, bus.longitude), zoom, pan, mapSize), point)
                    }.minByOrNull { it.second }
                    selectedBusKey = nearest?.takeIf { it.second <= touchRadius }?.first?.entityKey
                    if (selectedBusKey != null) expanded = true
                },
                onZoomState = { factor -> zoomAround(factor, Offset(mapSize.width / 2f, mapSize.height / 2f)) },
                onResetState = { zoom = 1f; pan = Offset.Zero },
            )
            Spacer(Modifier.height(7.dp))
            BusLiveDetails(
                routes = visibleRoutes,
                buses = visibleBuses,
                routeNumbers = detailRouteNumbers,
                selectedBus = selectedBus,
                scheduleMatch = selectedScheduleMatch,
                liveEnabled = liveEnabled,
                loading = loading,
                error = error,
                updatedAt = updatedAt,
                expanded = expanded,
                onToggle = { expanded = !expanded },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun BusMapToolbar(onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(
            Modifier.size(42.dp).semantics { contentDescription = "Back" }.clickable(onClick = onBack),
            shape = CircleShape, color = busMapSurface,
        ) { Box(contentAlignment = Alignment.Center) { Text("‹", color = busMapText, fontSize = 25.sp) } }
        Column(Modifier.weight(1f).padding(start = 9.dp)) {
            Text("Pune Bus", color = busMapText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text("PMPML · 165 and 133A", color = busMapMuted, fontSize = 11.sp, maxLines = 1)
        }
        Text("⌖", color = busMapMuted, fontSize = 21.sp, modifier = Modifier.padding(horizontal = 8.dp))
    }
}

@Composable
private fun BusRouteFilter(label: String, key: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val tint = when (key) { "165" -> bus165Color; "133A" -> bus133aColor; "other" -> bus165Color; else -> Color(0xFFD6E5EF) }
    Surface(
        modifier.heightIn(min = 42.dp).semantics {
            this.selected = selected
            contentDescription = when (key) { "all" -> "All bus routes"; "other" -> "Other bus routes"; else -> "Route $key" }
        }.clickable(role = Role.RadioButton, onClick = onClick),
        shape = RoundedCornerShape(13.dp),
        color = if (selected) tint.copy(alpha = .15f) else busMapSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) tint else Color.White.copy(alpha = .09f)),
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (key != "all") Box(Modifier.padding(end = 6.dp).size(7.dp).background(tint, CircleShape))
            Text(label, color = if (selected) busMapText else busMapMuted, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
        }
    }
}

@Composable
private fun BusMapCanvas(
    modifier: Modifier,
    routes: List<PmpmlMapRoute>,
    buses: List<PmpmlLiveBus>,
    liveEnabled: Boolean,
    selectedBusKey: String?,
    projection: BusMapProjection,
    zoom: Float,
    pan: Offset,
    onSizeChanged: (androidx.compose.ui.unit.IntSize) -> Unit,
    onTransform: (Float, Offset, Offset) -> Unit,
    onZoomBy: (Float) -> Unit,
    onReset: () -> Unit,
    onTap: (Offset) -> Unit,
    onZoomState: (Float) -> Unit,
    onResetState: () -> Unit,
) {
    val currentTransform by rememberUpdatedState(onTransform)
    val currentTap by rememberUpdatedState(onTap)
    val currentZoom by rememberUpdatedState(onZoomState)
    val currentReset by rememberUpdatedState(onResetState)
    val density = LocalDensity.current
    val labelTextSize = with(density) { 11.dp.toPx() }
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(busMapBackground)) {
        Canvas(
            Modifier.fillMaxSize().onSizeChanged(onSizeChanged)
                .pointerInput(projection) {
                    detectTransformGestures { centroid, delta, factor, _ -> currentTransform(factor, centroid, delta) }
                }
                .pointerInput(projection, buses, zoom, pan) {
                    detectTapGestures(onDoubleTap = { currentZoom(2f) }, onTap = currentTap)
                }
                .semantics {
                    val routeNames = routes.map(PmpmlMapRoute::routeNumber).distinct().joinToString(" and ")
                    contentDescription = "Map of PMPML bus route${if (routes.size == 1) "" else "s"} $routeNames. Bus markers show ${if (liveEnabled) "reported live GPS positions" else "offline timetable estimates"}."
                },
        ) {
            val trackWidth = with(density) { 4.dp.toPx() }
            val stopRadius = with(density) { 3.2.dp.toPx() }
            val labelPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = labelTextSize
                setShadowLayer(3f, 0f, 1f, android.graphics.Color.BLACK)
            }
            val placedLabels = ArrayList<Rect>(routes.sumOf { it.stops.size })
            val drawnStops = HashSet<String>()
            val drawnStopLabels = HashSet<String>()

            clipRect {
                routes.forEach { route ->
                    if (route.path.size < 2) return@forEach
                    val screenPoints = route.path.map { projection.screen(it, zoom, pan, size) }
                    val routeOffset = with(density) { if (route.routeNumber == "165") -2.dp.toPx() else 2.dp.toPx() }
                    val path = Path()
                    screenPoints.forEachIndexed { index, point ->
                        val p = offsetAlongTrack(screenPoints, index, routeOffset)
                        if (index == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                    }
                    drawPath(path, Color(0xFF23343E), style = Stroke(width = trackWidth * 2.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(path, busLineColor(route.routeNumber), style = Stroke(width = trackWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))

                    route.stops.forEachIndexed { _, stop ->
                        val point = projection.screen(stop.point, zoom, pan, size)
                        val uniqueKey = "${(stop.point.latitude * 100_000).roundToInt()}:${(stop.point.longitude * 100_000).roundToInt()}"
                        if (!drawnStops.add(uniqueKey)) return@forEachIndexed
                        drawCircle(busMapBackground, stopRadius + 2f, point)
                        drawCircle(busMapText.copy(alpha = .9f), stopRadius, point)
                        val mapLabel = if (zoom >= 2.0f) stop.name else busMapAnchorLabel(stop.name)
                        val showLabel = zoom >= 2.0f || mapLabel != null
                        if (showLabel) {
                            val text = (mapLabel ?: stop.name).take(26)
                            val labelKey = text.trim().lowercase()
                            val width = labelPaint.measureText(text)
                            val textHeight = labelPaint.descent() - labelPaint.ascent()
                            val gap = with(density) { 4.dp.toPx() }
                            val candidates = listOf(
                                Rect(point.x + gap, point.y - textHeight / 2f, point.x + gap + width, point.y + textHeight / 2f),
                                Rect(point.x - gap - width, point.y - textHeight / 2f, point.x - gap, point.y + textHeight / 2f),
                                Rect(point.x - width / 2f, point.y - gap - textHeight, point.x + width / 2f, point.y - gap),
                                Rect(point.x - width / 2f, point.y + gap, point.x + width / 2f, point.y + gap + textHeight),
                            )
                            val bounds = candidates.firstOrNull { candidate ->
                                candidate.left >= 3f && candidate.right < size.width - 3f &&
                                    candidate.top >= 3f && candidate.bottom < size.height - 3f &&
                                    placedLabels.none { it.overlaps(candidate) }
                            }
                            if (bounds != null) {
                                if (!drawnStopLabels.add(labelKey)) return@forEachIndexed
                                placedLabels += bounds
                                val baseline = bounds.center.y - (labelPaint.ascent() + labelPaint.descent()) / 2f
                                drawContext.canvas.nativeCanvas.drawText(text, bounds.left, baseline, labelPaint)
                            }
                        }
                    }
                }
            }

            buses.forEach { bus ->
                val point = projection.screen(PmpmlMapPoint(bus.latitude, bus.longitude), zoom, pan, size)
                if (point.x !in -50f..(size.width + 50f) || point.y !in -50f..(size.height + 50f)) return@forEach
                val color = busLineColor(bus.routeNumber)
                val width = with(density) { if (bus.routeNumber == "133A") 48.dp.toPx() else 41.dp.toPx() }
                val height = with(density) { 24.dp.toPx() }
                val stale = !bus.isEstimated && System.currentTimeMillis() / 1_000L - bus.fixEpochSeconds > BUS_STALE_AFTER_SECONDS
                if (bus.entityKey == selectedBusKey) drawCircle(color.copy(alpha = .28f), width * .72f, point)
                val topLeft = Offset(point.x - width / 2f, point.y - height / 2f)
                drawRoundRect(Color.White, topLeft, Size(width, height), androidx.compose.ui.geometry.CornerRadius(height / 2f))
                drawRoundRect(color, Offset(topLeft.x + 1.5f, topLeft.y + 1.5f), Size(width - 3f, height - 3f), androidx.compose.ui.geometry.CornerRadius(height / 2f))
                if (stale || bus.isEstimated) drawRoundRect(
                    busMapText, topLeft, Size(width, height), androidx.compose.ui.geometry.CornerRadius(height / 2f),
                    style = Stroke(width = with(density) { 1.5.dp.toPx() }, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f))),
                )
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    this.color = android.graphics.Color.rgb(24, 39, 47)
                    textSize = with(density) { 10.dp.toPx() }
                    typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
                    textAlign = android.graphics.Paint.Align.CENTER
                }
                val routeLabelX = point.x - width * .12f
                drawContext.canvas.nativeCanvas.drawText(bus.routeNumber, routeLabelX, point.y + paint.textSize * .36f, paint)
                val arrowCenter = Offset(point.x + width * .35f, point.y)
                val arrowSize = with(density) { 3.dp.toPx() }
                val directionAngle = bus.bearingDegrees?.let { (it - 90f + 360f) % 360f } ?: 0f
                rotate(directionAngle, arrowCenter) {
                    val arrow = Path().apply {
                        moveTo(arrowCenter.x - arrowSize, arrowCenter.y - arrowSize)
                        lineTo(arrowCenter.x + arrowSize, arrowCenter.y)
                        lineTo(arrowCenter.x - arrowSize, arrowCenter.y + arrowSize)
                    }
                    drawPath(arrow, Color(0xFF18313B), style = Stroke(width = with(density) { 1.6.dp.toPx() }, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
        Column(
            Modifier.align(Alignment.BottomEnd).padding(9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MapControl("+", "Zoom in") { onZoomBy(1.45f) }
            MapControl("−", "Zoom out") { onZoomBy(1f / 1.45f) }
            MapControl("Fit", "Fit bus routes", compact = true, onClick = onReset)
        }
    }
}

@Composable
private fun MapControl(label: String, description: String, compact: Boolean = false, onClick: () -> Unit) {
    Surface(
        Modifier.semantics { contentDescription = description }.clickable(onClick = onClick)
            .size(if (compact) 48.dp else 46.dp),
        color = busMapSurface.copy(alpha = .96f), shape = RoundedCornerShape(13.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, color = busMapText, fontSize = if (compact) 11.sp else 22.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun BusLiveDetails(
    routes: List<PmpmlMapRoute>,
    buses: List<PmpmlLiveBus>,
    routeNumbers: List<String>,
    selectedBus: PmpmlLiveBus?,
    scheduleMatch: PmpmlLiveScheduleMatch?,
    liveEnabled: Boolean,
    loading: Boolean,
    error: String?,
    updatedAt: Long?,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val now = System.currentTimeMillis() / 1_000L
    val age = updatedAt?.let { (now - it).coerceAtLeast(0) }
    val counts = buses.groupingBy(PmpmlLiveBus::routeNumber).eachCount()
    val heading = selectedBus?.let { "Route ${it.routeNumber}" } ?: "Your bus routes"
    Surface(modifier.heightIn(min = 112.dp), color = busMapSurface, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 36.dp).clickable(onClick = onToggle),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(heading, color = busMapText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(
                            when {
                            !liveEnabled -> "${buses.size} schedule estimates · offline"
                            loading && updatedAt == null -> "Connecting to bus feeds…"
                            error != null && updatedAt == null -> "Could not load live data"
                            age != null -> "Updated ${formatAge(age)} · live GPS feed"
                            else -> "Waiting for a live location"
                        },
                        color = busMapMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(if (expanded) "⌄" else "⌃", color = busMapMuted, fontSize = 19.sp)
            }
            if (selectedBus != null) {
                val fixAge = (now - selectedBus.fixEpochSeconds).coerceAtLeast(0)
                val route = routes.firstOrNull { it.routeId == selectedBus.routeId }
                val nextStop = selectedBus.nextStopName
                    ?: route?.stops?.firstOrNull { it.id == selectedBus.nextStopId }?.name
                if (expanded) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            val matchedNextStop = scheduleMatch?.nextStop ?: nextStop
                            Text(if (matchedNextStop != null) "Next stop · $matchedNextStop" else selectedBus.currentStatus?.replace('_', ' ')?.lowercase()?.replaceFirstChar(Char::uppercase) ?: "Reported bus position", color = busMapText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val direction = if (selectedBus.isEstimated) {
                                selectedBus.currentStatus?.removePrefix("Offline · ")
                            } else scheduleMatch?.direction ?: route?.direction
                            Text(direction?.let { "Route ${selectedBus.routeNumber} · $it" } ?: "Route ${selectedBus.routeNumber}", color = busMapMuted, fontSize = 11.sp)
                            val endpoints = route?.stops?.let { stops ->
                                if (stops.size >= 2) "${stops.first().name} → ${stops.last().name}" else null
                            }
                            if (endpoints != null) Text(endpoints, color = busMapMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        val eta = selectedBus.nextStopArrivalEpochSeconds?.minus(now)?.coerceAtLeast(0)
                        Text(
                            when {
                                selectedBus.isEstimated && eta != null -> if (eta < 60) "~1 min" else "~${(eta + 59) / 60} min"
                                selectedBus.isEstimated -> "Estimate"
                                fixAge > BUS_STALE_AFTER_SECONDS -> "Stale · ${formatAge(fixAge)}"
                                else -> "${formatAge(fixAge)} ago"
                            },
                            color = if (selectedBus.isEstimated || fixAge <= BUS_STALE_AFTER_SECONDS) bus165Color else bus133aColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (liveEnabled && selectedBus.routeNumber in setOf("165", "133A")) {
                        val matched = scheduleMatch?.takeIf { it.confidence != PmpmlMatchConfidence.NONE }
                        Spacer(Modifier.height(2.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text("Vehicle", color = busMapMuted, fontSize = 10.sp)
                                Text(
                                    selectedBus.reportedLicensePlate ?: selectedBus.vehicleLabel ?: selectedBus.vehicleId ?: "Identifier unavailable",
                                    color = busMapText, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text("GPS fix", color = busMapMuted, fontSize = 10.sp)
                                Text("${formatAge(fixAge)} ago", color = if (fixAge > BUS_STALE_AFTER_SECONDS) bus133aColor else busMapText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                        if (matched == null) {
                            Text(
                                "Schedule match uncertain · delay and timetable ETA hidden",
                                color = busMapMuted, fontSize = 10.sp,
                            )
                        } else {
                            val delayLabel = when {
                                matched.delaySeconds > 120 -> "${(matched.delaySeconds + 30) / 60} min late"
                                matched.delaySeconds < -120 -> "${(-matched.delaySeconds + 30) / 60} min early"
                                else -> "On time"
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ScheduleValue("Schedule", "${matched.confidence.name.lowercase().replaceFirstChar(Char::uppercase)} · $delayLabel", Modifier.weight(1f), accent = matched.delaySeconds > 120)
                                ScheduleValue("Distance to next stop", matched.distanceToNextStopMeters?.let { "${it} m" } ?: "Unavailable", Modifier.weight(1f))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ScheduleValue("Scheduled arrival", matched.scheduledArrivalEpochSeconds?.let(::formatBusTime) ?: "Unavailable", Modifier.weight(1f))
                                ScheduleValue("Estimated arrival", matched.estimatedArrivalEpochSeconds?.let(::formatBusTime) ?: "Unavailable", Modifier.weight(1f), accent = matched.delaySeconds > 120)
                            }
                            matched.tripDepartureEpochSeconds?.let { departure ->
                                ScheduleValue("Scheduled trip departure", formatBusTime(departure), Modifier.fillMaxWidth())
                            }
                            if (matched.upcomingStops.isNotEmpty()) {
                                Spacer(Modifier.height(2.dp))
                                Text("Upcoming stops · scheduled / estimated", color = busMapMuted, fontSize = 10.sp)
                                matched.upcomingStops.forEach { stop ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(stop.name, color = busMapText, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${formatBusTime(stop.scheduledEpochSeconds)} / ${formatBusTime(stop.estimatedEpochSeconds)}", color = busMapMuted, fontSize = 10.sp)
                                    }
                                }
                                Text("Timetable-based estimate from the selected GPS fix; road delays may change it.", color = busMapMuted, fontSize = 9.sp)
                            }
                        }
                    }
                }
            } else if (expanded) {
                routeNumbers.forEach { number ->
                    val routeNumber = number
                    val color = busLineColor(routeNumber)
                    val routeCount = counts[routeNumber] ?: 0
                    Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(9.dp), color = color) {
                            Text(routeNumber, Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = busMapBackground, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Column(Modifier.weight(1f).padding(start = 9.dp)) {
                            Text("Route $routeNumber", color = busMapText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(
                                when {
                                    liveEnabled -> "Reported positions"
                                    else -> "Offline timetable · both directions"
                                },
                                color = busMapMuted, fontSize = 10.sp,
                            )
                        }
                        Text(
                            when {
                                liveEnabled -> "$routeCount buses"
                                else -> "$routeCount estimates"
                            },
                            color = if (routeCount > 0) color else busMapMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                if (error != null) Text("Refresh issue: $error", color = bus133aColor, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (liveEnabled && buses.isEmpty() && !loading) {
                    val routeLabel = routeNumbers.singleOrNull()?.let { " on Route $it" }.orEmpty()
                    Text("No live buses are reporting$routeLabel right now.", color = busMapMuted, fontSize = 11.sp)
                }
                if (!liveEnabled && buses.isEmpty() && !loading) {
                    Text(
                        if (routes.none { it.routeNumber in setOf("165", "133A") }) "Offline bus routes are unavailable."
                        else "No scheduled trips are active at this time.",
                        color = busMapMuted, fontSize = 11.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun ScheduleValue(label: String, value: String, modifier: Modifier = Modifier, accent: Boolean = false) {
    Column(modifier.padding(vertical = 3.dp)) {
        Text(label, color = busMapMuted, fontSize = 10.sp)
        Text(value, color = if (accent) bus133aColor else busMapText, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private fun normalizeRouteNumber(value: String): String = value.trim().filterNot(Char::isWhitespace).uppercase()

private fun formatAge(seconds: Long): String = when {
    seconds < 60 -> "${seconds}s"
    seconds < 3_600 -> "${seconds / 60}m"
    else -> "${seconds / 3_600}h ${(seconds % 3_600) / 60}m"
}

private fun formatBusTime(epochSeconds: Long): String = Instant.ofEpochSecond(epochSeconds)
    .atZone(ZoneId.of("Asia/Kolkata"))
    .format(java.time.format.DateTimeFormatter.ofPattern("h:mm a"))

private fun busMapAnchorLabel(name: String): String? = when {
    name.contains("Ma Na Pa", ignoreCase = true) -> "Ma Na Pa"
    name.contains("Ramwadi", ignoreCase = true) -> "Ramwadi"
    name.contains("Vadgaon Sheri", ignoreCase = true) -> "Vadgaon Sheri"
    name.contains("Bund Garden", ignoreCase = true) -> "Bund Garden"
    name.contains("Ruby Hall", ignoreCase = true) -> "Ruby Hall"
    name.contains("Yerawada", ignoreCase = true) -> "Yerawada"
    name.contains("Columbia Hospital", ignoreCase = true) -> "Columbia Hospital"
    else -> null
}

private data class BusMapProjection(
    val minX: Double,
    val minY: Double,
    val width: Double,
    val height: Double,
    val centerLatitude: Double,
) {
    fun screen(point: PmpmlMapPoint, zoom: Float, pan: Offset, size: Size): Offset {
        val x = point.longitude * cos(Math.toRadians(centerLatitude))
        val y = -point.latitude
        val baseScale = min(size.width / width.toFloat(), size.height / height.toFloat()) * .88f
        val scale = baseScale * zoom
        val left = (size.width - width.toFloat() * scale) / 2f + pan.x
        val top = (size.height - height.toFloat() * scale) / 2f + pan.y
        return Offset(left + ((x - minX) * scale).toFloat(), top + ((y - minY) * scale).toFloat())
    }

    companion object {
        fun create(routes: List<PmpmlMapRoute>): BusMapProjection {
            val points = routes.flatMap(PmpmlMapRoute::path)
            val centerLatitude = points.map(PmpmlMapPoint::latitude).average().takeIf(Double::isFinite) ?: 18.52
            val xs = points.map { it.longitude * cos(Math.toRadians(centerLatitude)) }
            val ys = points.map { -it.latitude }
            val minX = xs.minOrNull() ?: 73.8
            val maxX = xs.maxOrNull() ?: 73.9
            val minY = ys.minOrNull() ?: -18.6
            val maxY = ys.maxOrNull() ?: -18.4
            return BusMapProjection(minX, minY, max(maxX - minX, .0001), max(maxY - minY, .0001), centerLatitude)
        }
    }
}

private fun distance(a: Offset, b: Offset): Float = (a - b).getDistance()

private fun offsetAlongTrack(points: List<Offset>, index: Int, distance: Float): Offset {
    val before = points[(index - 1).coerceAtLeast(0)]
    val after = points[(index + 1).coerceAtMost(points.lastIndex)]
    val dx = after.x - before.x
    val dy = after.y - before.y
    val length = sqrt(dx * dx + dy * dy).coerceAtLeast(.001f)
    return Offset(points[index].x - dy / length * distance, points[index].y + dx / length * distance)
}
