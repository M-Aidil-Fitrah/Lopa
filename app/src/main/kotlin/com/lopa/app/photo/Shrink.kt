package com.lopa.app.photo

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What one photo may weigh. */
private const val MOST_BYTES = 300 * 1024
private val sides = listOf(1600, 1280, 1024)
private val qualities = listOf(85, 75, 65, 55)

/**
 * The picture at [uri] as a light JPEG, turned the right way up. Nothing else of the file comes
 * along, such as where it was taken. Null when it is no picture.
 */
suspend fun ContentResolver.lightJpeg(uri: Uri): ByteArray? =
  withContext(Dispatchers.IO) {
    try {
      val source = ImageDecoder.createSource(this@lightJpeg, uri)
      val full =
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
          val (width, height) = fitted(info.size.width, info.size.height, sides.first())
          decoder.setTargetSize(width, height)
          decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
      lightEnough(MOST_BYTES) { side, quality ->
        val (width, height) = fitted(full.width, full.height, side)
        val out = ByteArrayOutputStream()
        val sized = if (width == full.width) full else Bitmap.createScaledBitmap(full, width, height, true)
        sized.compress(Bitmap.CompressFormat.JPEG, quality, out)
        out.toByteArray()
      }
    } catch (_: IOException) {
      null
    } catch (_: SecurityException) {
      null
    }
  }

/** The first try that weighs at most [most] bytes, or else the last and smallest one. */
internal fun lightEnough(most: Int, encode: (side: Int, quality: Int) -> ByteArray): ByteArray {
  var smallest: ByteArray? = null
  for (side in sides) {
    for (quality in qualities) {
      val tried = encode(side, quality)
      if (tried.size <= most) return tried
      smallest = tried
    }
  }
  return smallest!!
}

/** The size with the same shape whose longest side is at most [most]. */
internal fun fitted(width: Int, height: Int, most: Int): Pair<Int, Int> {
  val longest = maxOf(width, height)
  if (longest <= most) return width to height
  fun Int.scaled() = (this.toDouble() * most / longest).roundToInt().coerceAtLeast(1)
  return width.scaled() to height.scaled()
}
