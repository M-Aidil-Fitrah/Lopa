package com.lopa.app.route

import com.lopa.wire.wireJson
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/** The parts of the map from the server that the map on the screen uses too, kept in [folder]. */
class TileFiles(
  private val folder: File,
  private val address: String = "https://tiles.openfreemap.org/planet",
  private val now: () -> Long = System::currentTimeMillis,
  private val mostBytes: Long = 24L * 1024 * 1024,
) : TileSource {
  @Serializable private class About(val tiles: List<String> = emptyList())

  private val asking = Mutex()
  private var template: String? = null
  private val few = Semaphore(4)

  override suspend fun tile(x: Int, y: Int): ByteArray? =
    withContext(Dispatchers.IO) {
      val file = File(folder, "$x-$y.pbf")
      val kept = if (file.exists()) file.readBytes() else null
      if (kept != null && now() - file.lastModified() < KEEP_MS) return@withContext kept
      few.withPermit { fetch(x, y) }?.also { keep(file, it) } ?: kept
    }

  private suspend fun fetch(x: Int, y: Int): ByteArray? {
    val where = asking.withLock { template ?: ask(address)?.let(::read)?.also { template = it } }
    val tile = where?.replace("{z}", "$TILE_ZOOM")?.replace("{x}", "$x")?.replace("{y}", "$y")
    return tile?.let(::ask)
  }

  private fun read(about: ByteArray): String? =
    try {
      wireJson.decodeFromString<About>(about.decodeToString()).tiles.firstOrNull()
    } catch (_: SerializationException) {
      null
    }

  /** Empty when the server says that there is nothing, and null when it says nothing. */
  private fun ask(url: String): ByteArray? {
    var connection: HttpURLConnection? = null
    return try {
      connection = URL(url).openConnection() as HttpURLConnection
      connection.connectTimeout = TIMEOUT_MS
      connection.readTimeout = TIMEOUT_MS
      // The usual one names the phone.
      connection.setRequestProperty("User-Agent", "Lopa")
      connection.setRequestProperty("Accept-Encoding", "gzip")
      when (connection.responseCode) {
        200 -> {
          val body = connection.inputStream
          (if (connection.contentEncoding == "gzip") GZIPInputStream(body) else body).use { it.readBytes() }
        }
        204,
        404 -> ByteArray(0)
        else -> null
      }
    } catch (_: IOException) {
      null
    } finally {
      connection?.disconnect()
    }
  }

  private fun keep(file: File, tile: ByteArray) {
    try {
      folder.mkdirs()
      file.writeBytes(tile)
      file.setLastModified(now())
      val all = folder.listFiles().orEmpty().sortedByDescending { it.lastModified() }
      var bytes = 0L
      all.forEach {
        bytes += it.length()
        if (bytes > mostBytes && it != file) it.delete()
      }
    } catch (_: IOException) {
      // Without room on the phone it is fetched again the next time.
      file.delete()
    }
  }

  private companion object {
    const val TIMEOUT_MS = 12_000
    val KEEP_MS = TimeUnit.DAYS.toMillis(60)
  }
}
