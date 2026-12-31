package com.lopa.app.imports

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.io.SequenceInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream

class NotAZipException(cause: Throwable? = null) : IOException("Not a zip", cause)

/**
 * Reads single files out of a zip of any size. The list at its end tells where they are, so photos
 * and videos in between are never read. The reader of Java itself wants a path, which a file that
 * was picked on Android does not have.
 */
class ZipIndex(private val file: FileChannel) {

  class Entry(val name: String, internal val packedSize: Long, internal val packed: Boolean, internal val at: Long)

  val entries: List<Entry> = readList()

  fun open(entry: Entry): InputStream {
    val head = read(entry.at, LOCAL_SIZE)
    if (head.getInt(0) != LOCAL) throw NotAZipException()
    val start = entry.at + LOCAL_SIZE + head.size(26) + head.size(28)
    val bytes = Part(start, start + entry.packedSize)
    if (!entry.packed) return bytes
    val inflater = Inflater(true)
    // Without wrapping it may ask for one byte more than there is.
    val source = SequenceInputStream(bytes, ByteArrayInputStream(ByteArray(1)))
    return object : InflaterInputStream(source, inflater, BUFFER) {
      override fun close() {
        super.close()
        inflater.end()
      }
    }
  }

  private fun readList(): List<Entry> {
    val size = file.size()
    if (size < END_SIZE) throw NotAZipException()
    // The end may be followed by a comment, so it is looked for from the back.
    val tailSize = minOf(size, END_SIZE + LONGEST_COMMENT).toInt()
    val tail = read(size - tailSize, tailSize)
    val end = (tailSize - END_SIZE.toInt() downTo 0).firstOrNull { tail.getInt(it) == END } ?: throw NotAZipException()
    var listSize = tail.long(end + 12)
    var listAt = tail.long(end + 16)
    if (listAt == UNKNOWN || listSize == UNKNOWN || tail.size(end + 10) == 0xFFFF) {
      val finderAt = size - tailSize + end - FINDER_SIZE
      val finder = read(finderAt, FINDER_SIZE)
      if (finder.getInt(0) == FINDER) {
        val whole = read(finder.getLong(8), END64_SIZE)
        if (whole.getInt(0) != END64) throw NotAZipException()
        listSize = whole.getLong(40)
        listAt = whole.getLong(48)
      }
    }
    if (listSize !in 0..LARGEST_LIST) throw NotAZipException()
    val list = read(listAt, listSize.toInt())
    val found = mutableListOf<Entry>()
    var at = 0
    while (at + LISTED_SIZE <= list.limit() && list.getInt(at) == LISTED) {
      found += entry(list, at)
      at += LISTED_SIZE + list.size(at + 28) + list.size(at + 30) + list.size(at + 32)
    }
    return found
  }

  private fun entry(list: ByteBuffer, at: Int): Entry {
    val nameSize = list.size(at + 28)
    val extraAt = at + LISTED_SIZE + nameSize
    val extraEnd = extraAt + list.size(at + 30)
    if (extraEnd > list.limit()) throw NotAZipException()
    var packedSize = list.long(at + 20)
    var place = list.long(at + 42)
    // What does not fit in four bytes follows here, in this order.
    val extra = extra(list, extraAt, extraEnd)
    if (extra != null) {
      var next: Int = extra
      if (list.long(at + 24) == UNKNOWN) next += 8
      if (packedSize == UNKNOWN) packedSize = list.getLong(next).also { next += 8 }
      if (place == UNKNOWN) place = list.getLong(next)
    }
    val name = ByteArray(nameSize) { list.get(at + LISTED_SIZE + it) }.decodeToString()
    val packed =
      when (list.size(at + 10)) {
        0 -> false
        8 -> true
        else -> throw NotAZipException()
      }
    return Entry(name, packedSize, packed, place)
  }

  private fun extra(list: ByteBuffer, from: Int, until: Int): Int? {
    var at = from
    while (at + 4 <= until) {
      if (list.size(at) == EXTRA64) return at + 4
      at += 4 + list.size(at + 2)
    }
    return null
  }

  private fun read(at: Long, size: Int): ByteBuffer {
    if (at < 0 || at + size > file.size()) throw NotAZipException()
    val bytes = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
    while (bytes.hasRemaining()) if (file.read(bytes, at + bytes.position()) < 0) throw NotAZipException()
    bytes.flip()
    return bytes
  }

  private inner class Part(private var at: Long, private val end: Long) : InputStream() {
    private val one = ByteArray(1)

    override fun read() = if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF

    override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
      if (length == 0) return 0
      val most = minOf(length.toLong(), end - at).toInt()
      if (most <= 0) return -1
      val count = file.read(ByteBuffer.wrap(bytes, offset, most), at)
      if (count > 0) at += count
      return count
    }
  }

  private companion object {
    const val LOCAL = 0x04034b50
    const val LOCAL_SIZE = 30
    const val LISTED = 0x02014b50
    const val LISTED_SIZE = 46
    const val END = 0x06054b50
    const val END_SIZE = 22L
    const val END64 = 0x06064b50
    const val END64_SIZE = 56
    const val FINDER = 0x07064b50
    const val FINDER_SIZE = 20
    const val EXTRA64 = 1
    const val UNKNOWN = 0xFFFFFFFF
    const val LONGEST_COMMENT = 0xFFFF
    const val LARGEST_LIST = 64L * 1024 * 1024
    const val BUFFER = 16 * 1024
  }
}

private fun ByteBuffer.size(at: Int) = getShort(at).toInt() and 0xFFFF

private fun ByteBuffer.long(at: Int) = getInt(at).toLong() and 0xFFFFFFFF
