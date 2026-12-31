package com.lopa.app.photo

import java.io.File
import java.io.IOException

/** The pictures themselves, by the id of their photo. */
interface PhotoFiles {
  fun save(id: String, jpeg: ByteArray)

  fun read(id: String): ByteArray?

  fun delete(id: String)

  fun all(): Set<String>
}

class PhotoFolder(private val folder: File) : PhotoFiles {

  fun file(id: String) = File(folder, "$id$ENDING")

  /** Writes aside first, so a full disk leaves no half picture behind. */
  override fun save(id: String, jpeg: ByteArray) {
    folder.mkdirs()
    val aside = File(folder, "$id.part")
    try {
      aside.writeBytes(jpeg)
      if (!aside.renameTo(file(id))) throw IOException("Could not keep the photo")
    } finally {
      aside.delete()
    }
  }

  override fun read(id: String): ByteArray? =
    try {
      file(id).takeIf { it.exists() }?.readBytes()
    } catch (_: IOException) {
      null
    }

  override fun delete(id: String) {
    file(id).delete()
  }

  override fun all(): Set<String> =
    folder.list().orEmpty().filter { it.endsWith(ENDING) }.map { it.removeSuffix(ENDING) }.toSet()

  private companion object {
    const val ENDING = ".jpg"
  }
}
