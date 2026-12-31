package com.lopa.app.share

/** What a picture to share can show. */
enum class Shown {
  DISTANCE,
  /** Steps, for a walk. */
  PACE,
  TIME,
  KILO,
}

data class ShareChoice(private val shown: Set<Shown> = Shown.entries.toSet()) {
  operator fun contains(it: Shown) = it in shown

  /** At least one figure always stays. */
  fun toggle(it: Shown): ShareChoice {
    val after = if (it in shown) shown - it else shown + it
    return if ((after - Shown.KILO).isEmpty()) this else ShareChoice(after)
  }

  /** The large figure, and the ones next to it, by who comes first. */
  fun ranked(vararg order: Shown): Pair<Shown, List<Shown>> {
    val there = order.filter { it in shown }
    return there.first() to there.drop(1)
  }
}
