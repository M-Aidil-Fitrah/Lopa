plugins {
  kotlin("jvm") version "2.3.20"
  kotlin("plugin.serialization") version "2.3.20"
  application
}

kotlin { jvmToolchain(21) }

// What the phone and the server say to each other. The app compiles the same files.
sourceSets { main { kotlin.srcDir("wire") } }

application { mainClass = "com.lopa.server.MainKt" }

val ktor = "3.6.3"

dependencies {
  implementation("io.ktor:ktor-server-netty:$ktor")
  implementation("io.ktor:ktor-server-status-pages:$ktor")
  implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
  implementation("com.zaxxer:HikariCP:7.1.0")
  implementation("org.flywaydb:flyway-database-postgresql:13.15.0")
  implementation("org.postgresql:postgresql:42.7.15")
  implementation("ch.qos.logback:logback-classic:1.6.10")

  testImplementation(kotlin("test-junit"))
  testImplementation("io.ktor:ktor-server-test-host:$ktor")
  testImplementation("io.zonky.test:embedded-postgres:2.2.3")
  testImplementation(platform("io.zonky.test.postgres:embedded-postgres-binaries-bom:18.7.0"))
}

tasks.test { useJUnit() }
