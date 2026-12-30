package com.lopa.app.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerAddressTest {

  @Test
  fun theAddressIsCompletedAndTidied() {
    assertEquals("https://lopa.example.com", serverAddress("lopa.example.com"))
    assertEquals("https://lopa.example.com", serverAddress("  https://Lopa.Example.com/ "))
    assertEquals("https://lopa.example.com:8443/api", serverAddress("https://lopa.example.com:8443/api/"))
  }

  /** The route shows where someone lives, so it never travels in the open. */
  @Test
  fun onlyEncryptedAddressesAreTaken() {
    assertNull(serverAddress("http://lopa.example.com"))
    assertNull(serverAddress("HTTP://lopa.example.com"))
    assertNull(serverAddress("ftp://lopa.example.com"))
  }

  @Test
  fun nonsenseIsRefused() {
    for (typed in listOf("", "   ", "https://", "lopa example.com", "lopa", "https://a:b@lopa.example.com", "lopa.example.com?x=1")) {
      assertNull(typed, serverAddress(typed))
    }
  }
}
