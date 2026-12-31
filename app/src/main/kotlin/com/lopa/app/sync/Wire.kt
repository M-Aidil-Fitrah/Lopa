package com.lopa.app.sync

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Feel
import com.lopa.app.data.ItemEntity
import com.lopa.app.data.LapEntity
import com.lopa.app.data.LapKind
import com.lopa.app.data.PhotoEntity
import com.lopa.app.data.PointEntity
import com.lopa.app.data.RecordingEntity
import com.lopa.app.data.SplitEntity
import com.lopa.wire.WireItem
import com.lopa.wire.WireLap
import com.lopa.wire.WirePhoto
import com.lopa.wire.WirePoint
import com.lopa.wire.WireRecording
import com.lopa.wire.WireSplit
import java.util.Base64

/** Only for a finished recording. */
internal fun RecordingEntity.toWire(
  points: List<PointEntity>,
  splits: List<SplitEntity>,
  laps: List<LapEntity>,
) =
  WireRecording(
    id = id,
    activity = activity.name,
    startedAtMs = startedAtMs,
    endedAtMs = endedAtMs!!,
    distanceM = distanceM,
    movingMs = movingMs,
    pointCount = pointCount,
    longestGapMs = longestGapMs,
    steps = steps,
    updatedAtMs = updatedAtMs,
    deletedAtMs = deletedAtMs,
    name = name,
    feel = feel?.name,
    splits = splits.map { WireSplit(it.km, it.movingMs, it.steps) },
    points =
      points.map {
        WirePoint(it.segment, it.movingMs, it.wallMs, it.lat, it.lon, it.altM, it.accuracyM, it.speedMps)
      },
    workout = workout,
    laps = laps.map { WireLap(it.kind.name, it.distanceM, it.movingMs) },
    shoe = shoeId,
    hidesStart = hidesStart,
    rhythm = rhythm,
  )

/** As it is kept on the phone, already marked as sent. */
internal fun WireRecording.toEntity() =
  RecordingEntity(
    id = id,
    activity = ActivityType.entries.find { it.name == activity } ?: ActivityType.RUN,
    startedAtMs = startedAtMs,
    endedAtMs = endedAtMs,
    distanceM = distanceM,
    movingMs = movingMs,
    pointCount = pointCount,
    longestGapMs = longestGapMs,
    steps = steps,
    updatedAtMs = updatedAtMs,
    deletedAtMs = deletedAtMs,
    syncedAtMs = updatedAtMs,
    name = name,
    feel = Feel.entries.find { it.name == feel },
    workout = workout,
    shoeId = shoe,
    hidesStart = hidesStart ?: true,
    rhythm = rhythm,
  )

internal fun WireRecording.pointEntities() =
  points.map {
    PointEntity(0, id, it.segment, it.movingMs, it.wallMs, it.lat, it.lon, it.altM, it.accuracyM, it.speedMps)
  }

internal fun WireRecording.splitEntities() = splits.map { SplitEntity(id, it.km, it.movingMs, it.steps) }

internal fun WireRecording.lapEntities() =
  laps.mapIndexed { index, it ->
    val kind = LapKind.entries.find { kind -> kind.name == it.kind } ?: LapKind.MARKED
    LapEntity(id, index + 1, kind, it.distanceM, it.movingMs)
  }

internal fun ItemEntity.toWire() = WireItem(kind, id, updatedAtMs, body)

/** As it is kept on the phone, already marked as sent. */
internal fun WireItem.toEntity() = ItemEntity(kind, id, body, updatedAtMs, syncedAtMs = updatedAtMs)

/** Null when it should have a [jpeg] and has none. */
internal fun PhotoEntity.toWire(jpeg: ByteArray?): WirePhoto? =
  when {
    deletedAtMs != null -> WirePhoto(id, recordingId, addedAtMs, deletedAtMs)
    jpeg != null -> WirePhoto(id, recordingId, addedAtMs, jpeg = Base64.getEncoder().encodeToString(jpeg))
    else -> null
  }

/** As it is kept on the phone, already marked as sent. */
internal fun WirePhoto.toEntity() = PhotoEntity(id, recordingId, addedAtMs, deletedAtMs, sent = true)
