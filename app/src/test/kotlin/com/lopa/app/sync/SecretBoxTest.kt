package com.lopa.app.sync

import javax.crypto.KeyGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SecretBoxTest {

  private fun key() = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

  private val key = key()
  private val box = SecretBox { key }

  @Test
  fun whatIsLockedCanBeOpenedAgain() {
    val locked = box.lock("rahasia-123")
    assertFalse("rahasia" in locked)
    assertEquals("rahasia-123", box.open(locked))
  }

  @Test fun theSameSecretLooksDifferentEveryTime() = assertNotEquals(box.lock("a"), box.lock("a"))

  @Test
  fun aLostKeyOrADamagedBoxGivesNothing() {
    val locked = box.lock("rahasia")
    val other = key()
    assertNull(SecretBox { other }.open(locked))
    assertNull(box.open(locked.dropLast(4)))
    assertNull(box.open("%%%"))
    assertNull(box.open(""))
  }
}
