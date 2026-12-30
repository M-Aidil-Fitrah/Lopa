package com.lopa.server

import java.security.MessageDigest

/** Lets in whoever has the token, and slows down whoever guesses. */
internal class Door(token: String, private val now: () -> Long = System::nanoTime) {
  enum class Answer { IN, WRONG, SLOW_DOWN }

  private val expected = digest(token)
  private var windowStart = now()
  private var wrong = 0

  fun knock(authorization: String?): Answer {
    val given = authorization?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX).orEmpty()
    // Comparing digests in constant time tells nothing about how much of a guess was right.
    if (MessageDigest.isEqual(expected, digest(given))) return Answer.IN
    return if (countWrong() > MOST_WRONG) Answer.SLOW_DOWN else Answer.WRONG
  }

  @Synchronized
  private fun countWrong(): Int {
    if (now() - windowStart > MINUTE_NS) {
      windowStart = now()
      wrong = 0
    }
    return ++wrong
  }

  private fun digest(text: String) =
    MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray())

  private companion object {
    const val PREFIX = "Bearer "
    const val MOST_WRONG = 20
    const val MINUTE_NS = 60_000_000_000
  }
}
