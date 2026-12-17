package app.nimbule.data

import android.content.Context
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.GZIPInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

data class PmpmlMapPoint(val latitude: Double, val longitude: Double)

data class PmpmlMapStop(
    val id: String,
    val name: String,
    val point: PmpmlMapPoint,
)

data class PmpmlMapRoute(
    val routeId: String,
    val routeNumber: String,
    val direction: String,
    val title: String,
    val path: List<PmpmlMapPoint>,
    val stops: List<PmpmlMapStop>,
)

data class PmpmlRouteCatalogEntry(
    val routeId: String,
    val routeNumber: String,
    val longName: String,
    val direction: String,
    val origin: String,
    val destination: String,
    val encodedPolyline: String,
    val tripsCount: Int,
)

object PmpmlRouteCatalog {
    fun matchingRouteNumbers(entries: List<PmpmlRouteCatalogEntry>, query: String, limit: Int = 30): List<String> {
        val normalizedQuery = normalize(query)
        if (normalizedQuery.isEmpty()) return emptyList()
        return entries.asSequence().map(PmpmlRouteCatalogEntry::routeNumber).distinct()
            .filter { normalize(it).contains(normalizedQuery) }
            .sortedWith(compareBy<String> { it.toLongOrNull() ?: Long.MAX_VALUE }.thenBy(String::uppercase))
            .take(limit.coerceAtLeast(0)).toList()
    }

    fun routeNumbersById(entries: List<PmpmlRouteCatalogEntry>, routeNumber: String): Map<String, String> {
        val normalizedRouteNumber = normalize(routeNumber)
        if (normalizedRouteNumber.isEmpty()) return emptyMap()
        return entries.filter { normalize(it.routeNumber) == normalizedRouteNumber }
            .associate { it.routeId to it.routeNumber }
    }

    private fun normalize(value: String): String = value.trim().filterNot(Char::isWhitespace).uppercase()
}

data class PmpmlLiveBus(
    val entityKey: String,
    val routeId: String,
    val routeNumber: String,
    val latitude: Double,
    val longitude: Double,
    val bearingDegrees: Float?,
    val fixEpochSeconds: Long,
    val nextStopId: String?,
    val nextStopArrivalEpochSeconds: Long?,
    val currentStatus: String?,
    val isEstimated: Boolean = false,
    val nextStopName: String? = null,
    val vehicleId: String? = null,
    val tripId: String? = null,
    val reportedLicensePlate: String? = null,
    val vehicleLabel: String? = null,
)

data class PmpmlLiveSnapshot(
    val buses: List<PmpmlLiveBus>,
    val tripUpdatesAvailable: Boolean,
)

object PmpmlLiveDataSource {
    private const val CHARTR_BASE = "https://prod-pmpml-routesapi.chartr.in"
    private const val RECLAIM_BASE = "https://maps.reclaim.city/pmpml/rt"
    private const val CHARTR_API_KEY = "test"
    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 8_000
    private const val MAX_RESPONSE_BYTES = 4 * 1024 * 1024

    private val routeSpecs = listOf(
        RouteSpec("165", "247", "165DOWN"),
        RouteSpec("165", "248", "165UP"),
        RouteSpec("133A", "116", "133ADOWN"),
        RouteSpec("133A", "117", "133AUP"),
    )
    internal class RouteDetailsLruCache(
        private val maxEntries: Int,
        private val maxGeometryUnits: Int = Int.MAX_VALUE,
    ) {
        init {
            require(maxEntries > 0 && maxGeometryUnits > 0)
        }

        private data class Entry(val route: PmpmlMapRoute, val weight: Int)
        private val entries = LinkedHashMap<String, Entry>(16, 0.75f, true)
        private var totalWeight = 0

        @Synchronized fun get(routeId: String): PmpmlMapRoute? = entries[routeId]?.route

        @Synchronized fun put(routeId: String, route: PmpmlMapRoute) {
            entries.remove(routeId)?.let { totalWeight -= it.weight }
            val weight = route.path.size + route.stops.size
            if (weight > maxGeometryUnits) return
            while (entries.isNotEmpty() && (entries.size >= maxEntries || totalWeight + weight > maxGeometryUnits)) {
                val eldest = entries.entries.iterator().next()
                totalWeight -= eldest.value.weight
                entries.remove(eldest.key)
            }
            entries[routeId] = Entry(route, weight)
            totalWeight += weight
        }
    }

