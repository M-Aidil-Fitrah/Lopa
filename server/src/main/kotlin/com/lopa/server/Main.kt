package com.lopa.server

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import javax.sql.DataSource
import org.flywaydb.core.Flyway

fun main() {
  val config = Config.from(System::getenv)
  val database =
    HikariDataSource(
      HikariConfig().apply {
        jdbcUrl = config.jdbcUrl
        username = config.user
        password = config.password
        maximumPoolSize = 4
        connectionTimeout = 5_000
        // Lets the pool start while the database is still starting. Flyway waits for it.
        initializationFailTimeout = -1
      }
    )
  migrate(database)
  embeddedServer(Netty, port = config.port, host = "0.0.0.0") {
      lopa(Recordings(database), Items(database), Photos(database), config.token)
    }
    .start(wait = true)
}

fun migrate(database: DataSource) {
  Flyway.configure().dataSource(database).connectRetries(10).load().migrate()
}
