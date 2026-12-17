package app.nimbule.ui

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.nimbule.data.PmpmlLiveBus
import app.nimbule.data.PmpmlBusScheduleResolver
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
import app.nimbule.data.Bus165Schedule
import app.nimbule.data.TransitRefreshPolicy
import app.nimbule.data.LivePositionState
import app.nimbule.data.classifyLivePositionState
import app.nimbule.data.TransitRequestGate
import app.nimbule.transit.HyperOsIslandTransit
import app.nimbule.transit.TransitIslandTrackerPolicy
import app.nimbule.transit.TransitIslandTrackingService
import app.nimbule.transit.TransitMapTapPolicy
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.random.Random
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
        val selection = intent.takeIf { it.getStringExtra("transit_selection_mode") == "bus" }?.let {
            BusDepartureSelection(
                routeNumber = it.getStringExtra("transit_selection_route").orEmpty(),
                boardingStop = it.getStringExtra("transit_selection_stop").orEmpty(),
                destination = it.getStringExtra("transit_selection_destination").orEmpty(),
                departureMinutes = it.getIntExtra("transit_selection_minutes", -1),
                serviceDateEpochDay = it.getLongExtra("transit_selection_service_day", java.time.LocalDate.now().toEpochDay()),
            )
        }
        setContent {
            NimbuleTheme(AppAppearanceMode.read(this)) {
                PmpmlBusMapScreen(onBack = ::finish, departureSelection = selection)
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
private val BUS_STALE_AFTER_SECONDS = 120L

private enum class BusSheetState(val visibleFraction: Float) {
    COLLAPSED(.18f), HALF(.46f), FULL(.91f);

    fun stepUp(): BusSheetState = when (this) {
        COLLAPSED -> HALF
        HALF, FULL -> FULL
    }

    fun stepDown(): BusSheetState = when (this) {
        FULL -> HALF
        HALF, COLLAPSED -> COLLAPSED
    }
}

private fun busLineColor(routeNumber: String) = when (routeNumber.uppercase()) {
    "165" -> bus165Color
    "133A" -> bus133aColor
    else -> Color(0xFF63C7F2)
}

private data class BusDepartureSelection(
    val routeNumber: String,
    val boardingStop: String,
    val destination: String,
    val departureMinutes: Int,
    val serviceDateEpochDay: Long,
)

@Composable
private fun PmpmlBusMapScreen(onBack: () -> Unit, departureSelection: BusDepartureSelection? = null) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val screenScope = rememberCoroutineScope()
    var islandStatus by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingIslandSnapshot by remember { mutableStateOf<Pair<PmpmlLiveBus, PmpmlLiveScheduleMatch?>?>(null) }
    var pendingIslandTargetStop by remember { mutableStateOf<String?>(null) }
    fun startIslandTracking(snapshot: Pair<PmpmlLiveBus, PmpmlLiveScheduleMatch?>, targetStopName: String?) {
        screenScope.launch {
            val support = withContext(Dispatchers.IO) { HyperOsIslandTransit.inspect(context) }
            if (!support.notificationsAllowed) {
                islandStatus = "Android notifications are off. Enable them in Nimbule's app settings to continue."
                return@launch
            }
            val bus = snapshot.first
            if (!TransitIslandTrackerPolicy.isTrackable(bus)) {
                islandStatus = "This live feed has no stable vehicle ID, so Nimbule cannot follow this exact bus safely."
                return@launch
            }
            val started = TransitIslandTrackingService.start(context, bus, targetStopName)
            if (!started) {
                islandStatus = "Nimbule could not start live tracking. Check notification permission and try again."
                return@launch
            }
            islandStatus = when {
                support.islandSupported && support.focusPermission && bus.isEstimated -> "Following this scheduled trip; the Island updates from the offline estimate."
                support.islandSupported && support.focusPermission -> "Following this bus; the Island will update while tracking runs."
                support.islandSupported && bus.isEstimated -> "Offline trip tracking is running as a notification; Nimbule lacks HyperOS Focus access for the Island."
                support.islandSupported -> "Tracking is running as a notification; Nimbule lacks HyperOS Focus access for the Island."
                else -> "Tracking is running as a notification; this HyperOS build reports no Island protocol."
            }
        }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val snapshot = pendingIslandSnapshot
        val targetStop = pendingIslandTargetStop
        pendingIslandSnapshot = null
        pendingIslandTargetStop = null
        if (granted && snapshot != null) startIslandTracking(snapshot, targetStop)
        else islandStatus = "Notification permission is needed to show the bus update."
    }
    val batterySaver = rememberTransitBatterySaver()
    val liveRequestGate = remember { TransitRequestGate() }
    val routeDetailsRequestGate = remember { TransitRequestGate() }
    var liveEnabled by rememberSaveable { mutableStateOf(false) }
    var routes by remember { mutableStateOf<List<PmpmlMapRoute>>(emptyList()) }
    var localSchedules by remember { mutableStateOf<List<PmpmlDirectionSchedule>>(emptyList()) }
    val selectedTripByVehicle = remember { mutableStateMapOf<String, String>() }
    var routeCatalog by remember { mutableStateOf<List<PmpmlRouteCatalogEntry>>(emptyList()) }
    var dynamicRoutes by remember { mutableStateOf<List<PmpmlMapRoute>>(emptyList()) }
    var buses by remember { mutableStateOf<List<PmpmlLiveBus>>(emptyList()) }
    var selectedRoute by rememberSaveable { mutableStateOf(departureSelection?.routeNumber ?: "all") }
    var selectedOtherRouteNumber by rememberSaveable { mutableStateOf<String?>(null) }
    var routeSearch by rememberSaveable { mutableStateOf("") }
    var selectedBusKey by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTargetStopName by rememberSaveable(departureSelection) {
        mutableStateOf(departureSelection?.destination?.takeIf(String::isNotBlank))
    }
    var selectedTargetStopRouteId by rememberSaveable { mutableStateOf<String?>(null) }
    var targetStopExplicitlyChosen by rememberSaveable(departureSelection) { mutableStateOf(false) }
    var panelState by rememberSaveable { mutableStateOf(BusSheetState.COLLAPSED) }
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var mapSize by remember { mutableStateOf(Size.Zero) }
    var updatedAt by remember { mutableStateOf<Long?>(null) }
    var liveRefreshing by remember { mutableStateOf(false) }
    var liveRefreshRequest by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var catalogLoading by remember { mutableStateOf(false) }
    var catalogError by remember { mutableStateOf<String?>(null) }
    var selectedRouteLoading by remember { mutableStateOf(false) }
    var selectedScheduledTripId by remember { mutableStateOf<String?>(null) }
    var scheduledSelectionPresented by rememberSaveable(departureSelection) { mutableStateOf(false) }
    var scheduledSelectionApplied by rememberSaveable(departureSelection) {
        mutableStateOf(departureSelection == null)
    }

    LaunchedEffect(context) {
        loading = true
        try {
            val loaded = withContext(Dispatchers.IO) { PmpmlLiveDataSource.loadBundledRoutes(context) }
            routes = loaded
            localSchedules = withContext(Dispatchers.IO) { PmpmlOfflineBusEstimator.schedulesForDetails(context) }
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            error = failure.message?.take(120) ?: "Offline bus map could not be loaded"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(localSchedules, departureSelection) {
        val selection = departureSelection ?: return@LaunchedEffect
        if (!scheduledSelectionPresented) {
            panelState = BusSheetState.HALF
            scheduledSelectionPresented = true
        }
        selectedScheduledTripId = app.nimbule.data.ScheduledBusTripMatcher.findTripId(
            selection.routeNumber, selection.boardingStop, selection.departureMinutes, localSchedules,
        )
    }

    LaunchedEffect(lifecycleOwner, liveEnabled, selectedRoute) {
        if (!liveEnabled || selectedRoute != "other") return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            catalogLoading = true
            catalogError = null
            try {
                routeCatalog = withContext(Dispatchers.IO) { PmpmlLiveDataSource.loadRouteCatalog(context) }
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                catalogError = failure.message?.take(120) ?: "Route catalogue could not be loaded"
            } finally {
                catalogLoading = false
            }
        }
    }

    LaunchedEffect(lifecycleOwner, liveEnabled, selectedRoute, selectedOtherRouteNumber, routeCatalog) {
        val requestGeneration = routeDetailsRequestGate.begin()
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
                    variants.map { variant ->
                        currentCoroutineContext().ensureActive()
                        val detail = PmpmlLiveDataSource.loadRouteDetails(variant)
                        currentCoroutineContext().ensureActive()
                        detail
                    }
                }
                if (routeDetailsRequestGate.isCurrent(requestGeneration)) dynamicRoutes = details
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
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

    val offlineRouteIds = remember(offlineVisibleRoutes) { offlineVisibleRoutes.map(PmpmlMapRoute::routeId).toSet() }
    LaunchedEffect(lifecycleOwner, liveEnabled, offlineVisibleRoutes, offlineRouteIds, liveRouteNumbersById, localSchedules, batterySaver, selectedScheduledTripId, liveRefreshRequest) {
        val requestGeneration = liveRequestGate.begin()
        if (routes.isEmpty()) return@LaunchedEffect
        if (liveEnabled && liveRouteNumbersById.isEmpty()) {
            buses = emptyList()
            updatedAt = null
            error = null
            liveRefreshing = false
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var consecutiveFailures = 0
            val preparedOffline = if (!liveEnabled) {
                withContext(Dispatchers.Default) {
                    PmpmlOfflineBusEstimator.prepare(offlineVisibleRoutes, localSchedules)
                }
            } else null
            while (true) {
                var nextDelayMs: Long
                if (liveEnabled) {
                    liveRefreshing = true
                    try {
                        val snapshot = withContext(Dispatchers.IO) {
                            PmpmlLiveDataSource.loadLiveSnapshot(liveRouteNumbersById)
                        }
                        currentCoroutineContext().ensureActive()
                        if (!liveRequestGate.isCurrent(requestGeneration)) break
                        buses = snapshot.buses
                        updatedAt = System.currentTimeMillis() / 1_000L
                        consecutiveFailures = 0
                        error = null
                        liveRefreshing = false
                        nextDelayMs = TransitRefreshPolicy.liveIntervalMs(batterySaver)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        TransitRefreshPolicy.propagateCancellation(failure)
                        error = failure.message?.take(120) ?: "Live data could not be refreshed"
                        liveRefreshing = false
                        consecutiveFailures++
                        nextDelayMs = TransitRefreshPolicy.liveRetryDelayMs(
                            consecutiveFailures,
                            batterySaver,
                            Random.nextDouble(0.8, 1.2),
                        )
                    }
                } else {
                    liveRefreshing = false
                    val estimated = withContext(Dispatchers.Default) {
                        PmpmlOfflineBusEstimator.estimate(
                            checkNotNull(preparedOffline),
                            System.currentTimeMillis(),
                        )
                    }
                    buses = estimated
                    departureSelection?.let { selection ->
                        val tracked = estimated.firstOrNull {
                            it.tripId == selectedScheduledTripId && it.routeNumber == selection.routeNumber &&
                                it.entityKey.endsWith("-${java.time.LocalDate.ofEpochDay(selection.serviceDateEpochDay)}")
                        }
                        if (!scheduledSelectionApplied && tracked != null) {
                            selectedBusKey = tracked.entityKey
                            panelState = BusSheetState.HALF
                            scheduledSelectionApplied = true
                        }
                    }
                    updatedAt = System.currentTimeMillis() / 1_000L
                    error = null
                    nextDelayMs = if (buses.isEmpty()) {
                        TransitRefreshPolicy.idleDelayMs(
                            PmpmlBusScheduleResolver.millisUntilNextDeparture(
                                System.currentTimeMillis(), localSchedules, offlineRouteIds,
                            ),
                            batterySaver,
                        )
                    } else TransitRefreshPolicy.offlineIntervalMs(batterySaver)
                }
                delay(nextDelayMs)
            }
        }
    }
    val selectedBus = visibleBuses.firstOrNull { it.entityKey == selectedBusKey }
    val selectedScheduleMatch = remember(selectedBus, visibleRoutes, localSchedules, selectedTripByVehicle[selectedBus?.entityKey]) {
        selectedBus?.takeIf { it.routeNumber in setOf("165", "133A") }?.let { bus ->
            visibleRoutes.firstOrNull { it.routeId == bus.routeId }?.let { route ->
                PmpmlLiveScheduleMatcher.match(
                    bus = bus,
                    route = route,
                    schedules = localSchedules,
                    nowEpochSeconds = System.currentTimeMillis() / 1_000L,
                    upcomingLimit = 32,
                    preferredTripId = selectedTripByVehicle[bus.entityKey] ?: bus.tripId,
                )
            }
        }
    }
    LaunchedEffect(selectedBus?.entityKey, selectedScheduleMatch?.tripId, selectedScheduleMatch?.confidence) {
        if (selectedBus != null && selectedScheduleMatch?.confidence != null && selectedScheduleMatch.confidence != PmpmlMatchConfidence.NONE) {
            selectedTripByVehicle[selectedBus.entityKey] = selectedScheduleMatch.tripId
        }
    }
    LaunchedEffect(
        selectedBus?.entityKey,
        selectedScheduleMatch?.tripId,
        selectedScheduleMatch?.confidence,
        liveEnabled,
        selectedTargetStopName,
        targetStopExplicitlyChosen,
    ) {
        // A scheduled departure may seed a default destination. If the user selects a
        // different live bus and that implicit destination is already behind it,
        // follow the selected bus's direction instead of surfacing a stale target.
        if (TransitMapTapPolicy.shouldClearInheritedTarget(
                liveMode = liveEnabled,
                hasSelectedLiveBus = selectedBus != null && !selectedBus.isEstimated,
                targetWasExplicitlyChosen = targetStopExplicitlyChosen,
                hasTarget = !selectedTargetStopName.isNullOrBlank(),
                scheduleMatchIsConfident = selectedScheduleMatch?.confidence == PmpmlMatchConfidence.HIGH,
                targetIsDownstream = PmpmlLiveScheduleMatcher.predictionForStop(
                    selectedScheduleMatch, selectedTargetStopName,
                ) != null,
            )
        ) {
            selectedTargetStopName = null
            selectedTargetStopRouteId = null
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
    val busFallbackTouchRadius = with(LocalDensity.current) { 44.dp.toPx() }
    val stopTouchRadius = with(LocalDensity.current) { 56.dp.toPx() }
    val bus165VisibleHalfWidth = with(LocalDensity.current) { 41.dp.toPx() / 2f }
    val bus133aVisibleHalfWidth = with(LocalDensity.current) { 48.dp.toPx() / 2f }
    val busMarkerVisibleHalfHeight = with(LocalDensity.current) { 24.dp.toPx() / 2f }
    val busHitSlop = with(LocalDensity.current) { 12.dp.toPx() }

    BackHandler(enabled = panelState != BusSheetState.COLLAPSED) {
        panelState = panelState.stepDown()
    }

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
            if (liveEnabled) {
                Box(
                    Modifier.size(48.dp).semantics { contentDescription = "Refresh live bus positions" }
                        .clickable(enabled = !liveRefreshing) { liveRefreshRequest++ },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (liveRefreshing) "…" else "↻", color = busMapText, fontSize = 20.sp)
                }
            }
            Text(if (liveEnabled) "On" else "Off", color = busMapMuted, fontSize = 12.sp)
            Switch(checked = liveEnabled, onCheckedChange = { enabled ->
                scheduledSelectionApplied = true
                liveEnabled = enabled
                // Never show timetable-generated markers under the live GPS label (or
                // old GPS markers as if they were fresh offline estimates) while the
                // newly selected source is still loading.
                selectedBusKey = null
                buses = emptyList()
                updatedAt = null
                error = null
                liveRefreshing = enabled
                if (!enabled) {
                    if (selectedRoute == "other") {
                        selectedRoute = "all"
                        selectedOtherRouteNumber = null
                        routeSearch = ""
                        dynamicRoutes = emptyList()
                    }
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
                    scheduledSelectionApplied = true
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
                    panelState = BusSheetState.COLLAPSED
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
                                panelState = BusSheetState.COLLAPSED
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
                        departureSelection != null && departureSelection.routeNumber !in setOf("165", "133A") ->
                            "Offline individual-trip map tracking currently supports Routes 165 and 133A. This departure remains a timetable entry; no bus position is inferred."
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
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                val containerHeight = maxHeight
                val fullSheetHeight = containerHeight * .94f
                val containerHeightPx = with(LocalDensity.current) { containerHeight.toPx() }.coerceAtLeast(1f)
                val animatedFraction by animateFloatAsState(panelState.visibleFraction, label = "bus-sheet-anchor")
                var draggedFraction by remember { mutableStateOf<Float?>(null) }
                val visibleFraction = (draggedFraction ?: animatedFraction).coerceIn(.14f, .93f)
                val visibleHeight = containerHeight * visibleFraction
                val mapPaddingFraction = (draggedFraction ?: panelState.visibleFraction).coerceIn(.14f, .93f)
                val mapPadding = containerHeight * mapPaddingFraction
                val visibleHeightPx = containerHeightPx * visibleFraction
                val sheetHeightPx = containerHeightPx * .94f
                val dragState = rememberDraggableState { delta ->
                    val start = draggedFraction ?: panelState.visibleFraction
                    draggedFraction = (start - delta / containerHeightPx).coerceIn(.14f, .93f)
                }
                val sheetDragModifier = Modifier.draggable(
                    state = dragState,
                    orientation = Orientation.Vertical,
                    onDragStarted = { draggedFraction = panelState.visibleFraction },
                    onDragStopped = { velocity ->
                        val value = draggedFraction ?: panelState.visibleFraction
                        val anchors = BusSheetState.entries.sortedBy(BusSheetState::visibleFraction)
                        panelState = when {
                            velocity < -850f -> anchors.firstOrNull { it.visibleFraction > value + .03f } ?: BusSheetState.FULL
                            velocity > 850f -> anchors.lastOrNull { it.visibleFraction < value - .03f } ?: BusSheetState.COLLAPSED
                            else -> anchors.minBy { kotlin.math.abs(it.visibleFraction - value) }
                        }
                        draggedFraction = null
                    },
                )
                BusMapCanvas(
                    modifier = Modifier.fillMaxSize().padding(bottom = mapPadding),
                    routes = visibleRoutes,
                    buses = visibleBuses,
                    liveEnabled = liveEnabled,
                    selectedBusKey = selectedBusKey,
                    selectedBoardingStop = selectedTargetStopName ?: departureSelection?.boardingStop,
                    projection = projection,
                    zoom = zoom,
                    pan = pan,
                    onSizeChanged = { mapSize = Size(it.width.toFloat(), it.height.toFloat()) },
                    onTransform = { factor, centroid, delta -> zoomAround(factor, centroid); pan += delta },
                    onZoomBy = { factor -> zoomAround(factor, Offset(mapSize.width / 2f, mapSize.height / 2f)) },
                    onReset = { zoom = 1f; pan = Offset.Zero },
                    onTap = { point ->
                        scheduledSelectionApplied = true
                        val nearestBus = visibleBuses.map { bus ->
                            bus to distance(projection.screen(PmpmlMapPoint(bus.latitude, bus.longitude), zoom, pan, mapSize), point)
                        }.minByOrNull { it.second }
                        val selectedBusForTap = visibleBuses.firstOrNull { it.entityKey == selectedBusKey }
                        val stopCandidates = visibleRoutes.asSequence().flatMap { route ->
                            route.stops.asSequence().map { stop ->
                                Triple(route.routeId, stop, distance(projection.screen(stop.point, zoom, pan, mapSize), point))
                            }
                        }.toList()
                        val nearestStopOnSelectedDirection = selectedBusForTap?.let { selected ->
                            stopCandidates.filter { (routeId, _, _) -> routeId == selected.routeId }
                                .minByOrNull { it.third }
                        }?.takeIf { it.third <= stopTouchRadius }
                        val nearestStop = nearestStopOnSelectedDirection ?: stopCandidates.minByOrNull { it.third }
                        val busDistance = nearestBus?.second ?: Float.POSITIVE_INFINITY
                        val stopDistance = nearestStop?.third ?: Float.POSITIVE_INFINITY
                        val busHit = nearestBus?.first?.let { bus ->
                            val center = projection.screen(PmpmlMapPoint(bus.latitude, bus.longitude), zoom, pan, mapSize)
                            val visibleHalfWidth = if (bus.routeNumber == "133A") bus133aVisibleHalfWidth else bus165VisibleHalfWidth
                            val dx = kotlin.math.abs(point.x - center.x)
                            val dy = kotlin.math.abs(point.y - center.y)
                            val visibleMarkerHit = dx <= visibleHalfWidth && dy <= busMarkerVisibleHalfHeight
                            val expandedTargetHit = dx <= visibleHalfWidth + busHitSlop && dy <= busMarkerVisibleHalfHeight + busHitSlop
                            visibleMarkerHit to expandedTargetHit
                        } ?: (false to false)
                        val tapTarget = TransitMapTapPolicy.resolve(
                            insideVisibleBusMarker = busHit.first,
                            insideExpandedBusTarget = busHit.second,
                            insideStopTarget = stopDistance <= stopTouchRadius,
                            busAlreadySelected = selectedBusForTap != null,
                            stopCloserThanBus = stopDistance < busDistance,
                        )
                        when (tapTarget) {
                            TransitMapTapPolicy.Target.BUS -> {
                                selectedBusKey = nearestBus?.first?.entityKey
                                if (selectedBusKey != null) panelState = BusSheetState.HALF
                            }
                            TransitMapTapPolicy.Target.STOP -> {
                                nearestStop?.let { (routeId, stop, _) ->
                                    selectedTargetStopName = stop.name
                                    selectedTargetStopRouteId = routeId
                                    targetStopExplicitlyChosen = true
                                }
                                panelState = BusSheetState.HALF
                            }
                            TransitMapTapPolicy.Target.NONE -> {
                                selectedBusKey = nearestBus?.takeIf { it.second <= busFallbackTouchRadius }?.first?.entityKey
                                if (selectedBusKey != null) panelState = BusSheetState.HALF
                            }
                        }
                    },
                    onZoomState = { factor -> zoomAround(factor, Offset(mapSize.width / 2f, mapSize.height / 2f)) },
                    onResetState = { zoom = 1f; pan = Offset.Zero },
                )
                BusLiveDetails(
                    routes = visibleRoutes,
                    buses = visibleBuses,
                    routeNumbers = detailRouteNumbers,
                    selectedBus = selectedBus,
                    scheduledSelection = departureSelection,
                    scheduledTripId = selectedScheduledTripId,
                    scheduleMatch = selectedScheduleMatch,
                    liveEnabled = liveEnabled,
                    loading = if (liveEnabled) liveRefreshing else loading,
                    error = error,
                    updatedAt = updatedAt,
                    panelState = panelState,
                    onStepUp = { panelState = panelState.stepUp() },
                    onStepDown = { panelState = panelState.stepDown() },
                    selectedTargetStopName = selectedTargetStopName,
                    selectedTargetStopRouteId = selectedTargetStopRouteId,
                    onClearTargetStop = {
                        selectedTargetStopName = null
                        selectedTargetStopRouteId = null
                        targetStopExplicitlyChosen = false
                    },
                    onPublishIsland = { bus, match, targetStopName ->
                        islandStatus = null
                        val snapshot = bus to match
                        val notificationsAllowed = HyperOsIslandTransit.hasNotificationPermission(context)
                        if (!notificationsAllowed && Build.VERSION.SDK_INT >= 33) {
                            pendingIslandSnapshot = snapshot
                            pendingIslandTargetStop = targetStopName
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else if (!notificationsAllowed) {
                            islandStatus = "Android notifications are off. Enable them in Nimbule's app settings."
                        } else startIslandTracking(snapshot, targetStopName)
                    },
                    islandStatus = islandStatus,
                    onOpenNotificationSettings = {
                        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        })
                    },
                    dragModifier = sheetDragModifier,
                    modifier = Modifier.fillMaxWidth().height(fullSheetHeight).align(Alignment.BottomCenter)
                        .offset { IntOffset(0, (sheetHeightPx - visibleHeightPx).roundToInt()) },
                )
            }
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
    selectedBoardingStop: String?,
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
    val inferredBearings = remember(buses, routes) {
        buses.mapNotNull { bus ->
            if (bus.bearingDegrees != null) return@mapNotNull null
            val route = routes.firstOrNull { it.routeId == bus.routeId } ?: return@mapNotNull null
            PmpmlLiveScheduleMatcher.bearingAlongRoute(bus, route)?.let { bus.entityKey to it }
        }.toMap()
    }
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(busMapBackground)) {
        Canvas(
            Modifier.fillMaxSize().onSizeChanged(onSizeChanged)
                .pointerInput(projection) {
                    detectTransformGestures { centroid, delta, factor, _ -> currentTransform(factor, centroid, delta) }
                }
                .pointerInput(projection) {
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
                        val isBoardingStop = selectedBoardingStop != null &&
                            normalizeStopName(stop.name) == normalizeStopName(selectedBoardingStop)
                        if (isBoardingStop) {
                            drawCircle(bus165Color.copy(alpha = .25f), stopRadius * 4.2f, point)
                            drawCircle(bus165Color, stopRadius * 2.5f, point, style = Stroke(width = stopRadius * .8f))
                        }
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
                val bearing = bus.bearingDegrees ?: inferredBearings[bus.entityKey]
                if (bearing != null) {
                    val directionAngle = (bearing - 90f + 360f) % 360f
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
    scheduledSelection: BusDepartureSelection?,
    scheduledTripId: String?,
    scheduleMatch: PmpmlLiveScheduleMatch?,
    liveEnabled: Boolean,
    loading: Boolean,
    error: String?,
    updatedAt: Long?,
    panelState: BusSheetState,
    onStepUp: () -> Unit,
    onStepDown: () -> Unit,
    selectedTargetStopName: String?,
    selectedTargetStopRouteId: String?,
    onClearTargetStop: () -> Unit,
    onPublishIsland: (PmpmlLiveBus, PmpmlLiveScheduleMatch?, String?) -> Unit,
    islandStatus: String?,
    onOpenNotificationSettings: () -> Unit,
    dragModifier: Modifier,
    modifier: Modifier = Modifier,
) {
    val newestFixAt = buses.maxOfOrNull(PmpmlLiveBus::fixEpochSeconds)
    var now by remember(selectedBus?.entityKey, selectedBus?.fixEpochSeconds, newestFixAt, updatedAt) {
        mutableLongStateOf(System.currentTimeMillis() / 1_000L)
    }
    LaunchedEffect(selectedBus?.entityKey, selectedBus?.fixEpochSeconds, newestFixAt, updatedAt) {
        val fixTime = selectedBus?.fixEpochSeconds ?: newestFixAt ?: return@LaunchedEffect
        while (true) {
            now = System.currentTimeMillis() / 1_000L
            delay(TransitRefreshPolicy.detailTextDelayMs(now, fixTime, BUS_STALE_AFTER_SECONDS))
        }
    }
    val newestFixAge = newestFixAt?.let { (now - it).coerceAtLeast(0L) }
    val positionState = classifyLivePositionState(
        liveEnabled = liveEnabled,
        newestFixEpochSeconds = newestFixAt,
        lastSuccessfulFetchEpochSeconds = updatedAt,
        loading = loading,
        refreshFailed = error != null,
        nowEpochSeconds = now,
        staleAfterSeconds = BUS_STALE_AFTER_SECONDS,
    )
    val positionStatus = when (positionState) {
        LivePositionState.OFFLINE -> "Offline timetable estimates"
        LivePositionState.CONNECTING -> "Connecting to live GPS…"
        LivePositionState.UNAVAILABLE -> "Live GPS unavailable"
        LivePositionState.NO_POSITIONS -> "No GPS positions in latest response"
        LivePositionState.REFRESH_FAILED -> "Refresh failed · last GPS fix ${formatAge(newestFixAge ?: 0L)} ago"
        LivePositionState.LIVE -> "Live GPS · newest fix ${formatAge(newestFixAge ?: 0L)} ago"
        LivePositionState.STALE -> "Stale GPS · newest fix ${formatAge(newestFixAge ?: 0L)} ago"
    }
    val counts = buses.groupingBy(PmpmlLiveBus::routeNumber).eachCount()
    val heading = selectedBus?.let { "Route ${it.routeNumber}" }
        ?: scheduledSelection?.let { "Route ${it.routeNumber} · Selected trip" }
        ?: "Your bus routes"
    val shape = RoundedCornerShape(topStart = 21.dp, topEnd = 21.dp)
    Surface(modifier, color = busMapSurface, shape = shape, shadowElevation = 2.dp) {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            Box(
                dragModifier.fillMaxWidth().height(26.dp).clickable(onClick = onStepUp),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(width = 34.dp, height = 4.dp).background(busMapMuted.copy(alpha = .65f), RoundedCornerShape(3.dp)))
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
                if (selectedBus != null) {
                    Surface(shape = RoundedCornerShape(9.dp), color = busLineColor(selectedBus.routeNumber)) {
                        Text(selectedBus.routeNumber, Modifier.padding(horizontal = 9.dp, vertical = 8.dp), color = busMapBackground, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Column(Modifier.weight(1f).padding(start = if (selectedBus == null) 0.dp else 9.dp)) {
                    Text(
                        selectedBus?.let {
                            if (it.isEstimated) "Route ${it.routeNumber} · Selected trip"
                            else it.reportedLicensePlate ?: it.vehicleLabel ?: it.vehicleId ?: "Vehicle ID unavailable"
                        } ?: heading,
                        color = busMapText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    val route = selectedBus?.let { bus -> routes.firstOrNull { it.routeId == bus.routeId } }
                    val direction = scheduleMatch?.direction ?: route?.direction
                    val endpoints = route?.stops?.let { stops ->
                        if (stops.size >= 2) "${stops.first().name} → ${stops.last().name}" else null
                    }
                    Text(
                        scheduledSelection?.takeIf { selectedBus == null }?.let {
                            "${it.boardingStop} · ${Bus165Schedule.formatHm(it.departureMinutes)} · ${scheduledTripId ?: "schedule only"}"
                        } ?:
                        listOfNotNull(selectedBus?.let { "Route ${it.routeNumber}" }, direction, endpoints).joinToString(" · ").ifBlank {
                            if (!liveEnabled) "${buses.size} offline estimates" else positionStatus
                        },
                        color = busMapMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                SheetArrow("⌃", "Expand details", panelState != BusSheetState.FULL, onStepUp)
                SheetArrow("⌄", "Collapse details", panelState != BusSheetState.COLLAPSED, onStepDown)
            }
            Spacer(Modifier.height(7.dp))
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (liveEnabled && error != null) {
                    Text(
                        if (buses.isEmpty()) "Live refresh failed · $error" else "Refresh failed; showing last successful GPS positions. $error",
                        color = bus133aColor, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (selectedBus != null) {
                    val fixAge = (now - selectedBus.fixEpochSeconds).coerceAtLeast(0)
                    val route = routes.firstOrNull { it.routeId == selectedBus.routeId }
                    val liveNext = selectedBus.nextStopName ?: route?.stops?.firstOrNull { it.id == selectedBus.nextStopId }?.name
                    val matched = scheduleMatch?.takeIf {
                        it.confidence != PmpmlMatchConfidence.NONE && (!selectedBus.isEstimated || it.tripId == selectedBus.tripId)
                    }
                    run {
                        val targetPrediction = PmpmlLiveScheduleMatcher.predictionForStop(matched, selectedTargetStopName)
                        val targetRouteNumber = selectedTargetStopRouteId?.let { targetRouteId ->
                            routes.firstOrNull { it.routeId == targetRouteId }?.routeNumber
                        }
                        val targetIsOnSelectedDirection = selectedTargetStopName != null &&
                            (route?.stops?.any { normalizeStopName(it.name) == normalizeStopName(selectedTargetStopName) } == true ||
                                targetPrediction != null)
                        val targetRouteNumberMatches = targetRouteNumber?.let { it == selectedBus.routeNumber }
                            ?: scheduledSelection?.routeNumber?.let { it == selectedBus.routeNumber }
                            ?: false
                        val targetRouteMatches = selectedTargetStopName == null ||
                            (targetRouteNumberMatches && targetIsOnSelectedDirection)
                        val selectedTargetAlreadyPassed = selectedTargetStopName != null && targetRouteMatches &&
                            matched?.confidence == PmpmlMatchConfidence.HIGH && targetPrediction == null
                        val canFollow = TransitIslandTrackerPolicy.isTrackable(selectedBus) && targetRouteMatches &&
                            !selectedTargetAlreadyPassed && (!selectedBus.isEstimated || selectedTargetStopName == null || targetPrediction != null)
                        if (selectedTargetStopName != null) {
                            Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Target stop", color = busMapMuted, fontSize = 10.sp)
                                    Text(selectedTargetStopName, color = busMapText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Text("Clear", color = busLineColor(selectedBus.routeNumber), fontSize = 11.sp,
                                    modifier = Modifier.clickable(onClick = onClearTargetStop).padding(8.dp))
                            }
                        }
                        Surface(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .clickable(enabled = canFollow) { onPublishIsland(selectedBus, matched, selectedTargetStopName) },
                            shape = RoundedCornerShape(12.dp),
                            color = busLineColor(selectedBus.routeNumber).copy(alpha = if (canFollow) .18f else .08f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, busLineColor(selectedBus.routeNumber).copy(alpha = if (canFollow) .65f else .25f)),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    when {
                                        selectedTargetStopName != null && !targetRouteMatches -> "Choose a stop on this bus route"
                                        selectedTargetAlreadyPassed -> "That stop is behind this bus"
                                        selectedBus.isEstimated && selectedTargetStopName != null && !canFollow -> "No offline trip prediction to this stop"
                                        selectedTargetStopName != null && canFollow -> "Follow Route ${selectedBus.routeNumber} to $selectedTargetStopName"
                                        selectedBus.isEstimated && canFollow -> "Follow this offline trip in Super Island"
                                        selectedBus.isEstimated -> "Trip identity unavailable for Island tracking"
                                        canFollow -> "Follow this live bus in Super Island"
                                        else -> "Stable live bus ID unavailable"
                                    },
                                    color = if (canFollow) busMapText else busMapMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        islandStatus?.let {
                            Text(it, color = busMapMuted, fontSize = 10.sp)
                            if (it.startsWith("Android notifications are off", ignoreCase = true) || it.contains("notification permission", ignoreCase = true)) {
                                Text(
                                    "Open Nimbule notification settings",
                                    color = busLineColor(selectedBus.routeNumber),
                                    fontSize = 10.sp,
                                    modifier = Modifier.clickable(onClick = onOpenNotificationSettings),
                                )
                            }
                        }
                    }
                    val nextStop = matched?.nextStop ?: liveNext
                    if (selectedBus.isEstimated) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DetailMetric("Scheduled next stop", nextStop ?: "Unavailable", Modifier.weight(1f))
                            DetailMetric("Schedule ETA", selectedBus.nextStopArrivalEpochSeconds?.let { formatTransitDuration((it - now).coerceAtLeast(0)) } ?: "At final stop", Modifier.weight(1f))
                            DetailMetric("Trip", selectedBus.tripId ?: "—", Modifier.weight(1f))
                        }
                        if (matched?.upcomingStops?.isNotEmpty() == true) {
                            HorizontalDivider(color = Color.White.copy(alpha = .09f))
                            Text("Remaining journey · offline schedule", color = busMapText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            matched.upcomingStops.forEachIndexed { index, stop ->
                                Row(Modifier.fillMaxWidth().heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.padding(end = 7.dp).size(7.dp).background(if (index == 0) busLineColor(selectedBus.routeNumber) else busMapMuted, CircleShape))
                                    Text(stop.name, color = if (index == 0) busMapText else busMapMuted, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(formatBusTime(stop.scheduledEpochSeconds), color = busMapMuted, fontSize = 10.sp, modifier = Modifier.width(66.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                                }
                            }
                            Text("Stops and times are timetable estimates, not live vehicle predictions.", color = busMapMuted, fontSize = 9.sp)
                        } else {
                            Text("Remaining stops are unavailable for this trip match.", color = busMapMuted, fontSize = 10.sp)
                        }
                    } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(nextStop?.let { "Next stop · $it" } ?: "Next stop unavailable", color = busMapMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                matched?.distanceToNextStopMeters?.let { if (fixAge > BUS_STALE_AFTER_SECONDS) "Last fix · ${it} m away" else "$it m away" } ?: "Distance unavailable",
                                color = busMapText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Text(
                            if (fixAge > BUS_STALE_AFTER_SECONDS) "GPS stale · ${formatAge(fixAge)}" else "GPS · ${formatAge(fixAge)} old",
                            color = if (fixAge > BUS_STALE_AFTER_SECONDS) bus133aColor else busMapMuted,
                            fontSize = 11.sp, fontWeight = FontWeight.Medium,
                        )
                    }
                    if (liveEnabled && selectedBus.routeNumber in setOf("165", "133A")) {
                        val fresh = fixAge <= BUS_STALE_AFTER_SECONDS
                        val reliable = matched?.confidence == PmpmlMatchConfidence.HIGH
                        val delayLabel = when {
                            !reliable -> "Schedule match uncertain"
                            matched!!.delaySeconds > 120 -> "${(matched.delaySeconds + 30) / 60} min late"
                            matched.delaySeconds < -120 -> "${(-matched.delaySeconds + 30) / 60} min early"
                            else -> "On time"
                        }
                        Text(
                            if (fresh) delayLabel else "Last schedule estimate · $delayLabel",
                            color = if (reliable && matched!!.delaySeconds > 120) bus133aColor else busMapMuted,
                            fontSize = 11.sp, fontWeight = FontWeight.Medium,
                        )
                        val predicted = matched?.estimatedArrivalEpochSeconds
                        val predictionUsable = reliable && fresh && predicted != null && predicted > now
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val scheduled = matched?.scheduledArrivalEpochSeconds
                            DetailMetric("Scheduled arrival", scheduled?.let(::formatBusTime) ?: "—", Modifier.weight(1f))
                            DetailMetric(
                                if (predictionUsable) "Estimated arrival" else "Last ETA",
                                when {
                                    predictionUsable -> formatBusTime(predicted!!)
                                    predicted != null -> "Outdated · ${formatBusTime(predicted)}"
                                    else -> "Unavailable"
                                },
                                Modifier.weight(1f),
                                warning = !predictionUsable,
                            )
                            DetailMetric("Trip started", matched?.tripDepartureEpochSeconds?.let(::formatBusTime) ?: "—", Modifier.weight(1f))
                        }
                        if (matched?.upcomingStops?.isNotEmpty() == true) {
                            HorizontalDivider(color = Color.White.copy(alpha = .09f))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Upcoming stops", color = busMapText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Text("Scheduled     ETA", color = busMapMuted, fontSize = 9.sp)
                            }
                            matched.upcomingStops.forEachIndexed { index, stop ->
                                val etaAvailable = predictionUsable && stop.estimatedEpochSeconds > now
                                Row(Modifier.fillMaxWidth().heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.padding(end = 7.dp).size(7.dp).background(if (index == 0) busLineColor(selectedBus.routeNumber) else busMapMuted, CircleShape))
                                    Text(stop.name, color = if (index == 0) busMapText else busMapMuted, fontSize = 11.sp, fontWeight = if (index == 0) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(formatBusTime(stop.scheduledEpochSeconds), color = busMapMuted, fontSize = 10.sp, modifier = Modifier.width(58.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                                    Text(if (etaAvailable) formatBusTime(stop.estimatedEpochSeconds) else "—", color = if (etaAvailable) busMapText else busMapMuted, fontSize = 10.sp, modifier = Modifier.width(58.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                                }
                            }
                            Text(
                                when {
                                    !fresh -> "ETA hidden because the GPS fix is stale."
                                    !reliable -> "ETA hidden because the schedule match is uncertain."
                                    else -> "Estimated from the timetable and latest GPS fix."
                                },
                                color = busMapMuted, fontSize = 9.sp,
                            )
                        }
                    } else if (selectedBus.isEstimated) {
                        Text("Offline timetable estimate · road delays are not included.", color = busMapMuted, fontSize = 10.sp)
                    }
                } else if (scheduledSelection != null) {
                    val departureEpoch = java.time.LocalDate.ofEpochDay(scheduledSelection.serviceDateEpochDay)
                        .atStartOfDay(ZoneId.of("Asia/Kolkata")).toEpochSecond() + scheduledSelection.departureMinutes * 60L
                    val remainingSeconds = departureEpoch - java.time.Instant.now().atZone(ZoneId.of("Asia/Kolkata")).toEpochSecond()
                    val scheduledStatus = when {
                        scheduledTripId == null -> "No exact offline trip match is available for this stop and time. This is a scheduled departure only; no vehicle position is inferred."
                        remainingSeconds > 0 -> "Scheduled to depart at ${Bus165Schedule.formatHm(scheduledSelection.departureMinutes)} · starts in ${formatTransitDuration(remainingSeconds)}."
                        remainingSeconds < -7_200L -> "This timetable departure has passed. No active vehicle position is inferred."
                        else -> null
                    }
                    scheduledStatus?.let { Text(it, color = busMapMuted, fontSize = 11.sp) }
                    if (scheduledTripId != null) {
                        DetailMetric("Tracking source", "Offline timetable · $scheduledTripId")
                        DetailMetric("Boarding stop", scheduledSelection.boardingStop)
                        DetailMetric("Scheduled boarding", Bus165Schedule.formatHm(scheduledSelection.departureMinutes))
                    }
                } else {
                    if (selectedTargetStopName != null) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Target · $selectedTargetStopName", color = busMapText, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            Text("Clear", color = busMapMuted, fontSize = 11.sp,
                                modifier = Modifier.clickable(onClick = onClearTargetStop).padding(8.dp))
                        }
                    } else {
                        Text("Tap a stop on the map to choose your destination, then tap the bus you want to follow.", color = busMapMuted, fontSize = 11.sp)
                    }
                    routeNumbers.forEach { routeNumber ->
                        val color = busLineColor(routeNumber)
                        val routeCount = counts[routeNumber] ?: 0
                        Row(Modifier.fillMaxWidth().heightIn(min = 42.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = RoundedCornerShape(8.dp), color = color) {
                                Text(routeNumber, Modifier.padding(horizontal = 9.dp, vertical = 7.dp), color = busMapBackground, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Text("Route $routeNumber", color = busMapText, fontSize = 12.sp, modifier = Modifier.weight(1f).padding(start = 9.dp))
                            Text(if (liveEnabled) "$routeCount buses" else "$routeCount estimates", color = if (routeCount > 0) color else busMapMuted, fontSize = 11.sp)
                        }
                    }
                    if (liveEnabled && buses.isEmpty() && !loading && error == null) Text(positionStatus, color = busMapMuted, fontSize = 11.sp)
                    if (!liveEnabled && buses.isEmpty() && !loading) Text(if (routes.none { it.routeNumber in setOf("165", "133A") }) "Offline bus routes are unavailable." else "No scheduled trips are active at this time.", color = busMapMuted, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun SheetArrow(label: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).semantics { contentDescription = description }.clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (enabled) busMapText else busMapMuted.copy(alpha = .35f), fontSize = 16.sp)
    }
}

@Composable
private fun DetailMetric(label: String, value: String, modifier: Modifier = Modifier, warning: Boolean = false) {
    Column(modifier.padding(vertical = 2.dp)) {
        Text(label, color = busMapMuted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, color = if (warning) bus133aColor else busMapText, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private fun normalizeRouteNumber(value: String): String = value.trim().filterNot(Char::isWhitespace).uppercase()

private fun normalizeStopName(value: String): String = value.lowercase().replace(Regex("[^a-z0-9]"), "")

private fun formatTransitDuration(seconds: Long): String {
    val minutes = (seconds + 59L) / 60L
    val hours = minutes / 60L
    val remainder = minutes % 60L
    return if (hours > 0) "${hours}h ${remainder}m" else "${minutes}m"
}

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
