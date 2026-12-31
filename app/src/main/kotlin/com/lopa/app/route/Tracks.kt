package com.lopa.app.route

import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingDao
import com.lopa.app.data.TrackDao
import com.lopa.app.data.TrackEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** The way of one recording, in as few points as it needs. */
data class Track(
  val recordingId: String,
  val activity: ActivityType,
  val startedAtMs: Long,
  val distanceM: Double,
  val movingMs: Long,
  val name: String?,
  val route: List<RoutePoint>,
)

/** The ways of all recordings, to draw together and to compare. */
class Tracks(private val dao: TrackDao, private val recordings: RecordingDao) {
  /** Newest first. */
  val all: Flow<List<Track>> =
    dao
      .all()
      .map { rows ->
        rows.map {
          Track(it.recordingId, it.activity, it.startedAtMs, it.distanceM, it.movingMs, it.name, routeOf(it.line))
        }
      }
      .flowOn(Dispatchers.Default)

  /** The ways that are taken again and again. */
  val regular: Flow<List<RegularRoute>> = all.map(::regularRoutes).flowOn(Dispatchers.Default)

  private val heats = mutableMapOf<ActivityType?, Pair<List<String>, List<HeatLine>>>()

  /** How often every road was used in [tracks]. Drawn anew only when there are other recordings. */
  suspend fun heat(tracks: List<Track>, only: ActivityType?): List<HeatLine> {
    val shown = tracks.filter { only == null || it.activity == only }
    val ids = shown.map { it.recordingId }
    heats[only]?.let { (known, heat) -> if (known == ids) return heat }
    val heat = withContext(Dispatchers.Default) { heatOf(shown.map { it.route }) }
    heats[only] = ids to heat
    return heat
  }

  /** Makes the track of every recording that has none yet, for as long as this is called. */
  suspend fun keepUp() = dao.waiting(TRACK_VERSION).collect { ids -> ids.forEach { make(it) } }

  private suspend fun make(id: String) {
    val route = recordings.route(id)
    val line = withContext(Dispatchers.Default) { route.thin(TOLERANCE_M).toText() }
    // Gone meanwhile, points and all.
    if (recordings.withDeleted(id)?.deletedAtMs != null) return
    dao.put(TrackEntity(id, TRACK_VERSION, line))
  }

  private companion object {
    const val TOLERANCE_M = 5.0
  }
}

/** Goes up when tracks have to be made anew. */
const val TRACK_VERSION = 1
