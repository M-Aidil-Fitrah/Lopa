package com.lopa.app.weather

import android.content.SharedPreferences
import androidx.core.content.edit
import com.lopa.wire.wireJson
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/** The forecast for the next days from Open-Meteo, which only learns roughly where the phone is. */
class Weather(
  private val prefs: SharedPreferences,
  private val now: () -> Long = System::currentTimeMillis,
  private val ask: suspend (address: String) -> String?,
) {
  private val asking = Mutex()
  private var kept = read(prefs.getString(KEY, null))?.takeIf { now() - it.atMs in 0..USABLE_MS }
  private val forecast = MutableStateFlow(kept?.hours.orEmpty())

  /** Empty when nothing is known, or only what was said long ago. */
  val hours: StateFlow<List<WeatherHour>> = forecast.asStateFlow()

  suspend fun refresh(lat: Double, lon: Double): Unit =
    asking.withLock {
      val before = kept
      val near = before != null && abs(before.lat - lat) < NEAR && abs(before.lon - lon) < NEAR
      if (near && now() - before.atMs in 0..FRESH_MS) return
      val hours = ask(weatherAddress(lat, lon))?.let(::readWeather)
      if (hours != null) {
        val next = Kept(now(), rough(lat), rough(lon), hours)
        prefs.edit { putString(KEY, wireJson.encodeToString(next)) }
        kept = next
        forecast.value = hours
      } else if (!near || now() - before.atMs > USABLE_MS) {
        forecast.value = emptyList()
      }
    }

  suspend fun forget(): Unit =
    asking.withLock {
      prefs.edit { remove(KEY) }
      kept = null
      forecast.value = emptyList()
    }

  @Serializable
  private class Kept(val atMs: Long, val lat: Double, val lon: Double, val hours: List<WeatherHour>)

  private fun read(text: String?): Kept? =
    try {
      text?.let { wireJson.decodeFromString<Kept>(it) }
    } catch (_: SerializationException) {
      null
    }

  private companion object {
    const val KEY = "forecast"
    const val FRESH_MS = 3 * 3_600_000L
    const val USABLE_MS = 24 * 3_600_000L

    /** In degrees, some fifty kilometres. */
    const val NEAR = .5
  }
}

/** One digit after the point is about eleven kilometres. */
private fun rough(degrees: Double) = (degrees * 10).roundToInt() / 10.0

internal fun weatherAddress(lat: Double, lon: Double): String =
  "https://api.open-meteo.com/v1/forecast?" +
    String.format(Locale.ROOT, "latitude=%.1f&longitude=%.1f&", rough(lat), rough(lon)) +
    "hourly=temperature_2m,apparent_temperature,precipitation_probability&timeformat=unixtime"

@Serializable private class Answer(val hourly: Hourly? = null)

@Serializable
private class Hourly(
  val time: List<Long>,
  @SerialName("temperature_2m") val temperature: List<Double?>,
  @SerialName("apparent_temperature") val feels: List<Double?>,
  @SerialName("precipitation_probability") val rain: List<Double?>,
)

/** Null when [text] is not a forecast. */
internal fun readWeather(text: String): List<WeatherHour>? =
  try {
    wireJson.decodeFromString<Answer>(text).hourly?.let { hourly ->
      hourly.time.indices.mapNotNull { i ->
        WeatherHour(
          hourly.time[i] * 1_000,
          hourly.temperature.getOrNull(i) ?: return@mapNotNull null,
          hourly.feels.getOrNull(i) ?: return@mapNotNull null,
          (hourly.rain.getOrNull(i) ?: return@mapNotNull null).roundToInt(),
        )
      }
    }
  } catch (_: IllegalArgumentException) {
    null
  }
