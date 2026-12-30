package com.lopa.server

import java.net.URI
import java.net.URLDecoder

/** What the server needs to know, from the environment. */
class Config(
  val jdbcUrl: String,
  val user: String,
  val password: String,
  val token: String,
  val port: Int,
) {
  companion object {
    fun from(env: (String) -> String?): Config {
      val address = env("DATABASE_URL").orEmpty()
      require(address.isNotBlank()) { "DATABASE_URL is missing" }
      val token = env("LOPA_TOKEN").orEmpty()
      require(token.length >= SHORTEST_TOKEN) {
        "LOPA_TOKEN needs at least $SHORTEST_TOKEN characters, such as from: openssl rand -hex 32"
      }
      val uri = URI(address)
      val login = uri.rawUserInfo.orEmpty().split(":", limit = 2).map { URLDecoder.decode(it.replace("+", "%2B"), Charsets.UTF_8) }
      require(uri.host != null && login.size == 2) { "DATABASE_URL must be postgres://user:password@host:port/name" }
      val port = if (uri.port == -1) 5432 else uri.port
      val options = uri.rawQuery?.let { "?$it" }.orEmpty()
      return Config(
        jdbcUrl = "jdbc:postgresql://${uri.host}:$port${uri.rawPath}$options",
        user = login[0],
        password = login[1],
        token = token,
        port = env("PORT")?.toInt() ?: 8080,
      )
    }

    private const val SHORTEST_TOKEN = 32
  }
}
