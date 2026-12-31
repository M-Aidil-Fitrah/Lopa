package com.lopa.app.backup

import com.lopa.app.data.ItemDao
import com.lopa.app.data.PhotoEntity
import com.lopa.app.data.RecordingDao
import com.lopa.app.data.RecordingEntity
import com.lopa.app.photo.Photos
import com.lopa.app.sync.lapEntities
import com.lopa.app.sync.pointEntities
import com.lopa.app.sync.splitEntities
import com.lopa.app.sync.toEntity
import com.lopa.app.sync.toWire
import com.lopa.wire.WireItem
import com.lopa.wire.WireRecording
import com.lopa.wire.wireJson
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.Instant
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException

/**
 * Keeps a copy of everything in a folder: one file for every recording and photo, and one for
 * goals and other small things. The name of a file tells its version, so only what changed is
 * written. What the phone does not know is left alone, because it may be from an older phone.
 */
class Backup(
  private val recordings: RecordingDao,
  private val items: ItemDao,
  private val photos: Photos,
) {

  suspend fun save(folder: BackupFolder, onProgress: (done: Int, of: Int) -> Unit = { _, _ -> }) =
    withContext(Dispatchers.IO) {
      val there = Content(folder.list().keys)
      val (deleted, here) = recordings.finishedVersions().partition { it.deletedAtMs != null }
      val newer = here.filter { (there.recordings[it.id]?.last()?.version ?: -1) < it.updatedAtMs }
      val (gone, pictures) = photos.all().partition { it.deletedAtMs != null }
      val added = pictures.filter { it.id !in there.photos }
      val of = newer.size + added.size
      var done = 0
      onProgress(0, of)
      for ((id) in newer) {
        // It may have been deleted or changed since the list was made.
        recordings.withDeleted(id)?.takeIf { it.deletedAtMs == null }?.let { folder.write(nameOf(it), pack(it)) }
        there.recordings[id]?.forEach { folder.delete(it.name) }
        onProgress(++done, of)
      }
      for (photo in added) {
        photos.read(photo.id)?.let { folder.write(nameOf(photo), it) }
        onProgress(++done, of)
      }
      saveItems(folder, there)
      deleted.forEach { version -> there.recordings[version.id]?.forEach { folder.delete(it.name) } }
      gone.forEach { photo -> there.photos[photo.id]?.let { folder.delete(it.name) } }
    }

  suspend fun isIn(folder: BackupFolder): Boolean =
    withContext(Dispatchers.IO) { !Content(folder.list().keys).isEmpty() }

  /** How many recordings are in the folder but not here, or only an older version of them. */
  suspend fun missing(folder: BackupFolder): Int =
    withContext(Dispatchers.IO) { newerIn(Content(folder.list().keys)).size }

  /** Brings back what is missing here. Returns how many recordings came, or got a photo back. */
  suspend fun restore(
    folder: BackupFolder,
    onProgress: (done: Int, of: Int) -> Unit = { _, _ -> },
  ): Int =
    withContext(Dispatchers.IO) {
      val there = Content(folder.list().keys)
      val newer = newerIn(there)
      val known = photos.all().map { it.id }.toSet()
      val pictures = there.photos.values.filter { it.id !in known }
      val of = newer.size + pictures.size
      var done = 0
      val came = mutableSetOf<String>()
      onProgress(0, of)
      for (file in newer) {
        unpack<WireRecording>(folder, file.name)?.takeIf { it.id == file.id }?.let {
          // The server does not have it just because the folder does.
          recordings.replaceOlder(
            it.toEntity().copy(syncedAtMs = null),
            it.pointEntities(),
            it.splitEntities(),
            it.lapEntities(),
          )
          came += it.id
        }
        onProgress(++done, of)
      }
      for (file in pictures) {
        val recording = recordings.withDeleted(file.recordingId)
        if (recording != null && recording.deletedAtMs == null) {
          photos.keep(PhotoEntity(file.id, file.recordingId, file.version), folder.read(file.name))
          came += file.recordingId
        }
        onProgress(++done, of)
      }
      itemsIn(folder, there).forEach { items.replaceOlder(it.toEntity().copy(syncedAtMs = null)) }
      came.size
    }

  private suspend fun newerIn(there: Content): List<Kept> {
    val here = recordings.versions().associate { it.id to it.updatedAtMs }
    return there.recordings.values.map { it.last() }.filter { (here[it.id] ?: -1) < it.version }
  }

  private suspend fun saveItems(folder: BackupFolder, there: Content) {
    val known = itemsIn(folder, there)
    val all =
      (known + items.all().map { it.toWire() })
        .groupBy { it.kind to it.id }
        .map { (_, versions) -> versions.maxBy { it.updatedAtMs } }
    if (all.toSet() == known.toSet()) return
    val name = "$ITEMS-${all.maxOf { it.updatedAtMs }}$PACKED"
    folder.write(name, pack(wireJson.encodeToString(all)))
    (there.items - name).forEach(folder::delete)
  }

  /** The newest file that can be read. */
  private fun itemsIn(folder: BackupFolder, there: Content): List<WireItem> =
    there.items.asReversed().firstNotNullOfOrNull { unpack<List<WireItem>>(folder, it) }.orEmpty()

  private suspend fun pack(recording: RecordingEntity): ByteArray {
    val id = recording.id
    val wire = recording.toWire(recordings.points(id), recordings.splits(id), recordings.laps(id))
    return pack(wireJson.encodeToString(wire))
  }
}

