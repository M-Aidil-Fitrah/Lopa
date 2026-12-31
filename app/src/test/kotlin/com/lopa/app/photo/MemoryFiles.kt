package com.lopa.app.photo

class MemoryFiles : PhotoFiles {
  private val kept = mutableMapOf<String, ByteArray>()

  override fun save(id: String, jpeg: ByteArray) {
    kept[id] = jpeg
  }

  override fun read(id: String): ByteArray? = kept[id]

  override fun delete(id: String) {
    kept -= id
  }

  override fun all(): Set<String> = kept.keys.toSet()
}
