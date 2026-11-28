package app.nimbule.workers

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.nimbule.data.LocationResolver
import app.nimbule.data.OpenMeteoClient
import app.nimbule.data.WeatherRepository
import app.nimbule.widgets.GlanceCapsuleWidget
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class WeatherRefreshWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val repo = WeatherRepository(applicationContext)
            val lastKnown = LocationResolver.lastKnownOrNull(applicationContext)
            val saved = repo.coordsOrNull()
            val (lat, lon) = when {
                lastKnown != null -> lastKnown
                saved != null -> saved
                else -> LocationResolver.FALLBACK_LAT to LocationResolver.FALLBACK_LON
            }
            // Persist whenever we have a device fix so next run works offline-of-GPS
            if (lastKnown != null) {
                repo.saveCoords(lat, lon)
            } else if (saved == null) {
                repo.saveCoords(lat, lon) // Pune default once
            }
            val snapshot = withContext(Dispatchers.IO) {
                OpenMeteoClient().fetchCurrent(lat, lon, System.currentTimeMillis())
            }
            repo.save(snapshot)
            GlanceCapsuleWidget().updateAll(applicationContext)
            app.nimbule.widgets.WeatherBubbleWidget().updateAll(applicationContext)
            app.nimbule.widgets.NowWidget().updateAll(applicationContext)
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE = "nimbule_weather_refresh"

        fun enqueue(context: Context) {
            val manager = WorkManager.getInstance(context.applicationContext)
            val request = OneTimeWorkRequestBuilder<WeatherRefreshWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            manager.enqueueUniqueWork(UNIQUE + "_now", ExistingWorkPolicy.KEEP, request)
        }

        fun enqueuePeriodic(context: Context) {
            val manager = WorkManager.getInstance(context.applicationContext)
            manager.enqueueUniquePeriodicWork(
                UNIQUE,
                ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<WeatherRefreshWorker>(30, TimeUnit.MINUTES)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build(),
            )
        }
    }
}
