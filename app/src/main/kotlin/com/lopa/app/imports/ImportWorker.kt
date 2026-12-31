package com.lopa.app.imports

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lopa.app.LopaApp
import java.io.FileNotFoundException
import java.nio.channels.FileChannel

/** Reads an archive, also when the app is closed. The phone calls it again after stopping it. */
class ImportWorker(context: Context, parameters: WorkerParameters) :
  CoroutineWorker(context, parameters) {

  override suspend fun doWork(): Result {
    (applicationContext as LopaApp).imports.runArchive()
    return Result.success()
  }

  companion object {
    private const val NAME = "import"

    fun schedule(context: Context) {
      WorkManager.getInstance(context)
        .enqueueUniqueWork(NAME, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<ImportWorker>().build())
    }

    fun cancel(context: Context) {
      WorkManager.getInstance(context).cancelUniqueWork(NAME)
    }
  }
}

/** Opens a file that was picked. */
fun Context.openPicked(place: String): FileChannel {
  val file = contentResolver.openFileDescriptor(Uri.parse(place), "r") ?: throw FileNotFoundException(place)
  return ParcelFileDescriptor.AutoCloseInputStream(file).channel
}

/** Keeps the right to read a picked file after the app closes, or gives it back. */
fun Context.holdPicked(place: String, hold: Boolean) {
  try {
    val flag = Intent.FLAG_GRANT_READ_URI_PERMISSION
    if (hold) contentResolver.takePersistableUriPermission(Uri.parse(place), flag)
    else contentResolver.releasePersistableUriPermission(Uri.parse(place), flag)
  } catch (_: SecurityException) {
    // Then it can be read for as long as the app is open.
  }
}
