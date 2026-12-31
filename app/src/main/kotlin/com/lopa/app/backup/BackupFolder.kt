package com.lopa.app.backup

/** A place for files with a name, such as a folder that the runner picked. Throws IOException. */
interface BackupFolder {
  /** The size of every file. */
  fun list(): Map<String, Long>

  fun read(name: String): ByteArray

  /** Leaves either the whole file or nothing new. */
  fun write(name: String, bytes: ByteArray)

  fun delete(name: String)
}