    private val routeDetailsCache = RouteDetailsLruCache(maxEntries = 32, maxGeometryUnits = 50_000)
    private val routeDetailLoads = ConcurrentHashMap<String, FutureTask<PmpmlMapRoute>>()
    private const val ROUTE_CATALOG_CACHE_MAX_AGE_MS = 24L * 60L * 60L * 1_000L

    private data class LiveBusTripJoin(val bus: PmpmlLiveBus, val tripId: String, val stopId: String?)

    /** Route geometry and stop coordinates bundled for a network-free map. */
    fun loadBundledRoutes(context: Context): List<PmpmlMapRoute> {
        val routes = org.json.JSONArray(context.assets.open("bus/pmpml-routes.json").bufferedReader().use { it.readText() })
        return (0 until routes.length()).mapNotNull { index ->
            val item = routes.optJSONObject(index) ?: return@mapNotNull null
            val path = decodePolyline(item.optString("polyline"))
            if (path.size < 2) return@mapNotNull null
            val stopsJson = item.optJSONArray("stops")
            val stops = if (stopsJson == null) emptyList() else (0 until stopsJson.length()).mapNotNull { stopIndex ->
                val stop = stopsJson.optJSONObject(stopIndex) ?: return@mapNotNull null
                val latitude = stop.optDouble("lat", Double.NaN)
                val longitude = stop.optDouble("lon", Double.NaN)
                if (!latitude.isFinite() || !longitude.isFinite()) return@mapNotNull null
                PmpmlMapStop(stop.optString("id"), stop.optString("name"), PmpmlMapPoint(latitude, longitude))
            }
            PmpmlMapRoute(
                routeId = item.optString("routeId"),
                routeNumber = item.optString("routeNumber"),
                direction = item.optString("direction"),
                title = item.optString("title"),
                path = path,
                stops = stops,
            )
        }.also { if (it.size != 4) throw IOException("Bundled bus route map is incomplete") }
    }

    /** Loads just the four user-selected route variants; full-network route data is not downloaded. */
    fun loadRoutes(): List<PmpmlMapRoute> = routeSpecs.map { spec ->
        val response = getJson("$CHARTR_BASE/transit_route_details?route=${spec.chartrName}", chartr = true)
        val routes = response.optJSONArray("transit_route")
            ?: throw IOException("Chartr returned no route details for ${spec.chartrName}")
        val route = (0 until routes.length()).asSequence()
            .map { routes.optJSONObject(it) }
            .filterNotNull()
            .firstOrNull { it.optString("id") == spec.routeId }
            ?: throw IOException("Chartr did not return the expected ${spec.chartrName} route")

        val path = decodePolyline(route.optString("polyline"))
        if (path.size < 2) throw IOException("Chartr route geometry is incomplete for ${spec.chartrName}")
        val stopArray = route.optJSONArray("stops")
        val stops = if (stopArray == null) emptyList() else (0 until stopArray.length()).mapNotNull { index ->
            val stop = stopArray.optJSONObject(index) ?: return@mapNotNull null
            val lat = stop.optDouble("lat", Double.NaN)
            val lon = stop.optDouble("lon", Double.NaN)
            if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return@mapNotNull null
            PmpmlMapStop(stop.optString("stop_id"), stop.optString("name"), PmpmlMapPoint(lat, lon))
        }
        PmpmlMapRoute(
            routeId = spec.routeId,
            routeNumber = spec.number,
            direction = if (spec.chartrName.endsWith("DOWN")) "Down" else "Up",
            title = route.optString("long_name", spec.chartrName),
            path = path,
            stops = stops,
        )
    }

    /** Loads the route-number catalogue on demand and retains it locally for one day. */
    fun loadRouteCatalog(context: Context): List<PmpmlRouteCatalogEntry> {
        val cacheFile = File(context.cacheDir, "pmpml-route-catalog-v1.json")
        val cached = readRouteCatalog(cacheFile)
        if (cached != null && System.currentTimeMillis() - cacheFile.lastModified() < ROUTE_CATALOG_CACHE_MAX_AGE_MS) {
            return cached
        }
        return try {
            val response = getJson("$CHARTR_BASE/routes", chartr = true)
            val parsed = parseRouteCatalog(response)
            if (parsed.isEmpty()) throw IOException("Chartr returned an empty PMPML route catalogue")
            val temporary = File(context.cacheDir, "pmpml-route-catalog-v1.tmp")
            temporary.writeText(response.toString(), Charsets.UTF_8)
            if (!temporary.renameTo(cacheFile)) {
                cacheFile.delete()
                if (!temporary.renameTo(cacheFile)) temporary.delete()
            }
            parsed
        } catch (failure: Exception) {
            TransitRefreshPolicy.propagateCancellation(failure)
            cached ?: throw IOException("Could not load the PMPML route catalogue", failure)
        }
    }

