package com.lopa.app

import androidx.navigation3.runtime.NavKey
import com.lopa.app.data.RaceDistance
import com.lopa.app.training.Workout
import kotlinx.serialization.Serializable

/** The tabs. */
@Serializable data object Main : NavKey

/** What someone wants from Lopa. */
@Serializable data object ChoosePurpose : NavKey

/** Recording, with a [workout] from the plan or none yet. */
@Serializable data class Record(val workout: Workout? = null) : NavKey

/** The plan of eight weeks. */
@Serializable data object Training : NavKey

@Serializable data class SaveRecording(val id: String) : NavKey

@Serializable data class RecordingDetail(val id: String) : NavKey

@Serializable data class EditRecording(val id: String) : NavKey

/** A time over [distance], or over a distance that has no goal yet. */
@Serializable data class EditTimeGoal(val distance: RaceDistance?) : NavKey

@Serializable data object EditWeekGoal : NavKey

@Serializable data object EditDayGoal : NavKey

@Serializable data object Preferences : NavKey

@Serializable data object SyncPreferences : NavKey
