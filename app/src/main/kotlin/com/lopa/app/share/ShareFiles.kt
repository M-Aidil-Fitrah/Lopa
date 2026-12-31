package com.lopa.app.share

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.lopa.app.R
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Where a picture can go. */
enum class ShareTarget {
  /** Straight into a story, which Instagram only takes from an app it knows. */
  STORY,
  /** Instagram asks where to put it. */
  INSTAGRAM,
  ANY_APP,
}

fun Context.shareTarget(): ShareTarget =
  when {
    packageManager.getLaunchIntentForPackage(INSTAGRAM) == null -> ShareTarget.ANY_APP
    getString(R.string.facebook_app_id).isEmpty() -> ShareTarget.INSTAGRAM
    else -> ShareTarget.STORY
  }

/** Gives [picture] to the app of [target]. Returns false when nothing took it. */
suspend fun Context.share(picture: Bitmap, target: ShareTarget): Boolean {
  val uri =
    withContext(Dispatchers.IO) {
      try {
        val folder = File(cacheDir, "share").apply { mkdirs() }
        // A new name each time, because other apps remember a picture by its name.
        folder.listFiles().orEmpty().forEach { it.delete() }
        val file = File(folder, "lopa-${System.currentTimeMillis()}.jpg")
        file.outputStream().use(picture::writeJpeg)
        FileProvider.getUriForFile(this@share, "$packageName.files", file)
      } catch (_: IOException) {
        null
      }
    } ?: return false
  val send =
    Intent(Intent.ACTION_SEND)
      .setType(JPEG)
      .putExtra(Intent.EXTRA_STREAM, uri)
      .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      .apply { clipData = ClipData.newRawUri(null, uri) }
  val story =
    Intent("com.instagram.share.ADD_TO_STORY")
      .setDataAndType(uri, JPEG)
      .setPackage(INSTAGRAM)
      .putExtra("source_application", getString(R.string.facebook_app_id))
      .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
  val any = Intent.createChooser(send, null)
  val tries =
    when (target) {
      ShareTarget.STORY -> listOf(story, Intent(send).setPackage(INSTAGRAM), any)
      ShareTarget.INSTAGRAM -> listOf(Intent(send).setPackage(INSTAGRAM), any)
      ShareTarget.ANY_APP -> listOf(any)
    }
  return tries.any(::open)
}

private fun Context.open(intent: Intent): Boolean =
  try {
    startActivity(intent)
    true
  } catch (_: ActivityNotFoundException) {
    false
  } catch (_: SecurityException) {
    false
  }

/** Puts [picture] into the album "Lopa" of the gallery. Returns whether that worked. */
suspend fun Context.saveToGallery(picture: Bitmap, name: String): Boolean =
  withContext(Dispatchers.IO) {
    val about =
      ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "$name.jpg")
        put(MediaStore.Images.Media.MIME_TYPE, JPEG)
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Lopa")
        put(MediaStore.Images.Media.IS_PENDING, 1)
      }
    var uri: Uri? = null
    try {
      uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, about)
      val out = uri?.let { contentResolver.openOutputStream(it) } ?: throw IOException("No gallery")
      out.use(picture::writeJpeg)
      about.clear()
      about.put(MediaStore.Images.Media.IS_PENDING, 0)
      contentResolver.update(uri, about, null, null)
      true
    } catch (_: IOException) {
      uri?.let { contentResolver.delete(it, null, null) }
      false
    }
  }

private fun Bitmap.writeJpeg(out: OutputStream) {
  if (!compress(Bitmap.CompressFormat.JPEG, QUALITY, out)) throw IOException("Could not write")
}

private const val INSTAGRAM = "com.instagram.android"
private const val JPEG = "image/jpeg"
private const val QUALITY = 95
