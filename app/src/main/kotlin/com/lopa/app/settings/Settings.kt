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

  /** An on or off choice that starts switched on. */
  inner class Choice(private val key: String) {
    private val current = MutableStateFlow(prefs.getBoolean(key, true))
    val on: StateFlow<Boolean> = current.asStateFlow()

    fun set(on: Boolean) {
      prefs.edit { putBoolean(key, on) }
      current.value = on
    }
  }
}