/** A file of the backup. The [version] of a photo is the moment it was added. */
private class Kept(val name: String, val id: String, val version: Long, val recordingId: String = "")

/** What the names of the files tell. Files of something else are not in it. */
private class Content(names: Set<String>) {
  /** Oldest version first. */
  val recordings: Map<String, List<Kept>> =
    names
      .mapNotNull { name ->
        RECORDING.matchEntire(name)?.destructured?.let { (id, version) -> Kept(name, id, version.toLong()) }
      }
      .groupBy { it.id }
      .mapValues { (_, versions) -> versions.sortedBy { it.version } }

  val photos: Map<String, Kept> =
    names
      .mapNotNull { name ->
        PHOTO.matchEntire(name)?.destructured?.let { (recording, id, addedAtMs) ->
          Kept(name, id, addedAtMs.toLong(), recording)
        }
      }
      .associateBy { it.id }

  /** Oldest first. */
  val items: List<String> =
    names
      .mapNotNull { name -> ITEM.matchEntire(name)?.let { name to it.groupValues[1].toLong() } }
      .sortedBy { (_, version) -> version }
      .map { (name) -> name }

  fun isEmpty() = recordings.isEmpty() && photos.isEmpty() && items.isEmpty()

  private companion object {
    const val ID = "([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})"
    const val NUMBER = "(\\d{1,18})"
    val RECORDING = Regex("rekaman-[\\d-]{10}-$ID-$NUMBER\\.json\\.gz")
    val PHOTO = Regex("foto-$ID-$ID-$NUMBER\\.jpg")
    val ITEM = Regex("lainnya-$NUMBER\\.json\\.gz")
  }
}

/** The day comes first, so that the folder is in order for whoever looks into it. */
private fun nameOf(recording: RecordingEntity): String {
  val day = Instant.ofEpochMilli(recording.startedAtMs).toString().take(10)
  return "rekaman-$day-${recording.id}-${recording.updatedAtMs}$PACKED"
}

private fun nameOf(photo: PhotoEntity) = "foto-${photo.recordingId}-${photo.id}-${photo.addedAtMs}.jpg"

private fun pack(text: String): ByteArray =
  ByteArrayOutputStream()
    .also { out -> GZIPOutputStream(out).use { it.write(text.encodeToByteArray()) } }
    .toByteArray()

/** Null when the file is broken. */
private inline fun <reified T> unpack(folder: BackupFolder, name: String): T? {
  val bytes = folder.read(name)
  return try {
    wireJson.decodeFromString<T>(
      GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }.decodeToString()
    )
  } catch (_: IOException) {
    null
  } catch (_: SerializationException) {
    null
  }
}

private const val ITEMS = "lainnya"
private const val PACKED = ".json.gz"
