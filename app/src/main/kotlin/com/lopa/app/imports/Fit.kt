package com.lopa.app.imports

/** Whether a file that starts like [head] is a FIT file, the format of most sports watches. */
internal fun isFit(head: ByteArray) = head.size >= 12 && head.decodeToString(8, 12) == ".FIT"

/** Reads the moments and the sport out of a FIT file, and skips everything else a watch notes. */
internal fun readFit(bytes: ByteArray): List<ForeignRun> =
  try {
    val fit = Fit(bytes)
    var at = 0
    // Several files may follow each other in one.
    while (at < bytes.size) at = fit.readFile(at)
    if (fit.points.isEmpty()) emptyList() else listOf(ForeignRun(null, fit.sport(), fit.points))
  } catch (broken: IndexOutOfBoundsException) {
    throw NotARunException(broken)
  }

private class Field(val number: Int, val size: Int)

/** Says how the data of one kind of message lies in the file. */
private class Layout(val message: Int, val bigEndian: Boolean, val fields: List<Field>, val extraSize: Int)

private class Fit(private val bytes: ByteArray) {
  val points = mutableListOf<ForeignPoint>()
  private val sessions = mutableSetOf<Int>()
  private var sportMessage: Int? = null
  private val layouts = arrayOfNulls<Layout>(16)
  private var segment = 0
  private var paused = false
  private var lastStamp = 0L

  fun sport(): Sport? {
    val numbers = sessions.ifEmpty { setOfNotNull(sportMessage) }
    return when {
      numbers.isEmpty() || numbers == setOf(GENERIC) -> null
      numbers == setOf(RUNNING) -> Sport.RUN
      numbers.all { it == WALKING || it == HIKING } -> Sport.WALK
      else -> Sport.OTHER
    }
  }

  /** Returns where the next file starts. */
  fun readFile(start: Int): Int {
    val headSize = unsigned(start, 1, false).toInt()
    val head = bytes.copyOfRange(start, start + headSize)
    if (!isFit(head)) throw NotARunException()
    val end = start + headSize + unsigned(start + 4, 4, false)
    if (end > bytes.size) throw NotARunException()
    layouts.fill(null)
    var at = start + headSize
    while (at < end) at = readMessage(at)
    return end.toInt() + CHECKSUM_SIZE
  }

  private fun readMessage(start: Int): Int {
    val header = unsigned(start, 1, false).toInt()
    val short = header and 0x80 != 0
    if (!short && header and 0x40 != 0) return readLayout(start + 1, header and 0x0F, header and 0x20 != 0)

    val layout = layouts[if (short) header shr 5 and 0x03 else header and 0x0F] ?: throw NotARunException()
    // The short time is only the last five bits of the whole one, which has moved on since.
    if (short) lastStamp += ((header and 0x1F) - lastStamp) and 0x1F
    var at = start + 1
    val values = mutableMapOf<Int, Long>()
    for (field in layout.fields) {
      if (field.size in NUMBER_SIZES) {
        val value = unsigned(at, field.size, layout.bigEndian)
        if (value != unknown(field.size)) values[field.number] = value
      }
      at += field.size
    }
    values[TIMESTAMP]?.let { lastStamp = it }
    take(layout.message, values)
    return at + layout.extraSize
  }

  private fun readLayout(start: Int, local: Int, hasExtra: Boolean): Int {
    val bigEndian = unsigned(start + 1, 1, false) == 1L
    val message = unsigned(start + 2, 2, bigEndian).toInt()
    val count = unsigned(start + 4, 1, false).toInt()
    var at = start + 5
    val fields = List(count) { Field(byte(at + it * 3), byte(at + it * 3 + 1)) }
    at += count * 3
    var extraSize = 0
    if (hasExtra) {
      val extra = byte(at++)
      repeat(extra) { extraSize += byte(at + it * 3 + 1) }
      at += extra * 3
    }
    layouts[local] = Layout(message, bigEndian, fields, extraSize)
    return at
  }

  private fun take(message: Int, values: Map<Int, Long>) {
    when (message) {
      RECORD -> addPoint(values)
      SESSION -> values[5]?.let { sessions += it.toInt() }
      SPORT -> values[0]?.let { sportMessage = it.toInt() }
      EVENT ->
        if (values[0] == TIMER) {
          when (values[1]?.toInt()) {
            0 -> {
              if (paused && points.isNotEmpty()) segment = points.last().segment + 1
              paused = false
            }
            in STOPS -> paused = true
          }
        }
    }
  }

  private fun addPoint(values: Map<Int, Long>) {
    if (lastStamp == 0L) return
    val lat = values[0]?.degrees()
    val lon = values[1]?.degrees()
    val height = values[78] ?: values[2]
    points +=
      ForeignPoint(
        segment,
        (lastStamp + EPOCH_S) * 1_000,
        lat.takeIf { lon != null },
        lon.takeIf { lat != null },
        height?.let { it / 5.0 - 500 },
        values[5]?.let { it / 100.0 },
        values[4]?.toInt(),
      )
  }

  /** The highest of these numbers stands for a place that is not known. */
  private fun Long.degrees() =
    toInt().takeIf { it != Int.MAX_VALUE }?.let { it * 180.0 / (1L shl 31) }

  private fun byte(at: Int) = bytes[at].toInt() and 0xFF

  private fun unsigned(at: Int, size: Int, bigEndian: Boolean): Long {
    var value = 0L
    repeat(size) { value = value shl 8 or byte(if (bigEndian) at + it else at + size - 1 - it).toLong() }
    return value
  }

  private fun unknown(size: Int) = (1L shl (8 * size)) - 1

  // The numbers of messages and fields come from the public profile of the format.
  private companion object {
    const val TIMESTAMP = 253
    const val SPORT = 12
    const val SESSION = 18
    const val RECORD = 20
    const val EVENT = 21
    const val TIMER = 0L
    val STOPS = setOf(1, 4, 8, 9)
    const val GENERIC = 0
    const val RUNNING = 1
    const val WALKING = 11
    const val HIKING = 17
    val NUMBER_SIZES = setOf(1, 2, 4)
    const val CHECKSUM_SIZE = 2

    /** Seconds from 1970 to the first moment that a watch can write, the last day of 1989. */
    const val EPOCH_S = 631_065_600L
  }
}
