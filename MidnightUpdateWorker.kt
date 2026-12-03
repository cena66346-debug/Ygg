package com.minimal.countdown.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.minimal.countdown.data.CountdownStorage
import com.minimal.countdown.notification.NotificationHelper
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

class MidnightUpdateWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val storage = CountdownStorage(applicationContext)
        val stored = storage.getCountdown()
        val targetDate = stored.targetDate

        if (!stored.isActive || targetDate == null || stored.eventName.isBlank()) {
            NotificationHelper.cancelNotification(applicationContext)
            return Result.success()
        }

        val daysLeft = ChronoUnit.DAYS.between(LocalDate.now(), targetDate)

        if (daysLeft <= 0L) {
            NotificationHelper.cancelNotification(applicationContext)
            storage.markFinished()
            cancelMidnightSchedule(applicationContext)
        } else {
            NotificationHelper.showOrUpdateNotification(
                context = applicationContext,
                eventName = stored.eventName,
                daysLeft = daysLeft,
                targetDate = targetDate
            )
            scheduleNextMidnight(applicationContext)
        }

        return Result.success()
    }

    companion object {
        private const val MIDNIGHT_WORK_NAME = "countdown_midnight_update"
        private const val IMMEDIATE_WORK_NAME = "countdown_immediate_sync"

        fun scheduleNextMidnight(context: Context) {
            val now = LocalDateTime.now()
            val nextMidnight = LocalDate.now().plusDays(1).atStartOfDay().plusSeconds(5)
            val delayMillis = Duration.between(now, nextMidnight).toMillis().coerceAtLeast(1_000L)

            val request = OneTimeWorkRequestBuilder<MidnightUpdateWorker>()
                .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                MIDNIGHT_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun runImmediateSync(context: Context) {
            val request = OneTimeWorkRequestBuilder<MidnightUpdateWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun cancelMidnightSchedule(context: Context) {
            val workManager = WorkManager.getInstance(context)
            workManager.cancelUniqueWork(MIDNIGHT_WORK_NAME)
            workManager.cancelUniqueWork(IMMEDIATE_WORK_NAME)
        }
    }
}
