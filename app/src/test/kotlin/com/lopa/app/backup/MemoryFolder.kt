package com.lopa.app.backup

import java.io.IOException

class MemoryFolder : BackupFolder {
  val files = mutableMapOf<String, ByteArray>()
  val written = mutableListOf<String>()
  var fullAfter = Int.MAX_VALUE

  override fun list() = files.mapValues { it.value.size.toLong() }

  override fun read(name: String) = files[name] ?: throw IOException("No $name")

  override fun write(name: String, bytes: ByteArray) {
    if (written.size >= fullAfter) throw IOException("Full")
    written += name
    files[name] = bytes
  }

  override fun delete(name: String) {
    files -= name
  }
}
