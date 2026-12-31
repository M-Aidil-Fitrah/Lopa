package com.lopa.app.share

import com.lopa.app.data.ActivityType
import com.lopa.app.data.PointEntity
import com.lopa.app.data.RecordingEntity
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Writes a recording as GPX 1.1, which other running apps can read. */
fun writeGpx(out: Appendable, recording: RecordingEntity, name: String, points: List<PointEntity>) {
  val type = if (recording.activity == ActivityType.RUN) "running" else "walking"
  out.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
  out.append(
    "<gpx version=\"1.1\" creator=\"Lopa\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n"
  )
  out.append("<metadata><time>${Instant.ofEpochMilli(recording.startedAtMs)}</time></metadata>\n")
  out.append("<trk><name>${name.escaped()}</name><type>$type</type>\n")
  var segment: Int? = null
  for (point in points) {
    if (point.segment != segment) {
      out.append(if (segment == null) "<trkseg>\n" else "</trkseg>\n<trkseg>\n")
      segment = point.segment
    }
    out.append("<trkpt lat=\"${point.lat.fixed(7)}\" lon=\"${point.lon.fixed(7)}\">")
    point.altM?.let { out.append("<ele>${it.fixed(1)}</ele>") }
    out.append("<time>${Instant.ofEpochMilli(point.wallMs)}</time></trkpt>\n")
  }
  if (segment != null) out.append("</trkseg>\n")
  out.append("</trk>\n</gpx>\n")
}

private fun Double.fixed(digits: Int) = "%.${digits}f".format(Locale.ROOT, this)

private fun String.escaped() = buildString {
  for (c in this@escaped) {
    when {
      c == '&' -> append("&amp;")
      c == '<' -> append("&lt;")
      c == '>' -> append("&gt;")
      // XML has no way to write the other control characters.
      c < ' ' && c != '\n' && c != '\t' -> {}
      else -> append(c)
    }
  }
}

/** Like "2026-12-30-lari-pagi", which every phone and computer takes as the name of a file. */
fun fileName(date: LocalDate, name: String): String = fileName("$date", name)

/** Like "2026-12-30-0524-lari-pagi". */
fun fileName(at: LocalDateTime, name: String): String =
  fileName(at.format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm", Locale.ROOT)), name)

private fun fileName(start: String, name: String): String {
  val words = Regex("[\\p{L}\\p{N}]+").findAll(name.lowercase()).map { it.value }
  return (sequenceOf(start) + words).joinToString("-").take(80)
}
