package com.lopa.server

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ConfigTest {

  private val token = "t".repeat(43)

  @Test
  fun theAddressCoolifyGivesIsUnderstood() {
    val config = configOf("DATABASE_URL" to "postgres://lopa:p%40ss%2Fw@db-1:5433/runs", "LOPA_TOKEN" to token)
    assertEquals("jdbc:postgresql://db-1:5433/runs", config.jdbcUrl)
    assertEquals("lopa", config.user)
    assertEquals("p@ss/w", config.password)
    assertEquals(8080, config.port)
  }

  @Test
  fun optionsInTheAddressStayAndThePortMayBeLeftOut() {
    val config = configOf("DATABASE_URL" to "postgresql://u:p@db/runs?sslmode=require", "LOPA_TOKEN" to token, "PORT" to "9000")
    assertEquals("jdbc:postgresql://db:5432/runs?sslmode=require", config.jdbcUrl)
    assertEquals(9000, config.port)
  }

  @Test
  fun aMissingAddressOrAWeakTokenStopsTheStart() {
    val url = "DATABASE_URL" to "postgres://u:p@db/runs"
    assertFailsWith<IllegalArgumentException> { configOf("LOPA_TOKEN" to token) }
    assertFailsWith<IllegalArgumentException> { configOf(url) }
    assertFailsWith<IllegalArgumentException> { configOf(url, "LOPA_TOKEN" to "short") }
  }

  private fun configOf(vararg values: Pair<String, String>) = Config.from(mapOf(*values)::get)
}
