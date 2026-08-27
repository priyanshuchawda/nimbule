package app.nimbule.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat

/**
 * Resolution order:
 * 1) Last known GPS/network/fused fix (when permission granted)
 * 2) Previously saved coords (from an earlier successful fix)
 * 3) Pune fallback
 */
object LocationResolver {
    /** Default when permission or fix is missing — Pune. */
    const val FALLBACK_LAT = 18.5204
    const val FALLBACK_LON = 73.8567
    const val FALLBACK_LABEL = "Pune"

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun lastKnownOrNull(context: Context): Pair<Double, Double>? {
        if (!hasLocationPermission(context)) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(
            LocationManager.FUSED_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        )
        val best = providers
            .asSequence()
            .mapNotNull { provider ->
                try {
                    lm.getLastKnownLocation(provider)
                } catch (_: SecurityException) {
                    null
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
            .maxByOrNull { it.time }
        return best?.let { it.latitude to it.longitude }
    }

    /**
     * @param savedCoords last coords we successfully used / persisted
     */
    fun resolve(context: Context, savedCoords: Pair<Double, Double>? = null): Pair<Double, Double> {
        lastKnownOrNull(context)?.let { return it }
        savedCoords?.let { return it }
        return FALLBACK_LAT to FALLBACK_LON
    }
}
