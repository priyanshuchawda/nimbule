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
import app.nimbule.widgets.GlanceCapsuleWidget
import app.nimbule.widgets.NowWidget
import java.util.concurrent.TimeUnit

class CalendarRefreshWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        return try {
            val now = System.currentTimeMillis()
            val reader = CalendarReader(applicationContext)
            val items = reader.upcoming(now)
            val dayMs = 24L * 60 * 60 * 1000
            val todayCount = items.count { it.beginEpochMs in (now - dayMs)..(now + dayMs) }
            CalendarRepository(applicationContext).save(items, todayCount)
            GlanceCapsuleWidget().updateAll(applicationContext)
            NowWidget().updateAll(applicationContext)
            app.nimbule.data.MusicPublisher.pushNow(applicationContext, force = true)
            Result.success()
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
