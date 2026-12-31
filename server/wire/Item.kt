package com.lopa.wire

import kotlinx.serialization.Serializable

/**
 * Something small that the runner made, such as a goal. Only the phone reads [body], which is JSON,
 * or null once it is deleted.
 */
@Serializable
data class WireItem(
  val kind: String,
  val id: String,
  val updatedAtMs: Long,
  val body: String? = null,
)