    /** Loads stops and geometry only for the selected public route's direction variants. */
    fun loadRouteDetails(entry: PmpmlRouteCatalogEntry): PmpmlMapRoute {
        routeDetailsCache.get(entry.routeId)?.let { return it }
        val candidate = FutureTask { loadRouteDetailsUncached(entry) }
        val existing = routeDetailLoads.putIfAbsent(entry.routeId, candidate)
        val task = existing ?: candidate.also { it.run() }
        if (existing == null) routeDetailLoads.remove(entry.routeId, candidate)
        return try {
            task.get()
        } catch (interrupted: InterruptedException) {
            Thread.currentThread().interrupt()
            throw CancellationException("Cancelled while loading route ${entry.routeNumber}").apply {
                initCause(interrupted)
            }
        } catch (failed: ExecutionException) {
            val cause = failed.cause ?: failed
            if (cause is CancellationException) throw cause
            throw cause as? IOException ?: IOException("Could not load route ${entry.routeNumber}", cause)
        }
    }

    private fun loadRouteDetailsUncached(entry: PmpmlRouteCatalogEntry): PmpmlMapRoute {
        routeDetailsCache.get(entry.routeId)?.let { return it }
        return run {
                val detail = try {
                    val routeName = entry.longName.substringBefore(" towards ")
                    val encodedName = URLEncoder.encode(routeName, Charsets.UTF_8.name())
                    val response = getJson("$CHARTR_BASE/transit_route_details?route=$encodedName", chartr = true)
                    val routeArray = response.optJSONArray("transit_route")
                        ?: throw IOException("Chartr returned no details for ${entry.longName}")
                    val route = (0 until routeArray.length()).asSequence()
                        .mapNotNull(routeArray::optJSONObject)
                        .firstOrNull { it.optString("id") == entry.routeId }
                        ?: throw IOException("Chartr returned no matching variant for ${entry.longName}")
                    val path = decodePolyline(route.optString("polyline")).ifEmpty { decodePolyline(entry.encodedPolyline) }
                    if (path.size < 2) throw IOException("Route geometry is unavailable for ${entry.longName}")
                    val stopsJson = route.optJSONArray("stops")
                    val stops = if (stopsJson == null) emptyList() else (0 until stopsJson.length()).mapNotNull { index ->
                        val stop = stopsJson.optJSONObject(index) ?: return@mapNotNull null
                        val latitude = stop.optDouble("lat", Double.NaN)
                        val longitude = stop.optDouble("lon", Double.NaN)
                        if (!latitude.isFinite() || !longitude.isFinite() || latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return@mapNotNull null
                        PmpmlMapStop(stop.optString("stop_id"), stop.optString("name"), PmpmlMapPoint(latitude, longitude))
                    }
                    PmpmlMapRoute(entry.routeId, entry.routeNumber, entry.direction, entry.longName, path, stops)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    TransitRefreshPolicy.propagateCancellation(failure)
                    val fallbackPath = decodePolyline(entry.encodedPolyline)
                    if (fallbackPath.size < 2) throw IOException("Route geometry is unavailable for ${entry.longName}", failure)
                    PmpmlMapRoute(entry.routeId, entry.routeNumber, entry.direction, entry.longName, fallbackPath, emptyList())
                }
                routeDetailsCache.put(entry.routeId, detail)
                detail
        }
    }

    internal fun parseRouteCatalog(root: JSONObject): List<PmpmlRouteCatalogEntry> {
        val routeArray = root.optJSONArray("routes") ?: return emptyList()
        return buildList {
            for (index in 0 until routeArray.length()) {
                val route = routeArray.optJSONObject(index) ?: continue
                if (!route.optString("agency").equals("PMPML", ignoreCase = true)) continue
                val city = route.optString("city")
                if (city.isNotBlank() && !city.equals("pun", ignoreCase = true) && !city.equals("pune", ignoreCase = true)) continue
                val routeId = route.optString("id").takeIf(String::isNotBlank) ?: continue
                val routeNumber = route.optString("route").trim().uppercase()
                    .takeIf { it.isNotBlank() && it != "NAN" } ?: continue
                val longName = route.optString("long_name").ifBlank { route.optString("description") }
                    .takeIf(String::isNotBlank) ?: continue
                val directionText = "$longName ${route.optString("description")}".uppercase()
                val direction = when {
                    directionText.contains("DOWN") -> "Down"
                    directionText.contains("UP") -> "Up"
                    else -> "Direction ${route.optInt("direction", -1).takeIf { it >= 0 }?.plus(1) ?: "?"}"
                }
                add(
                    PmpmlRouteCatalogEntry(
                        routeId = routeId,
                        routeNumber = routeNumber,
                        longName = longName,
                        direction = direction,
                        origin = route.optString("start"),
                        destination = route.optString("end"),
                        encodedPolyline = route.optString("polyline"),
                        tripsCount = route.optInt("trips_count"),
                    ),
                )
            }
        }.distinctBy(PmpmlRouteCatalogEntry::routeId)
    }

    private fun readRouteCatalog(file: File): List<PmpmlRouteCatalogEntry>? = runCatching {
        if (!file.isFile || file.length() <= 0L || file.length() > MAX_RESPONSE_BYTES) return null
        parseRouteCatalog(JSONObject(file.readText(Charsets.UTF_8))).takeIf { it.isNotEmpty() }
    }.getOrNull()

    /** Returns GPS fixes from GTFS-Realtime, including timestamps so the UI can mark stale buses. */
    suspend fun loadLiveSnapshot(routeNumbersById: Map<String, String> = routeSpecs.associate { it.routeId to it.number }): PmpmlLiveSnapshot {
        currentCoroutineContext().ensureActive()
        if (routeNumbersById.isEmpty()) return PmpmlLiveSnapshot(emptyList(), false)
        val response = getJson("$RECLAIM_BASE/vehicle_positions.json", chartr = false)
        currentCoroutineContext().ensureActive()
        val entities = response.optJSONArray("entity") ?: return PmpmlLiveSnapshot(emptyList(), false)
        val candidates = buildList {
            for (index in 0 until entities.length()) {
                val entity = entities.optJSONObject(index) ?: continue
                val vehicle = entity.optJSONObject("vehicle") ?: continue
                val trip = vehicle.optJSONObject("trip") ?: continue
                val routeId = trip.optString("routeId")
                val routeNumber = routeNumbersById[routeId] ?: continue
                val position = vehicle.optJSONObject("position") ?: continue
                val latitude = position.optDouble("latitude", Double.NaN)
                val longitude = position.optDouble("longitude", Double.NaN)
                if (!latitude.isFinite() || !longitude.isFinite() || latitude !in -90.0..90.0 || longitude !in -180.0..180.0) continue
                val timestamp = vehicle.optString("timestamp").toLongOrNull() ?: continue
                val bearing = position.optDouble("bearing", Double.NaN).takeIf(Double::isFinite)?.toFloat()
                val tripId = trip.optString("tripId")
                val stopId = vehicle.optString("stopId").takeIf(String::isNotBlank)
                val vehicleId = vehicle.optJSONObject("vehicle")?.optString("id")?.takeIf(String::isNotBlank)
                    ?: vehicle.optString("vehicleId").takeIf(String::isNotBlank)
                add(
                    LiveBusTripJoin(
                        bus = PmpmlLiveBus(
                        entityKey = PmpmlVehicleIdentity.key(
                            routeId = routeId,
                            entityId = entity.optString("id").takeIf(String::isNotBlank),
                            vehicleId = vehicleId,
                            tripId = tripId,
                            fixEpochSeconds = timestamp,
                            entityIndex = index,
                        ),
                        routeId = routeId,
                        routeNumber = routeNumber,
                        latitude = latitude,
                        longitude = longitude,
                        bearingDegrees = bearing,
                        fixEpochSeconds = timestamp,
                        nextStopId = stopId,
                        nextStopArrivalEpochSeconds = null,
                        currentStatus = vehicle.optString("currentStatus").takeIf(String::isNotBlank),
                        vehicleId = vehicleId,
                        tripId = tripId.takeIf(String::isNotBlank),
                        reportedLicensePlate = vehicle.optJSONObject("vehicle")?.optString("licensePlate")
                            ?.takeIf(String::isNotBlank),
                        vehicleLabel = vehicle.optJSONObject("vehicle")?.optString("label")?.takeIf(String::isNotBlank),
                        ),
                        tripId = tripId,
                        stopId = stopId,
                    ),
                )
            }
        }
        val tripIds = candidates.asSequence().map(LiveBusTripJoin::tripId).filter(String::isNotBlank).toSet()
        currentCoroutineContext().ensureActive()
        val tripUpdates = if (tripIds.isEmpty()) null else try {
            getJson("$RECLAIM_BASE/trip_updates.json", chartr = false)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        currentCoroutineContext().ensureActive()
        val arrivalByTripAndStop = HashMap<String, HashMap<String, Long>>()
        tripUpdates?.optJSONArray("entity")?.let { tripEntities ->
            for (index in 0 until tripEntities.length()) {
                val tripUpdate = tripEntities.optJSONObject(index)?.optJSONObject("tripUpdate") ?: continue
                val tripId = tripUpdate.optJSONObject("trip")?.optString("tripId").orEmpty()
                if (tripId !in tripIds) continue
                val stopUpdates = tripUpdate.optJSONArray("stopTimeUpdate") ?: continue
                for (stopIndex in 0 until stopUpdates.length()) {
                    val stopUpdate = stopUpdates.optJSONObject(stopIndex) ?: continue
                    val stopId = stopUpdate.optString("stopId")
                    val arrival = stopUpdate.optJSONObject("arrival")?.optString("time")?.toLongOrNull()
                        ?: stopUpdate.optJSONObject("departure")?.optString("time")?.toLongOrNull()
                    if (stopId.isNotBlank() && arrival != null) {
                        arrivalByTripAndStop.getOrPut(tripId, ::HashMap)[stopId] = arrival
                    }
                }
            }
        }
        val buses = candidates.map { candidate ->
            candidate.bus.copy(
                nextStopArrivalEpochSeconds = if (candidate.tripId.isNotBlank() && candidate.stopId != null) {
                    arrivalByTripAndStop[candidate.tripId]?.get(candidate.stopId)
                } else null,
            )
        }.distinctBy(PmpmlLiveBus::entityKey)
        return PmpmlLiveSnapshot(buses, tripUpdates != null)
    }

    private fun getJson(url: String, chartr: Boolean): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            useCaches = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Accept-Encoding", "gzip")
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("User-Agent", "Nimbule Android transit map")
            if (chartr) setRequestProperty("x-api-key", CHARTR_API_KEY)
        }
        try {
            val code = connection.responseCode
            val rawStream = if (code in 200..299) connection.inputStream else connection.errorStream
                ?: throw IOException("Transit service returned HTTP $code")
            val stream = if (connection.contentEncoding.equals("gzip", ignoreCase = true)) {
                GZIPInputStream(rawStream)
            } else rawStream
            val bytes = stream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > MAX_RESPONSE_BYTES) throw IOException("Transit response exceeded the size limit")
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            if (code !in 200..299) throw IOException("Transit service returned HTTP $code")
            return JSONObject(bytes.toString(Charsets.UTF_8))
        } finally {
            connection.disconnect()
        }
    }

    internal fun decodePolyline(encoded: String): List<PmpmlMapPoint> {
        if (encoded.isEmpty()) return emptyList()
        val result = ArrayList<PmpmlMapPoint>(encoded.length / 4)
        var index = 0
        var latitude = 0
        var longitude = 0
        while (index < encoded.length) {
            var shift = 0
            var value = 0
            var chunk: Int
            do {
                if (index >= encoded.length || shift > 30) return emptyList()
                chunk = encoded[index++].code - 63
                if (chunk !in 0..63) return emptyList()
                value = value or ((chunk and 0x1f) shl shift)
                shift += 5
            } while (chunk >= 0x20)
            latitude += if (value and 1 != 0) (value shr 1).inv() else value shr 1

            shift = 0
            value = 0
            do {
                if (index >= encoded.length || shift > 30) return emptyList()
                chunk = encoded[index++].code - 63
                if (chunk !in 0..63) return emptyList()
                value = value or ((chunk and 0x1f) shl shift)
                shift += 5
            } while (chunk >= 0x20)
            longitude += if (value and 1 != 0) (value shr 1).inv() else value shr 1
            result += PmpmlMapPoint(latitude / 100_000.0, longitude / 100_000.0)
        }
        return result
    }

    private data class RouteSpec(val number: String, val routeId: String, val chartrName: String)
}
