package com.lopa.app.imports

import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 30 December 2026, 05:24 in the morning in Jakarta. */
const val START_MS = 1_798_583_040_000

private const val DEGREES_PER_METER = 9.0426357e-6

fun north(meters: Double) = -6.2 + meters * DEGREES_PER_METER

fun time(second: Int, startMs: Long = START_MS): String = Instant.ofEpochMilli(startMs + second * 1_000L).toString()

fun gzip(bytes: ByteArray): ByteArray =
  ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(bytes) } }.toByteArray()

fun zip(vararg files: Pair<String, ByteArray>): ByteArray =
  ByteArrayOutputStream()
    .also { out ->
      ZipOutputStream(out).use { zip ->
        files.forEach { (name, bytes) ->
          zip.putNextEntry(ZipEntry(name))
          zip.write(bytes)
        }
      }
    }
    .toByteArray()

/** The way Strava writes a run: one stretch, no distance, and the name and sport of the track. */
fun gpx(
  seconds: Int = 600,
  metersPerSecond: Double = 2.5,
  every: Int = 1,
  startMs: Long = START_MS,
  name: String = "Lari pagi",
  type: String? = "running",
  cadence: Int? = null,
): ByteArray =
  buildString {
      append("""<?xml version="1.0" encoding="UTF-8"?>""")
      append(
        """<gpx creator="StravaGPX" version="1.1" xmlns="http://www.topografix.com/GPX/1/1" xmlns:gpxtpx="http://www.garmin.com/xmlschemas/TrackPointExtension/v1">"""
      )
      append("<metadata><name>bukan ini</name><time>${time(0, startMs)}</time></metadata><trk><name>$name</name>")
      type?.let { append("<type>$it</type>") }
      append("<trkseg>")
      for (second in 0..seconds step every) {
        append("""<trkpt lat="${north(second * metersPerSecond)}" lon="106.8"><ele>12.5</ele>""")
        append("<time>${time(second, startMs)}</time>")
        cadence?.let {
          append("<extensions><gpxtpx:TrackPointExtension><gpxtpx:hr>150</gpxtpx:hr>")
          append("<gpxtpx:cad>$it</gpxtpx:cad></gpxtpx:TrackPointExtension></extensions>")
        }
        append("</trkpt>")
      }
      append("</trkseg></trk></gpx>")
    }
    .encodeToByteArray()

/** Builds a FIT file the way a watch does, after the description of the format by Garmin. */
class FitFile(private val bigEndian: Boolean = false) {
  private val out = ByteArrayOutputStream()

  class Field(val number: Int, val size: Int, val type: Int, val value: Long)

  fun number(value: Long, size: Int, big: Boolean = bigEndian) {
    val bytes = List(size) { (value shr (8 * it)).toByte() }
    (if (big) bytes.reversed() else bytes).forEach { out.write(it.toInt()) }
  }

  /** [developer] adds a field that only the maker of the watch knows. */
  fun define(local: Int, global: Int, fields: List<Field>, developer: Int = 0) {
    out.write(0x40 or local or if (developer > 0) 0x20 else 0)
    out.write(0)
    out.write(if (bigEndian) 1 else 0)
    number(global.toLong(), 2)
    out.write(fields.size)
    fields.forEach {
      out.write(it.number)
      out.write(it.size)
      out.write(it.type)
    }
    if (developer > 0) {
      out.write(1)
      out.write(0)
      out.write(developer)
      out.write(0)
    }
  }

  fun data(header: Int, fields: List<Field>, developer: Int = 0) {
    out.write(header)
    fields.forEach { number(it.value, it.size) }
    repeat(developer) { out.write(7) }
  }

  fun message(global: Int, fields: List<Field>, local: Int = 0, developer: Int = 0) {
    define(local, global, fields, developer)
    data(local, fields, developer)
  }

  fun bytes(): ByteArray {
    val body = out.toByteArray()
    val whole = ByteArrayOutputStream()
    fun put(value: Long, size: Int) = repeat(size) { whole.write((value shr (8 * it)).toInt() and 0xFF) }
    put(14, 1)
    put(0x20, 1)
    put(2_132, 2)
    put(body.size.toLong(), 4)
    whole.write(".FIT".encodeToByteArray())
    put(0, 2)
    whole.write(body)
    put(0, 2)
    return whole.toByteArray()
  }

  companion object {
    /** Seconds between 1970 and the start of the FIT calendar, the last day of 1989. */
    const val EPOCH_S = 631_065_600L

    fun stamp(second: Int) = Field(253, 4, 0x86, START_MS / 1_000 - EPOCH_S + second)

    fun lat(meters: Double) = Field(0, 4, 0x85, semicircles(north(meters)))

    fun lon() = Field(1, 4, 0x85, semicircles(106.8))

    fun distance(meters: Double) = Field(5, 4, 0x86, (meters * 100).toLong())

    fun height(meters: Double) = Field(2, 2, 0x84, ((meters + 500) * 5).toLong())

    fun cadence(value: Int) = Field(4, 1, 0x02, value.toLong())

    fun sport(value: Int) = Field(5, 1, 0x00, value.toLong())

    private fun semicircles(degrees: Double) = Math.round(degrees / 180 * (1L shl 31))
  }
}
