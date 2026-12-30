package com.lopa.app.settings

import android.content.Context
import androidx.core.content.edit
import com.lopa.app.data.ActivityType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Choices that stay on this phone. */
class Settings(context: Context) {
  private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

  val autoPause = Choice("autoPause")
  val voice = Choice("voice")
  val keepScreenOn = Choice("keepScreenOn", default = false)
  val tourSeen = Choice("tourSeen", default = false)

  private val lastActivity =
    MutableStateFlow(
      ActivityType.entries.find { it.name == prefs.getString("activity", null) } ?: ActivityType.RUN
    )

  /** What was picked last, running or walking. */
  val activity: StateFlow<ActivityType> = lastActivity.asStateFlow()

  fun pick(activity: ActivityType) {
    prefs.edit { putString("activity", activity.name) }
    lastActivity.value = activity
  }

  /** An on or off choice. */
  inner class Choice(private val key: String, default: Boolean = true) {
    private val current = MutableStateFlow(prefs.getBoolean(key, default))
    val on: StateFlow<Boolean> = current.asStateFlow()

    fun set(on: Boolean) {
      prefs.edit { putBoolean(key, on) }
      current.value = on
    }
  }
}
