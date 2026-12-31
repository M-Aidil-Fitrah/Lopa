package com.lopa.app.imports

import java.nio.channels.FileChannel
import kotlin.io.path.writeBytes
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArchiveTest {
  @get:Rule val folder = TemporaryFolder()

  private fun archive(vararg files: Pair<String, String>): Archive {
    val path = folder.newFile().toPath()
    path.writeBytes(zip(*files.map { (name, text) -> name to text.encodeToByteArray() }.toTypedArray()))
    return FileChannel.open(path).use { archiveOf(ZipIndex(it)) }
  }

  private val list =
    """
    Activity ID,Activity Date,Activity Name,Activity Type,Activity Description,Elapsed Time,Distance,Filename
    1,"Dec 1, 2026, 10:20:30 PM",Lari pagi,Run,"Panas,
    tetapi ""enak"" sekali",600,1.5,activities/1.gpx
    2,"Dec 2, 2026, 10:20:30 PM",Gowes,Ride,,600,9.5,activities/2.gpx.gz
    3,"Dec 3, 2026, 10:20:30 PM","Jalan, sore",Walk,,600,1.0,activities/3.fit.gz
    4,"Dec 4, 2026, 10:20:30 PM",Treadmill,Run,,600,3.0,
    5,"Dec 5, 2026, 10:20:30 PM",Hilang,Run,,600,3.0,activities/5.gpx
    6,"Dec 6, 2026, 10:20:30 PM",Aneh,Kabaddi,,600,3.0,activities/6.tcx.gz
    """
      .trimIndent()

  private fun Archive.names() = runs.map { it.entry.name }

  @Test
  fun theListOfStravaTellsWhatIsARun() {
    val archive =
      archive(
        "activities/1.gpx" to "",
        "activities/2.gpx.gz" to "",
        "activities/3.fit.gz" to "",
        "activities/6.tcx.gz" to "",
        "media/foto.jpg" to "",
        "activities.csv" to "\uFEFF$list",
      )
    assertEquals(listOf("activities/1.gpx", "activities/3.fit.gz", "activities/6.tcx.gz"), archive.names())
    assertEquals(listOf("Lari pagi", "Jalan, sore", "Aneh"), archive.runs.map { it.name })
    assertEquals(listOf(Sport.RUN, Sport.WALK, null), archive.runs.map { it.sport })
    assertEquals(1, archive.otherSports)
    // Written by hand on Strava, or missing.
    assertEquals(2, archive.withoutFile)
  }

  /** Strava writes the list in the language of the account. */
  @Test
  fun theListMayBeInIndonesian() {
    val archive =
      archive(
        "activities.csv" to
          "ID Aktivitas,Tanggal Aktivitas,Nama Aktivitas,Jenis Aktivitas,Nama file\r\n1,1 Des 2026,Pagi,Lari,activities/1.gpx\r\n2,2 Des 2026,Sore,Bersepeda,activities/2.gpx\r\n",
        "activities/1.gpx" to "",
        "activities/2.gpx" to "",
      )
    assertEquals(listOf("activities/1.gpx"), archive.names())
    assertEquals(Sport.RUN, archive.runs.single().sport)
  }

  @Test
  fun theArchiveMayLieInAFolder() {
    val archive = archive("export_1/activities.csv" to list, "export_1/activities/1.gpx" to "")
    assertEquals(listOf("export_1/activities/1.gpx"), archive.names())
  }

  /** Such as everything that Lopa wrote as GPX. */
  @Test
  fun withoutAListEveryFileMayBeARun() {
    val archive = archive("b.GPX" to "", "x/a.fit" to "", "c.tcx.gz" to "", "baca.txt" to "", "__MACOSX/._b.gpx" to "")
    assertEquals(listOf("b.GPX", "x/a.fit", "c.tcx.gz"), archive.names())
    assertEquals(null, archive.runs.first().name)
  }
}
