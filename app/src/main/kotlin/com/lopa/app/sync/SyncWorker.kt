package com.lopa.app.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lopa.app.LopaApp
import java.util.concurrent.TimeUnit

/** Sends what is waiting, also when the app is closed. */
class SyncWorker(context: Context, parameters: WorkerParameters) :
  CoroutineWorker(context, parameters) {

  override suspend fun doWork(): Result =
    when ((applicationContext as LopaApp).sync.send()) {
      null -> Result.success()
      // Trying again with the same token changes nothing.
      SyncProblem.WRONG_TOKEN -> Result.failure()
      else -> Result.retry()
    }

  companion object {
    /** A new request takes the place of one that waits, so it does not wait as long. */
    fun schedule(context: Context) {
      val request =
        OneTimeWorkRequestBuilder<SyncWorker>()
          .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
          .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
          .build()
      WorkManager.getInstance(context)
        .enqueueUniqueWork("sync", ExistingWorkPolicy.REPLACE, request)
    }
  }
}
