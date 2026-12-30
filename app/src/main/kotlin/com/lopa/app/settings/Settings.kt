package com.lopa.app.settings

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Choices that stay on this phone. */
class Settings(context: Context) {
  private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

  val autoPause = Choice("autoPause")
  val voice = Choice("voice")
  val keepScreenOn = Choice("keepScreenOn", default = false)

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
