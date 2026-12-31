package com.lopa.app.backup

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.FileNotFoundException
import java.io.IOException

/**
 * The folder "Lopa" inside of the one that was picked, or that one itself when it has this name.
 * It is made when the first file is written.
 */
class TreeFolder(private val resolver: ContentResolver, private val tree: Uri) : BackupFolder {
  private val picked = DocumentsContract.getTreeDocumentId(tree)
  private var home: String? = talk { if (nameOf(picked) == FOLDER) picked else children(picked)[FOLDER]?.id }
  private val ids = mutableMapOf<String, String>()

  override fun list(): Map<String, Long> = talk {
    val files = home?.let(::children).orEmpty()
    ids.clear()
    files.forEach { (name, file) -> ids[name] = file.id }
    files.filterKeys { it != HIDDEN && !it.endsWith(PART) }.mapValues { it.value.size }
  }

  override fun read(name: String): ByteArray = talk {
    resolver.openInputStream(uri(ids[name] ?: throw FileNotFoundException(name)))?.use { it.readBytes() }
      ?: throw FileNotFoundException(name)
  }

  override fun write(name: String, bytes: ByteArray): Unit = talk {
    val home = home ?: create(picked, FOLDER, Document.MIME_TYPE_DIR).also { home = it }
    // Keeps the photos in here out of the gallery.
    if (HIDDEN !in ids) ids[HIDDEN] = create(home, HIDDEN)
    val part = name + PART
    delete(part)
    val id = create(home, part)
    ids[part] = id
    resolver.openOutputStream(uri(id), "wt")?.use { it.write(bytes) } ?: throw IOException("Cannot write $name")
    delete(name)
    val renamed = DocumentsContract.renameDocument(resolver, uri(id), name) ?: throw IOException("Cannot name $name")
    ids -= part
    ids[name] = DocumentsContract.getDocumentId(renamed)
  }

  override fun delete(name: String): Unit = talk {
    ids.remove(name)?.let { DocumentsContract.deleteDocument(resolver, uri(it)) }
  }

  private class File(val id: String, val size: Long)

  private fun uri(id: String) = DocumentsContract.buildDocumentUriUsingTree(tree, id)

  /** A type that says nothing keeps Android from adding an ending of its own. */
  private fun create(parent: String, name: String, type: String = "application/octet-stream"): String {
    val made = DocumentsContract.createDocument(resolver, uri(parent), type, name)
    return DocumentsContract.getDocumentId(made ?: throw IOException("Cannot make $name"))
  }

  private fun nameOf(id: String): String? =
    resolver.query(uri(id), arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
      if (it.moveToFirst()) it.getString(0) else null
    } ?: throw FileNotFoundException(id)

  private fun children(id: String): Map<String, File> {
    val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_SIZE)
    val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id)
    val found = mutableMapOf<String, File>()
    val cursor = resolver.query(uri, columns, null, null, null) ?: throw FileNotFoundException(id)
    cursor.use { while (it.moveToNext()) found[it.getString(1)] = File(it.getString(0), it.getLong(2)) }
    return found
  }

  /** The app behind the folder may answer with any exception. */
  private fun <T> talk(block: () -> T): T =
    try {
      block()
    } catch (failure: IOException) {
      throw failure
    } catch (failure: RuntimeException) {
      throw IOException(failure)
    }

  companion object {
    private const val FOLDER = "Lopa"
    private const val HIDDEN = ".nomedia"
    private const val PART = ".part"

    /** Like "Documents/Lopa". */
    fun labelOf(tree: String): String {
      val path = DocumentsContract.getTreeDocumentId(Uri.parse(tree)).substringAfter(':').trim('/')
      return if (path.substringAfterLast('/') == FOLDER) path else listOf(path, FOLDER).filter { it.isNotEmpty() }.joinToString("/")
    }
  }
}
