package com.lopa.app.progress

import com.lopa.app.data.Effort
import com.lopa.app.data.EffortDao
import com.lopa.app.data.RecordingDao
import com.lopa.app.data.Split
import com.lopa.app.data.checkpoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** The best efforts of all runs. A record is just the fastest of them, so it is never out of date. */
class Efforts(
  private val dao: EffortDao,
  private val recordings: RecordingDao,
  private val version: Int = BEST_EFFORTS_VERSION,
) {
  /** Oldest run first. */
  val ofRuns: Flow<List<Effort>> = dao.ofRuns()

  /** Finds the best efforts of every recording that has none yet, for as long as this is called. */
  suspend fun keepUp() = dao.waiting(version).collect { ids -> ids.forEach { find(it) } }

  private suspend fun find(id: String) {
    val recording = recordings.withDeleted(id) ?: return
    val points = recordings.points(id)
    val splits = recordings.splits(id).map { Split(it.km, it.movingMs) }
    val best = withContext(Dispatchers.Default) { bestEfforts(points, recording.checkpoint(splits)) }
    dao.replace(recording, best, version)
  }
}
