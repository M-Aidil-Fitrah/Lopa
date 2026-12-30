package com.lopa.server

import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** The most one recording may weigh as it arrives. */
const val MOST_BYTES = 8 * 1024 * 1024

/** The most it may weigh unpacked: about three days of points. */
const val MOST_UNPACKED_BYTES = 32 * 1024 * 1024

internal class TooLarge : Exception()

internal fun gzip(text: String): ByteArray {
  val out = ByteArrayOutputStream()
  GZIPOutputStream(out).use { it.write(text.encodeToByteArray()) }
  return out.toByteArray()
}

/** Stops unpacking at [most], so that a small file cannot fill the memory. */
internal fun gunzip(bytes: ByteArray, most: Int): String =
  GZIPInputStream(bytes.inputStream()).use {
    val unpacked = it.readNBytes(most + 1)
    if (unpacked.size > most) throw TooLarge()
    unpacked.decodeToString()
  }
