package com.lopa.app

/** What someone wants who opens the app from a widget. */
enum class Ask {
  HOME,
  RUN,
  STEPS;

  val action: String = "com.lopa.app.OPEN_$name"

  companion object {
    fun of(action: String?): Ask? = entries.find { it.action == action }
  }
}
