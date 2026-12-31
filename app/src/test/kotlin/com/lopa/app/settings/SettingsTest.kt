package com.lopa.app.settings

import android.content.ContextWrapper
import android.content.SharedPreferences
import com.lopa.app.data.ActivityType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTest {

  private val phone = Phone()

  @Test
  fun aNewPhoneIsAskedForAPurposeOnce() {
    val settings = Settings(phone)
    assertTrue(settings.isNew())
    assertNull(settings.purpose.value)
    settings.choose(Purpose.BOTH)
    assertFalse(settings.isNew())
    assertFalse(Settings(phone).isNew())
    assertEquals(Purpose.BOTH, Settings(phone).purpose.value)
  }

  @Test
  fun whoeverUsedLopaBeforeIsNotAsked() {
    Settings(phone).tourSeen.set(true)
    assertFalse(Settings(phone).isNew())
  }

  @Test
  fun lopaOpensWithWhatFitsThePurpose() {
    Settings(phone).choose(Purpose.WALKING)
    assertEquals(ActivityType.WALK, Settings(phone).activity.value)
    Settings(phone).choose(Purpose.FASTER)
    assertEquals(ActivityType.RUN, Settings(phone).activity.value)
  }
}

/** Keeps the preferences in memory. */
private class Phone : ContextWrapper(null) {
  private val kept = mutableMapOf<String, Any?>()

  override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = Preferences(kept)
}

private class Preferences(private val kept: MutableMap<String, Any?>) :
  SharedPreferences, SharedPreferences.Editor {
  override fun getAll() = kept

  override fun getString(key: String, default: String?) = kept[key] as String? ?: default

  override fun getBoolean(key: String, default: Boolean) = kept[key] as Boolean? ?: default

  override fun getInt(key: String, default: Int) = kept[key] as Int? ?: default

  override fun getLong(key: String, default: Long) = kept[key] as Long? ?: default

  override fun getFloat(key: String, default: Float) = kept[key] as Float? ?: default

  override fun getStringSet(key: String, default: Set<String>?) = error("Not used")

  override fun contains(key: String) = key in kept

  override fun edit() = this

  override fun putString(key: String, value: String?) = put(key, value)

  override fun putBoolean(key: String, value: Boolean) = put(key, value)

  override fun putInt(key: String, value: Int) = put(key, value)

  override fun putLong(key: String, value: Long) = put(key, value)

  override fun putFloat(key: String, value: Float) = put(key, value)

  override fun putStringSet(key: String, values: Set<String>?) = put(key, values)

  override fun remove(key: String) = put(key, null)

  override fun clear() = apply { kept.clear() }

  override fun commit() = true

  override fun apply() = Unit

  override fun registerOnSharedPreferenceChangeListener(
    listener: SharedPreferences.OnSharedPreferenceChangeListener
  ) = Unit

  override fun unregisterOnSharedPreferenceChangeListener(
    listener: SharedPreferences.OnSharedPreferenceChangeListener
  ) = Unit

  private fun put(key: String, value: Any?) = apply { kept[key] = value }
}
