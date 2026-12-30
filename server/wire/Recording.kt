package com.lopa.wire

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// These names are what lies in the database of the server. A new one needs a default, and an old
// one never changes its meaning, because phone and server are not updated at the same moment.

/** One finished run or walk. A summary has no [splits] and [points], and neither has a deleted one. */
@Serializable
data class WireRecording(
  val id: String,
  val activity: String,
  val startedAtMs: Long,
  val endedAtMs: Long,
  val distanceM: Double,
  val movingMs: Long,
  val pointCount: Int,
  val longestGapMs: Long,
  val steps: Int,
  val updatedAtMs: Long,
  val deletedAtMs: Long? = null,
  val name: String? = null,
  val feel: String? = null,
  val splits: List<WireSplit> = emptyList(),
  val points: List<WirePoint> = emptyList(),
)

@Serializable data class WireSplit(val km: Int, val movingMs: Long)

@Serializable
data class WirePoint(
  val segment: Int,
  val movingMs: Long,
  val wallMs: Long,
  val lat: Double,
  val lon: Double,
  val altM: Double? = null,
  val accuracyM: Float,
  val speedMps: Float? = null,
)

val wireJson = Json { ignoreUnknownKeys = true }
