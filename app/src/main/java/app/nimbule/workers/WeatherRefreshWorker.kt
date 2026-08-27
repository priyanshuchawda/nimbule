package app.nimbule.workers

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.nimbule.data.LocationResolver
import app.nimbule.data.OpenMeteoClient
import app.nimbule.data.WeatherRepository
import app.nimbule.widgets.GlanceCapsuleWidget
import java.util.concurrent.TimeUnit

class WeatherRefreshWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val repo = WeatherRepository(applicationContext)
            val (lat, lon) = repo.coordsOrNull() ?: LocationResolver.resolve(applicationContext).also { (la, lo) ->
                repo.saveCoords(la, lo)
            }
            val snapshot = OpenMeteoClient().fetchCurrent(lat, lon, System.currentTimeMillis())
            repo.save(snapshot)
            GlanceCapsuleWidget().updateAll(applicationContext)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE = "nimbule_weather_refresh"

        fun enqueue(context: Context) {
            val request = PeriodicWorkRequestBuilder<WeatherRefreshWorker>(30, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
            // Kick an immediate one-off via the same worker class
            WorkManager.getInstance(context).enqueue(
                androidx.work.OneTimeWorkRequestBuilder<WeatherRefreshWorker>().build(),
            )
        }
    }
}
