package com.lopa.app.steps

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lopa.app.LopaApp
import com.lopa.app.widget.refreshWidgets
import java.util.concurrent.TimeUnit

/** Reads the step counter now and then, so the steps end up in the hour they were taken in. */
class StepWorker(context: Context, parameters: WorkerParameters) :
  CoroutineWorker(context, parameters) {

  override suspend fun doWork(): Result {
    val app = applicationContext as LopaApp
    app.dailySteps.count()
    app.refreshWidgets()
    return Result.success()
  }

  companion object {
    fun schedule(context: Context) {
      val request = PeriodicWorkRequestBuilder<StepWorker>(15, TimeUnit.MINUTES).build()
      WorkManager.getInstance(context)
        .enqueueUniquePeriodicWork("steps", ExistingPeriodicWorkPolicy.KEEP, request)
    }
  }
}
