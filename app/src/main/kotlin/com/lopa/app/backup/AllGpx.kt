package com.lopa.app.backup

import com.lopa.app.data.PointEntity
import com.lopa.app.data.RecordingEntity
import com.lopa.app.share.fileName
import com.lopa.app.share.writeGpx
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Writes every recording as a GPX file into one zip, with the whole way: it is for the runner, not
 * for others.
 */
suspend fun writeAllGpx(
  out: OutputStream,
  recordings: List<RecordingEntity>,
  points: suspend (id: String) -> List<PointEntity>,
  nameOf: (RecordingEntity) -> String,
  zone: ZoneId,
  onProgress: (done: Int, of: Int) -> Unit = { _, _ -> },
) =
  withContext(Dispatchers.IO) {
    val zip = ZipOutputStream(out)
    val used = mutableSetOf<String>()
    onProgress(0, recordings.size)
    recordings.sortedBy { it.startedAtMs }.forEachIndexed { index, recording ->
      val name = nameOf(recording)
      val plain = fileName(Instant.ofEpochMilli(recording.startedAtMs).atZone(zone).toLocalDateTime(), name)
      val file = generateSequence(1) { it + 1 }.map { if (it == 1) plain else "$plain-$it" }.first(used::add)
      zip.putNextEntry(ZipEntry("$file.gpx"))
      val writer = zip.bufferedWriter()
      writeGpx(writer, recording, name, points(recording.id))
      writer.flush()
      zip.closeEntry()
      onProgress(index + 1, recordings.size)
    }
    zip.finish()
  }
