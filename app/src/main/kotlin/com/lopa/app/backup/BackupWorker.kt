package com.lopa.app.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lopa.app.LopaApp
import java.util.concurrent.TimeUnit

/** Writes what is new into the folder, also when the app is closed. */
class BackupWorker(context: Context, parameters: WorkerParameters) :
  CoroutineWorker(context, parameters) {

  override suspend fun doWork(): Result {
    (applicationContext as LopaApp).backup.save()
    return Result.success()
  }

  companion object {
    /** Waits a little, because a name and photos often follow right after a run. */
    fun schedule(context: Context) {
      val request =
        OneTimeWorkRequestBuilder<BackupWorker>().setInitialDelay(5, TimeUnit.SECONDS).build()
      WorkManager.getInstance(context)
        .enqueueUniqueWork("backup", ExistingWorkPolicy.REPLACE, request)
    }
  }
}
