package app.nimbule.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat

/**
 * Best-effort last known location; falls back to Bangalore (user is IN) if denied/unavailable.
 */
object LocationResolver {
    /** Default when permission or fix is missing — Bengaluru. */
    const val FALLBACK_LAT = 12.9716
    const val FALLBACK_LON = 77.5946

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun resolve(context: Context): Pair<Double, Double> {
        if (!hasLocationPermission(context)) {
            return FALLBACK_LAT to FALLBACK_LON
        }
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(
            LocationManager.FUSED_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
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

        return if (best != null) {
            best.latitude to best.longitude
        } else {
            FALLBACK_LAT to FALLBACK_LON
        }
    }
}
