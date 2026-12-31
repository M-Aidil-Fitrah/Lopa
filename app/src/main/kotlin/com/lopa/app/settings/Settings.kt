package com.lopa.app.settings

import android.content.Context
import androidx.core.content.edit
import com.lopa.app.data.ActivityType
import com.lopa.app.route.FollowedRoute
import com.lopa.app.route.routeOf
import com.lopa.app.route.toText
import com.lopa.app.steps.Sitting
import com.lopa.app.training.Chase
import com.lopa.app.training.Intervals
import com.lopa.app.training.StepGoal
import com.lopa.app.training.Workout
import com.lopa.app.training.toJson
import com.lopa.app.training.workoutOf
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What someone wants from Lopa. */
enum class Purpose(val startsWith: ActivityType) {
  FASTER(ActivityType.RUN),
  WALKING(ActivityType.WALK),
  BOTH(ActivityType.RUN),
}

/** Whether the app is dark or light. */
enum class Look {
  DARK,
  LIGHT,
  PHONE;

  fun isLight(phoneIsLight: Boolean): Boolean = this == LIGHT || (this == PHONE && phoneIsLight)
}

/** Choices that stay on this phone. */
class Settings(context: Context) {
  private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

  val autoPause = Choice("autoPause")
  val voice = Choice("voice")
  val keepScreenOn = Choice("keepScreenOn", default = false)
  val tourSeen = Choice("tourSeen", default = false)
  val moveReminder = Choice("moveReminder", default = false)

  /** Off until someone agrees to send where they are, roughly. */
  val weather = Choice("weather", default = false)

  private val looks =
    MutableStateFlow(Look.entries.find { it.name == prefs.getString("look", null) } ?: Look.DARK)

  val look: StateFlow<Look> = looks.asStateFlow()

  fun show(look: Look) {
    prefs.edit { putString("look", look.name) }
    looks.value = look
  }

  /** A name for this phone that says nothing about it. */
  val phone: String =
    prefs.getString("phone", null)
      ?: UUID.randomUUID().toString().take(8).also { prefs.edit { putString("phone", it) } }

  /** How long there were few steps, as of the last look at the counter. */
  var sitting: Sitting
    get() = Sitting(prefs.getLong("sittingSinceMs", 0), prefs.getInt("sittingSteps", 0))
    set(value) =
      prefs.edit {
        putLong("sittingSinceMs", value.sinceMs)
        putInt("sittingSteps", value.steps)
      }

  private val weighs = MutableStateFlow(prefs.getInt("weightKg", 0).takeIf { it > 0 })

  /** Null until someone wants to know their energy. */
  val weightKg: StateFlow<Int?> = weighs.asStateFlow()

  fun weigh(kg: Int?) {
    prefs.edit { putInt("weightKg", kg ?: 0) }
    weighs.value = kg
  }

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

  private val chosen =
    MutableStateFlow(Purpose.entries.find { it.name == prefs.getString("purpose", null) })

  /** Null until it was asked. */
  val purpose: StateFlow<Purpose?> = chosen.asStateFlow()

  /** Nobody has used Lopa on this phone yet. */
  fun isNew(): Boolean = purpose.value == null && !tourSeen.on.value

  /** From now on the home screen opens with what fits this purpose. */
  fun choose(purpose: Purpose) {
    prefs.edit { putString("purpose", purpose.name) }
    chosen.value = purpose
    pick(purpose.startsWith)
  }

  /** The workouts that were set up last, to start the next time with them. */
  val intervals = Kept("intervals", { it as? Intervals ?: Intervals() })
  val chase = Kept("chase", { it as? Chase })
  val stepGoal = Kept("stepGoal", { it as? StepGoal })

  private val followed =
    MutableStateFlow(
      prefs.getString("guideLine", null)?.let(::routeOf)?.takeIf { it.size > 1 }?.let {
        FollowedRoute(prefs.getString("guideName", null).orEmpty(), it)
      }
    )

  /** The route to follow in the next recording, or in the one that goes on. */
  val guide: StateFlow<FollowedRoute?> = followed.asStateFlow()

  fun follow(route: FollowedRoute?) {
    prefs.edit {
      putString("guideName", route?.name)
      putString("guideLine", route?.route?.toText())
    }
    followed.value = route
  }

  /** A workout, or null when there is none. */
  inner class Kept<T : Workout?>(private val key: String, read: (Workout?) -> T) {
    private val current = MutableStateFlow(read(workoutOf(prefs.getString(key, null))))
    val value: StateFlow<T> = current.asStateFlow()

    fun set(workout: T) {
      prefs.edit { putString(key, workout?.toJson()) }
      current.value = workout
    }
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
