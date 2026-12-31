package com.lopa.app.imports

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.nio.file.Path
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.writeBytes
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ZipIndexTest {
  @get:Rule val folder = TemporaryFolder()

  private fun write(bytes: ByteArray): Path = folder.newFile().toPath().also { it.writeBytes(bytes) }

  private fun <T> open(bytes: ByteArray, use: (ZipIndex) -> T): T =
    FileChannel.open(write(bytes)).use { use(ZipIndex(it)) }

  private fun ZipIndex.text(name: String) = open(entries.single { it.name == name }).use { it.readBytes() }.decodeToString()

  @Test
  fun filesAreReadInAnyOrder() {
    val long = "panjang ".repeat(20_000)
    open(zip("a.txt" to "halo".encodeToByteArray(), "b/é.txt" to long.encodeToByteArray(), "c.txt" to ByteArray(0))) {
      assertEquals(listOf("a.txt", "b/é.txt", "c.txt"), it.entries.map { entry -> entry.name })
      assertEquals(long, it.text("b/é.txt"))
      assertEquals("halo", it.text("a.txt"))
      assertEquals("", it.text("c.txt"))
    }
  }

  @Test
  fun aFileMayLieInItUnpacked() {
    val bytes = "halo".encodeToByteArray()
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
      zip.setComment("arsip ".repeat(100))
      zip.putNextEntry(
        ZipEntry("a").apply {
          method = ZipEntry.STORED
          size = 4
          crc = CRC32().apply { update(bytes) }.value
        }
      )
      zip.write(bytes)
    }
    open(out.toByteArray()) { assertEquals("halo", it.text("a")) }
  }

  /** What an archive of more than 4 GB looks like: the real places are in a second list. */
  @Test
  fun aHugeArchive() {
    val plain = zip("a.txt" to "halo".encodeToByteArray())
    val end = plain.size - 22
    val view = ByteBuffer.wrap(plain).order(ByteOrder.LITTLE_ENDIAN)
    val listSize = view.getInt(end + 12)
    val listAt = view.getInt(end + 16)
    val packedSize = view.getInt(listAt + 20)
    val nameSize = view.getShort(listAt + 28).toInt()

    val list = plain.copyOfRange(listAt, listAt + listSize)
    val entry = ByteBuffer.wrap(list).order(ByteOrder.LITTLE_ENDIAN)
    entry.putInt(20, -1).putInt(24, -1).putInt(42, -1).putShort(30, 28)
    val extra = ByteBuffer.allocate(28).order(ByteOrder.LITTLE_ENDIAN)
    extra.putShort(1).putShort(24).putLong(4).putLong(packedSize.toLong()).putLong(0)
    val newList = list.copyOf(46 + nameSize) + extra.array()
    val end64 = ByteBuffer.allocate(56).order(ByteOrder.LITTLE_ENDIAN)
    end64.putInt(0x06064b50).putLong(44).putShort(45).putShort(45).putInt(0).putInt(0)
    end64.putLong(1).putLong(1).putLong(newList.size.toLong()).putLong(listAt.toLong())
    val finder = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN)
    finder.putInt(0x07064b50).putInt(0).putLong(listAt.toLong() + newList.size).putInt(1)
    val last = plain.copyOfRange(end, plain.size)
    ByteBuffer.wrap(last).order(ByteOrder.LITTLE_ENDIAN).putShort(8, -1).putShort(10, -1).putInt(12, -1).putInt(16, -1)

    open(plain.copyOf(listAt) + newList + end64.array() + finder.array() + last) {
      assertEquals("halo", it.text("a.txt"))
    }
  }

  @Test
  fun somethingElseIsRefused() {
    val whole = zip("a.txt" to "halo".encodeToByteArray())
    for (bytes in listOf(ByteArray(0), "halo".encodeToByteArray(), ByteArray(70_000), whole.copyOf(whole.size - 30))) {
      assertThrows(NotAZipException::class.java) { open(bytes) { it.entries } }
    }
    // The end is fine, but the list it points at is not there.
    val broken = whole.copyOfRange(whole.size - 22, whole.size)
    assertThrows(NotAZipException::class.java) { open(broken) { it.entries } }
  }

  @Test
  fun anEmptyArchive() {
    assertEquals(0, open(zip()) { it.entries.size })
    assertArrayEquals(arrayOf<String>(), open(zip()) { zip -> zip.entries.map { it.name }.toTypedArray() })
  }
}
