package com.lopa.app.voice

import com.lopa.app.data.Split
import com.lopa.app.format.paceSecPerKm

/** What the voice says after each kilometre. */
fun splitSentence(split: Split): String {
  val pace = paceSecPerKm(meters = 1000.0, ms = split.movingMs) ?: 0
  return "Kilometer ${spell(split.km)}, ${spellDuration(pace * 1000L)}."
}

/** "satu jam dua menit lima detik" */
internal fun spellDuration(ms: Long): String {
  val seconds = (ms / 1000).toInt()
  return listOf(seconds / 3600 to "jam", seconds / 60 % 60 to "menit", seconds % 60 to "detik")
    .filter { (count, _) -> count > 0 }
    .joinToString(" ") { (count, unit) -> "${spell(count)} $unit" }
    .ifEmpty { "nol detik" }
}

/** "satu kilometer dua ratus meter" */
internal fun spellDistance(meters: Int): String =
  listOf(meters / 1000 to "kilometer", meters % 1000 to "meter")
    .filter { (count, _) -> count > 0 }
    .joinToString(" ") { (count, unit) -> "${spell(count)} $unit" }

/** Spells out a number, so the voice never reads two numbers as one decimal. */
internal fun spell(n: Int): String =
  when {
    n < SMALL.size -> SMALL[n]
    n < 20 -> "${SMALL[n - 10]} belas"
    n < 100 -> "${SMALL[n / 10]} puluh${rest(n % 10)}"
    n < 200 -> "seratus${rest(n - 100)}"
    n < 1_000 -> "${spell(n / 100)} ratus${rest(n % 100)}"
    n < 2_000 -> "seribu${rest(n - 1_000)}"
    else -> "${spell(n / 1_000)} ribu${rest(n % 1_000)}"
  }

private fun rest(n: Int) = if (n == 0) "" else " ${spell(n)}"

private val SMALL =
  listOf(
    "nol",
    "satu",
    "dua",
    "tiga",
    "empat",
    "lima",
    "enam",
    "tujuh",
    "delapan",
    "sembilan",
    "sepuluh",
    "sebelas",
  )
