package app.nimbule.data

/** Stable marker identity from GTFS-Realtime identifiers, with an explicitly ephemeral fallback. */
internal object PmpmlVehicleIdentity {
    fun key(
        routeId: String,
        entityId: String?,
        vehicleId: String?,
        tripId: String?,
        fixEpochSeconds: Long,
        entityIndex: Int,
    ): String {
        entityId?.trim()?.takeIf(String::isNotEmpty)?.let { return "$routeId:entity:$it" }
        vehicleId?.trim()?.takeIf(String::isNotEmpty)?.let { return "$routeId:vehicle:$it" }
        tripId?.trim()?.takeIf(String::isNotEmpty)?.let { return "$routeId:trip:$it" }
        return "$routeId:fix:$fixEpochSeconds:$entityIndex"
    }
}
