package com.lopa.app.imports

import java.io.InputStream
import java.io.StringReader
import java.time.DateTimeException
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler

/** Reads GPX and TCX point by point, so a long run does not fill the memory. */
internal fun readTrackXml(stream: InputStream): List<ForeignRun> {
  val tracks = Tracks()
  try {
    val parser = SAXParserFactory.newInstance().apply { isNamespaceAware = true }.newSAXParser()
    parser.parse(stream, tracks)
  } catch (broken: SAXException) {
    throw NotARunException(broken)
  }
  return tracks.runs
}

// The names in GPX and TCX differ, so one reader can know both.
private class Tracks : DefaultHandler() {
  val runs = mutableListOf<ForeignRun>()

  private val text = StringBuilder()
  private var begun = false
  private var inRun = false
  private var name: String? = null
  private var sport: Sport? = null
  private var points = mutableListOf<ForeignPoint>()
  private var segment = 0
  private var inPoint = false
  private var wallMs: Long? = null
  private var lat: Double? = null
  private var lon: Double? = null
  private var altM: Double? = null
  private var distanceM: Double? = null
  private var cadence: Int? = null

  override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
    val element = localName.ifEmpty { qName.substringAfter(':') }
    if (!begun && element != "gpx" && element != "TrainingCenterDatabase") throw SAXException("Unknown: $element")
    begun = true
    text.clear()
    when (element) {
      "trk", "Activity" -> {
        inRun = true
        name = null
        sport = sportOf(attributes.getValue("Sport"))
        points = mutableListOf()
        segment = 0
      }
      "trkseg" -> if (points.isNotEmpty()) segment = points.last().segment + 1
      "trkpt", "Trackpoint" -> {
        inPoint = inRun
        wallMs = null
        lat = attributes.getValue("lat")?.degrees(90)
        lon = attributes.getValue("lon")?.degrees(180)
        altM = null
        distanceM = null
        cadence = null
      }
    }
  }

  override fun characters(ch: CharArray, start: Int, length: Int) {
    if (inRun) text.appendRange(ch, start, start + length)
  }

  override fun endElement(uri: String, localName: String, qName: String) {
    val element = localName.ifEmpty { qName.substringAfter(':') }
    val value = text.trim().toString()
    if (inPoint) {
      when (element) {
        "time", "Time" -> wallMs = value.toWallMs()
        "ele", "AltitudeMeters" -> altM = value.number()
        "LatitudeDegrees" -> lat = value.degrees(90)
        "LongitudeDegrees" -> lon = value.degrees(180)
        "DistanceMeters" -> distanceM = value.number()
        "cad", "Cadence", "RunCadence" -> cadence = value.number()?.toInt()
        "trkpt", "Trackpoint" -> {
          inPoint = false
          val here = lat != null && lon != null
          wallMs?.let {
            points += ForeignPoint(segment, it, lat.takeIf { here }, lon.takeIf { here }, altM, distanceM, cadence)
          }
        }
      }
    } else if (inRun) {
      when (element) {
        "name" -> name = value.ifEmpty { null }
        "type" -> sport = sportOf(value)
        "trk", "Activity" -> {
          inRun = false
          if (points.isNotEmpty()) runs += ForeignRun(name, sport, points)
        }
      }
    }
    text.clear()
  }

  /** Nothing outside of the file is ever opened. */
  override fun resolveEntity(publicId: String?, systemId: String?) = InputSource(StringReader(""))
}

private fun String.number() = toDoubleOrNull()?.takeIf { it.isFinite() }

private fun String.degrees(most: Int) = number()?.takeIf { it in -most.toDouble()..most.toDouble() }

private fun String.toWallMs(): Long? =
  try {
    OffsetDateTime.parse(this).toInstant().toEpochMilli()
  } catch (_: DateTimeException) {
    try {
      LocalDateTime.parse(this).toInstant(ZoneOffset.UTC).toEpochMilli()
    } catch (_: DateTimeException) {
      null
    }
  }
