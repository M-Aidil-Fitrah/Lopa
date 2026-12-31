package com.lopa.app.sync

import com.lopa.wire.WireItem
import com.lopa.wire.WirePhoto
import com.lopa.wire.WireRecording
import com.lopa.wire.wireJson
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException

/** Why nothing could be sent or fetched. */
enum class SyncProblem {
  BAD_ADDRESS,
  UNREACHABLE,
  WRONG_TOKEN,
  NOT_LOPA,
  SERVER_TROUBLE,
}

class SyncException(val problem: SyncProblem) : Exception(problem.name)

/** What the server did with something that was sent. */
enum class Sent {
  SAVED,
  OLDER_THAN_SERVER,
  REFUSED,
}

/** The copy of everything away from the phone. Everything throws [SyncException]. */
interface SyncServer {
  suspend fun send(recording: WireRecording): Sent

  /** All recordings, without splits and points. */
  suspend fun summaries(): List<WireRecording>

  suspend fun recording(id: String): WireRecording?

  suspend fun send(item: WireItem): Sent

  /** All goals and other small things, with the deleted ones. */
  suspend fun items(): List<WireItem>

  suspend fun send(photo: WirePhoto): Sent

  /** All photos without their pictures, with the deleted ones. */
  suspend fun photos(): List<WirePhoto>

  suspend fun photo(id: String): WirePhoto?
}

class HttpSyncServer(
  private val address: String,
  private val token: String,
  private val timeoutMs: Int = 30_000,
) : SyncServer {

  override suspend fun send(recording: WireRecording): Sent =
    put("/v1/recordings/${recording.id}", wireJson.encodeToString(recording))

  override suspend fun send(item: WireItem): Sent =
    put("/v1/items/${item.kind}/${item.id}", wireJson.encodeToString(item))

  override suspend fun send(photo: WirePhoto): Sent =
    put("/v1/photos/${photo.id}", wireJson.encodeToString(photo))

  override suspend fun items(): List<WireItem> = list("/v1/items")

  override suspend fun summaries(): List<WireRecording> = list("/v1/recordings")

  override suspend fun photos(): List<WirePhoto> = list("/v1/photos")

  override suspend fun recording(id: String): WireRecording? = one("/v1/recordings/$id")

  override suspend fun photo(id: String): WirePhoto? = one("/v1/photos/$id")

  private suspend inline fun <reified T> list(path: String): List<T> =
    ask("GET", path) { status, connection ->
      if (status != 200) throw problemOf(status)
      wireJson.decodeFromString(connection.text())
    }

  private suspend inline fun <reified T> one(path: String): T? =
    ask("GET", path) { status, connection ->
      when (status) {
        200 -> wireJson.decodeFromString<T>(connection.text())
        404 -> null
        else -> throw problemOf(status)
      }
    }

  private suspend fun put(path: String, body: String): Sent =
    ask("PUT", path, body) { status, _ ->
      when (status) {
        200, 204 -> Sent.SAVED
        409 -> Sent.OLDER_THAN_SERVER
        400, 413 -> Sent.REFUSED
        else -> throw problemOf(status)
      }
    }

  private suspend fun <T> ask(
    method: String,
    path: String,
    body: String? = null,
    read: (Int, HttpURLConnection) -> T,
  ): T =
    withContext(Dispatchers.IO) {
      var connection: HttpURLConnection? = null
      try {
        connection = URL(address + path).openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = timeoutMs
        connection.readTimeout = timeoutMs
        // A redirect would carry the token to somewhere else.
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("Authorization", "Bearer $token")
        connection.setRequestProperty("Accept-Encoding", "gzip")
        if (body != null) {
          connection.doOutput = true
          connection.setRequestProperty("Content-Type", "application/json")
          connection.setRequestProperty("Content-Encoding", "gzip")
          GZIPOutputStream(connection.outputStream).use {
            it.write(body.encodeToByteArray())
          }
        }
        read(connection.responseCode, connection)
      } catch (_: SerializationException) {
        throw SyncException(SyncProblem.NOT_LOPA)
      } catch (_: IOException) {
        throw SyncException(SyncProblem.UNREACHABLE)
      } finally {
        connection?.disconnect()
      }
    }

  private fun HttpURLConnection.text(): String {
    val stream = if (contentEncoding == "gzip") GZIPInputStream(inputStream) else inputStream
    return stream.use { it.readBytes().decodeToString() }
  }

  private fun problemOf(status: Int) =
    SyncException(
      when (status) {
        401 -> SyncProblem.WRONG_TOKEN
        in 300..428 -> SyncProblem.NOT_LOPA
        else -> SyncProblem.SERVER_TROUBLE
      }
    )
}
