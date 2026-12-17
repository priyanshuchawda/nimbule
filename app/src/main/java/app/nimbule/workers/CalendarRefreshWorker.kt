package app.nimbule.workers

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.nimbule.data.CalendarReader
import app.nimbule.data.CalendarRepository
import app.nimbule.widgets.NowWidget
import java.util.concurrent.TimeUnit
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CancellationException

class CalendarRefreshWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        return try {
            val now = System.currentTimeMillis()
            val reader = CalendarReader(applicationContext)
            if (!reader.hasPermission()) return Result.success()
            val items = reader.upcoming(now)
            val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
            val tomorrow = today.plusDays(1)
            val todayCount = items.count {
                val eventDay = Instant.ofEpochMilli(it.beginEpochMs).atZone(ZoneId.systemDefault()).toLocalDate()
                eventDay >= today && eventDay < tomorrow
            }
            val changed = CalendarRepository(applicationContext).save(items, todayCount, now)
            if (changed) NowWidget().updateAll(applicationContext)
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE = "nimbule_calendar_refresh"

        fun enqueuePeriodic(context: Context) {
            val manager = WorkManager.getInstance(context.applicationContext)
            manager.enqueueUniquePeriodicWork(
                UNIQUE,
                // The request is static; process starts should ensure it exists without rewriting it.
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<CalendarRefreshWorker>(30, TimeUnit.MINUTES).build(),
            )
        }

        fun enqueue(context: Context) {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                UNIQUE + "_now",
                ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<CalendarRefreshWorker>().build(),
            )
        }
    }
}
