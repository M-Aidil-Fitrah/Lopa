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

/** Draws a new route, or changes the one with [id]. */
@Serializable data class DrawRoute(val id: String? = null) : NavKey

@Serializable data object MeasureDistance : NavKey

/** The routes that are taken often, and the ones that were drawn. */
@Serializable data object Routes : NavKey

/** The route whose first recording is [id]. */
@Serializable data class RegularRouteDetail(val id: String) : NavKey

/** What can stand on the home screen and the lock screen of the phone. */
@Serializable data object Widgets : NavKey

/** The plan of eight weeks. */
@Serializable data object Training : NavKey

@Serializable data class SaveRecording(val id: String) : NavKey

@Serializable data class RecordingDetail(val id: String) : NavKey

/** Makes a picture of a recording for others. */
@Serializable data class ShareRecording(val id: String) : NavKey

@Serializable data class EditRecording(val id: String) : NavKey

/** A time over [distance], or over a distance that has no goal yet. */
@Serializable data class EditTimeGoal(val distance: RaceDistance?) : NavKey

@Serializable data object EditWeekGoal : NavKey

@Serializable data object EditDayGoal : NavKey

@Serializable data object Preferences : NavKey

/** The shoes with [id], or a new pair. */
@Serializable data class ShoeDetail(val id: String?) : NavKey

@Serializable data object SyncPreferences : NavKey

@Serializable data object Badges : NavKey

@Serializable data object YearRecap : NavKey

/** Runs from a watch or from Strava. */
@Serializable data object ImportRuns : NavKey

@Serializable data object BackupPreferences : NavKey
