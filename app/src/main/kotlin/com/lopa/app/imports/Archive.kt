package com.lopa.app.imports

/** A file in an archive that may be a run or a walk, with what the list of the archive says. */
class ArchivedRun(val entry: ZipIndex.Entry, val name: String? = null, val sport: Sport? = null)

class Archive(
  val runs: List<ArchivedRun>,
  /** How many are something else, such as cycling. */
  val otherSports: Int = 0,
  /** Runs that were written down by hand on Strava. */
  val withoutFile: Int = 0,
)

/**
 * Finds the runs in the archive that Strava sends, or in any other zip with GPX, TCX or FIT files.
 */
fun archiveOf(zip: ZipIndex): Archive {
  val list = zip.entries.find { it.name == LIST || it.name.endsWith("/$LIST") }
  if (list == null) {
    val files = zip.entries.filter { RUN_FILE.containsMatchIn(it.name) && !it.name.startsWith("__MACOSX/") }
    return Archive(files.map { ArchivedRun(it) })
  }
  val folder = list.name.removeSuffix(LIST)
  val files = zip.entries.associateBy { it.name }
  val runs = mutableListOf<ArchivedRun>()
  var otherSports = 0
  var withoutFile = 0
  // Strava translates the first row, so the columns are known by their place and what is in them.
  for (row in rows(zip.open(list).use { it.readBytes() }.decodeToString())) {
    if (row.size <= SPORT || row[0].toLongOrNull() == null) continue
    val file = row.drop(SPORT + 1).find { it.startsWith("activities/") }?.let { files[folder + it] }
    val sport = sportOf(row[SPORT])
    when {
      sport == Sport.OTHER -> otherSports++
      file != null -> runs += ArchivedRun(file, row[NAME].trim().ifEmpty { null }, sport)
      else -> withoutFile++
    }
  }
  return Archive(runs, otherSports, withoutFile)
}

/** Splits CSV into rows. A cell in quotes may hold commas and new lines. */
private fun rows(text: String): List<List<String>> {
  val rows = mutableListOf<List<String>>()
  var row = mutableListOf<String>()
  val cell = StringBuilder()
  var quoted = false
  fun endCell() {
    row += cell.toString()
    cell.clear()
  }
  fun endRow() {
    endCell()
    rows += row
    row = mutableListOf()
  }
  var i = 0
  while (i < text.length) {
    val c = text[i]
    when {
      quoted && c == '"' && text.getOrNull(i + 1) == '"' -> {
        cell.append('"')
        i++
      }
      c == '"' -> quoted = !quoted
      quoted -> cell.append(c)
      c == ',' -> endCell()
      c == '\n' -> endRow()
      c != '\r' && c != '\uFEFF' -> cell.append(c)
    }
    i++
  }
  if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
  return rows
}

private const val LIST = "activities.csv"
private const val NAME = 2
private const val SPORT = 3
private val RUN_FILE = Regex("\\.(gpx|tcx|fit)(\\.gz)?$", RegexOption.IGNORE_CASE)
