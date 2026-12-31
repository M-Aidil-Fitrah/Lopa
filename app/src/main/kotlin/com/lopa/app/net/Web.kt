package com.lopa.app.net

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

/** Empty when the server says that there is nothing, and null when it says nothing. */
internal fun askWeb(url: String): ByteArray? {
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

private const val TIMEOUT_MS = 12_000
