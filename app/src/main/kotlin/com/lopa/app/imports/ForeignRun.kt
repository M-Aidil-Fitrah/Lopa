package com.lopa.app.imports

import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.GZIPInputStream

/** What a file says somebody was doing. */
enum class Sport {
  RUN,
  WALK,
  OTHER,
}

/** One activity from a file of another app or a watch. */
class ForeignRun(val name: String?, val sport: Sport?, val points: List<ForeignPoint>)

/** A moment of it, with only what the file knows. [distanceM] counts from the start. */
data class ForeignPoint(
  val segment: Int,
  val wallMs: Long,
  val lat: Double? = null,
  val lon: Double? = null,
  val altM: Double? = null,
  val distanceM: Double? = null,
  val cadence: Int? = null,
)

/** The file is of another kind, or broken. */
class NotARunException(cause: Throwable? = null) : IOException("Not a run", cause)

/**
 * Reads GPX, TCX and FIT, also when packed with gzip. The kind is told from what is in the file,
 * because the name is often wrong. A drawn route has no times, and gives an empty list.
 */
fun readRuns(file: InputStream): List<ForeignRun> =
  try {
    val stream = file.unpacked()
    val head = stream.peek(HEAD)
    if (isFit(head)) {
      readFit(stream.readBytes())
    } else {
      // Strava leaves spaces before the first line, which a reader of XML stumbles over.
      repeat(head.takeWhile { it.toInt().toChar().isWhitespace() }.size) { stream.read() }
      readTrackXml(stream)
    }
  } catch (wrong: NotARunException) {
    throw wrong
  } catch (broken: IOException) {
    throw NotARunException(broken)
  }

private fun InputStream.unpacked(): BufferedInputStream {
  val stream = BufferedInputStream(this)
  val packed = stream.peek(2).contentEquals(byteArrayOf(0x1F, 0x8B.toByte()))
  return if (packed) BufferedInputStream(GZIPInputStream(stream)) else stream
}

private fun BufferedInputStream.peek(most: Int): ByteArray {
  mark(most)
  val bytes = ByteArray(most)
  var count = 0
  while (count < most) {
    val read = read(bytes, count, most - count)
    if (read < 0) break
    count += read
  }
  reset()
  return bytes.copyOf(count)
}

private const val HEAD = 256

/** Reads the name of a sport in English or Indonesian. Null when it says nothing. */
fun sportOf(text: String?): Sport? {
  val words = Regex("\\p{Lu}?\\p{Ll}+|\\p{Lu}+|\\d+").findAll(text.orEmpty()).map { it.value.lowercase() }.toSet()
  return when {
    words.any { it in RUNNING } -> Sport.RUN
    words.any { it in WALKING } -> Sport.WALK
    words.any { it in OTHERS } -> Sport.OTHER
    else -> null
  }
}

// Strava once wrote a 9 for a run.
private val RUNNING = setOf("run", "running", "lari", "9")
private val WALKING = setOf("walk", "walking", "hike", "hiking", "jalan", "mendaki")
private val OTHERS =
  setOf(
    "ride", "riding", "bike", "biking", "cycling", "bersepeda", "sepeda", "swim", "swimming", "renang",
    "berenang", "rowing", "row", "yoga", "workout", "training", "latihan", "skating", "skate", "ski",
    "surfing", "golf", "football", "soccer", "sepak", "badminton", "bulutangkis", "tennis", "tenis",
    "elliptical", "climbing", "kayaking", "canoeing", "crossfit", "pilates", "wheelchair",
  )
