package com.lopa.app

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** The tabs. */
@Serializable data object Main : NavKey

@Serializable data object Record : NavKey

@Serializable data class SaveRecording(val id: String) : NavKey

@Serializable data class RecordingDetail(val id: String) : NavKey

@Serializable data class EditRecording(val id: String) : NavKey

@Serializable data object Preferences : NavKey

@Serializable data object SyncPreferences : NavKey
