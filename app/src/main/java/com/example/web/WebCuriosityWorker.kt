package com.example.web

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.ai.QwenEndpointConfig
import com.example.data.AriaDatabase
import com.example.data.AriaPreferences
import com.example.data.AriaPrefsSnapshot
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class WebCuriosityWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = AriaPreferences(applicationContext)
        val snap = prefs.prefsFlow.first()
        if (!snap.webAutonomyEnabled) {
            return Result.success()
        }

        val dao = AriaDatabase.getInstance(applicationContext).ariaDao()
        val orchestrator = WebCuriosityOrchestrator(applicationContext, dao, prefs)
        val qwenConfig = QwenEndpointConfig(
            backendMode = snap.aiBackendMode,
            protocol = snap.qwenProtocol,
            host = snap.ollamaHost,
            model = snap.ollamaModel,
            onboardEngine = null
        )

        return runCatching {
            orchestrator.runExploreCycle(
                qwenConfig = qwenConfig,
                maxHops = 3,
                forceOverrideBudget = false
            )
            prefs.recordBackgroundExploreTimestamp(System.currentTimeMillis())
            Result.success()
        }.getOrElse {
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }
}

object WebCuriosityScheduler {
    private const val UNIQUE_PERIODIC_WORK = "aria_web_curiosity_periodic"
    private const val UNIQUE_IMMEDIATE_WORK = "aria_web_curiosity_now"

    fun syncSchedule(context: Context, snapshot: AriaPrefsSnapshot) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (!snapshot.webAutonomyEnabled) {
            wm.cancelUniqueWork(UNIQUE_PERIODIC_WORK)
            return
        }

        val intervalMins = snapshot.webIntervalMinutes.coerceAtLeast(15).toLong()
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(
                if (snapshot.wifiOnlyBackground) NetworkType.UNMETERED else NetworkType.CONNECTED
            )
            .setRequiresCharging(snapshot.requireChargingForBackground)
            .setRequiresBatteryNotLow(true)
            .build()

        val request = PeriodicWorkRequestBuilder<WebCuriosityWorker>(
            intervalMins,
            TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .build()

        wm.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun enqueueOneTimeBackgroundExplore(context: Context, wifiOnly: Boolean = false) {
        val wm = WorkManager.getInstance(context.applicationContext)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(
                if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
            )
            .build()
        val request = OneTimeWorkRequestBuilder<WebCuriosityWorker>()
            .setConstraints(constraints)
            .build()
        wm.enqueueUniqueWork(
            UNIQUE_IMMEDIATE_WORK,
            ExistingWorkPolicy.KEEP,
            request
        )
    }
}
