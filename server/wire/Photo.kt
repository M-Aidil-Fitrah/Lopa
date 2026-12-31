package com.lopa.wire

import kotlinx.serialization.Serializable

/** A photo of a recording. Its picture, in base64, is missing in a list and once it is deleted. */
@Serializable
data class WirePhoto(
  val id: String,
  val recordingId: String,
  val addedAtMs: Long,
  val deletedAtMs: Long? = null,
  val jpeg: String? = null,
)
