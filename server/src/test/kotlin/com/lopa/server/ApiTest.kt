package com.lopa.server

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.lopa.wire.WireItem
import com.lopa.wire.WireLap
import com.lopa.wire.WirePhoto
import com.lopa.wire.WirePoint
import com.lopa.wire.WireRecording
import com.lopa.wire.WireSplit
import com.lopa.wire.wireJson
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.sql.DataSource
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.AfterClass
import org.junit.BeforeClass
import org.slf4j.LoggerFactory

class ApiTest {

  private val run =
    WireRecording(
      id = UUID.randomUUID().toString(),
      activity = "RUN",
      startedAtMs = 1_000,
      endedAtMs = 9_000,
      distanceM = 1_234.5678901234,
      movingMs = 400_000,
      pointCount = 2,
      longestGapMs = 1_500,
      steps = 987,
      updatedAtMs = 10_000,
      name = "Lari \"pagi\" 🦌",
      feel = "RIGHT",
      splits = listOf(WireSplit(1, 325_000)),
      points =
        listOf(
          WirePoint(0, 0, 1_000, -6.2186123456789, 106.8022987654321, 12.5, 4.2f, 2.9f),
          WirePoint(1, 1_000, 2_000, -6.2187, 106.8023, null, 3.79f, null),
        ),
      workout = """{"type":"intervals","repeats":4}""",
      laps = listOf(WireLap("WARM_UP", 1_000.25, 330_000), WireLap("REPEAT", 234.3, 70_000)),
      shoe = "daily",
      hidesStart = false,
      rhythm = "160,164,12",
    )

  private val goal = WireItem("time-goal", "FIVE_KM", updatedAtMs = 10, body = """{"movingMs":1500000}""")

  @AfterTest
  fun empty() {
    database.connection.use { it.createStatement().execute("TRUNCATE recording, item, photo CASCADE") }
  }

  @Test
  fun healthNeedsNoToken() = api { assertEquals(HttpStatusCode.OK, get("/health").status) }

  @Test
  fun healthTellsWhenTheDatabaseIsGone() {
    val broken = object : DataSource by database {
      override fun getConnection() = throw java.sql.SQLException("gone")
    }
    api(broken) { assertEquals(HttpStatusCode.ServiceUnavailable, get("/health").status) }
  }

  @Test
  fun withoutTheTokenNothingHappens() = api {
    send(run)
    for (token in listOf(null, "", "x".repeat(43), "${TOKEN}x", TOKEN.dropLast(1))) {
      assertEquals(HttpStatusCode.Unauthorized, send(run.copy(updatedAtMs = 99_999), token).status)
      assertEquals(HttpStatusCode.Unauthorized, read("/v1/recordings", token).status)
      assertEquals(HttpStatusCode.Unauthorized, read("/v1/recordings/${run.id}", token).status)
    }
    assertEquals(run, recording(run.id))
  }

  @Test
  fun guessingTokensIsSlowedDownButTheRightOneStillWorks() = api {
    val answers = List(40) { read("/v1/recordings", "wrong$it").status }
    assertEquals(HttpStatusCode.Unauthorized, answers.first())
    assertEquals(HttpStatusCode.TooManyRequests, answers.last())
    assertEquals(HttpStatusCode.OK, read("/v1/recordings").status)
  }

  @Test
  fun aRecordingComesBackExactlyAsSent() = api {
    assertEquals(HttpStatusCode.NoContent, send(run).status)
    assertEquals(run, recording(run.id))
  }

  @Test
  fun sendingTwiceKeepsOne() = api {
    send(run)
    assertEquals(HttpStatusCode.NoContent, send(run).status)
    assertEquals(listOf(run.id), list().map { it.id })
  }

  @Test
  fun aChangeReplacesTheOldVersion() = api {
    send(run)
    val changed = run.copy(activity = "WALK", name = null, feel = null, updatedAtMs = 20_000)
    send(changed)
    assertEquals(changed, recording(run.id))
  }

  @Test
  fun anOlderVersionIsRefused() = api {
    send(run)
    val old = run.copy(name = "old", updatedAtMs = run.updatedAtMs - 1, points = emptyList())
    assertEquals(HttpStatusCode.Conflict, send(old).status)
    assertEquals(run, recording(run.id))
  }

  @Test
  fun deletingDropsTheRouteAndWhatWasWritten() = api {
    send(run)
    // Even when a phone would still send them along.
    send(run.copy(deletedAtMs = 20_000, updatedAtMs = 20_000))
    val left = recording(run.id)
    assertEquals(20_000, left.deletedAtMs)
    assertEquals(null, left.name)
    assertEquals(null, left.feel)
    assertEquals(null, left.workout)
    assertEquals(null, left.shoe)
    assertEquals(null, left.rhythm)
    assertTrue(left.points.isEmpty() && left.splits.isEmpty() && left.laps.isEmpty())
    database.connection.use {
      val rows = it.createStatement().executeQuery("SELECT count(*) FROM track")
      rows.next()
      assertEquals(0, rows.getInt(1))
    }
  }

  @Test
  fun theListHasSummariesOfWhatChangedSince() = api {
    val later = run.copy(id = UUID.randomUUID().toString(), updatedAtMs = 30_000)
    val gone = run.copy(id = UUID.randomUUID().toString(), updatedAtMs = 40_000, deletedAtMs = 40_000)
    listOf(run, later, gone).forEach { send(it) }
    assertEquals(listOf(run.id, later.id, gone.id), list().map { it.id })
    assertEquals(listOf(later.id, gone.id), list(since = 10_000).map { it.id })
    val summary = later.copy(points = emptyList(), splits = emptyList(), laps = emptyList())
    assertEquals(summary, list(since = 10_000).first())
    assertEquals(HttpStatusCode.BadRequest, read("/v1/recordings?since=yesterday").status)
  }

  @Test
  fun whatIsNotThereIsNotFound() = api {
    assertEquals(HttpStatusCode.NotFound, read("/v1/recordings/${UUID.randomUUID()}").status)
    assertEquals(HttpStatusCode.NotFound, read("/v1/recordings/nonsense").status)
  }

  @Test
  fun brokenBodiesAreRefused() = api {
    suspend fun status(body: ByteArray, id: String = run.id) = put(id, body).status
    val good = wireJson.encodeToString(run)
    assertEquals(HttpStatusCode.BadRequest, status(good.encodeToByteArray()))
    assertEquals(HttpStatusCode.BadRequest, status(gzip("{")))
    assertEquals(HttpStatusCode.BadRequest, status(gzip(good).copyOf(60)))
    assertEquals(HttpStatusCode.BadRequest, status(gzip(good), UUID.randomUUID().toString()))
    assertEquals(HttpStatusCode.BadRequest, status(gzip(good.replace(run.id, "x")), "x"))
    // Postgres cannot store this character, and the phone would try again forever.
    assertEquals(HttpStatusCode.NoContent, send(run.copy(name = "a\u0000b")).status)
    assertEquals("ab", recording(run.id).name)
  }

  @Test
  fun hugeBodiesAreRefused() = api {
    val noise = ByteArray(MOST_BYTES + 1).also { java.util.Random(1).nextBytes(it) }
    assertEquals(HttpStatusCode.PayloadTooLarge, put(run.id, noise).status)
    val bomb = ByteArrayOutputStream().also { out ->
      GZIPOutputStream(out).use { zip -> repeat(MOST_UNPACKED_BYTES / 65_536 + 1) { zip.write(ByteArray(65_536) { 32 }) } }
    }
    assertEquals(HttpStatusCode.PayloadTooLarge, put(run.id, bomb.toByteArray()).status)
  }

  @Test
  fun anItemComesBackExactlyAsSentAndTheNewestStays() = api {
    assertEquals(HttpStatusCode.NoContent, send(goal).status)
    assertEquals(listOf(goal), items())
    val changed = goal.copy(updatedAtMs = 20, body = """{"movingMs":1440000}""")
    assertEquals(HttpStatusCode.NoContent, send(changed).status)
    assertEquals(HttpStatusCode.Conflict, send(goal).status)
    // The same id in another kind is something else.
    val other = goal.copy(kind = "shoe", updatedAtMs = 30)
    send(other)
    assertEquals(listOf(changed, other), items())
    send(changed.copy(updatedAtMs = 40, body = null))
    assertEquals(listOf(other, changed.copy(updatedAtMs = 40, body = null)), items())
  }

  @Test
  fun itemsNeedTheTokenAndARightName() = api {
    assertEquals(HttpStatusCode.Unauthorized, send(goal, token = "wrong").status)
    assertEquals(HttpStatusCode.Unauthorized, read("/v1/items", token = null).status)
    assertEquals(HttpStatusCode.BadRequest, send(goal, path = "time-goal/TEN_KM").status)
    assertEquals(HttpStatusCode.BadRequest, send(goal, path = "shoe/FIVE_KM").status)
    assertEquals(HttpStatusCode.BadRequest, send(goal.copy(id = "a.b"), path = "time-goal/a.b").status)
    assertEquals(HttpStatusCode.BadRequest, send(goal.copy(id = "a".repeat(65)), path = "time-goal/" + "a".repeat(65)).status)
    assertEquals(HttpStatusCode.NoContent, send(goal.copy(body = "a\u0000b")).status)
    assertEquals("ab", items().single().body)
  }

  @Test
  fun theLogNeverHasAPlaceOrTheToken() {
    val lines = ListAppender<ILoggingEvent>().apply { start() }
    val root = LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME) as Logger
    root.addAppender(lines)
    api {
      send(run)
      read("/v1/recordings/${run.id}")
      read("/v1/recordings", "wrong")
      put(run.id, gzip(wireJson.encodeToString(run).dropLast(5)))
    }
    root.detachAppender(lines)
    val text = lines.list.joinToString("\n") { "${it.formattedMessage} ${it.throwableProxy?.message}" }
    assertTrue("PUT" in text, text)
    for (secret in listOf("6.2186", "106.80", TOKEN, "pagi")) assertFalse(secret in text, text)
  }

  private val jpeg = Base64.getEncoder().encodeToString(byteArrayOf(-1, -40, -1, 1, 2, 3))
  private val photo = WirePhoto(UUID.randomUUID().toString(), run.id, addedAtMs = 5, jpeg = jpeg)

  @Test
  fun aPhotoComesBackExactlyAsSent() = api {
    assertEquals(HttpStatusCode.NoContent, send(photo).status)
    assertEquals(HttpStatusCode.NoContent, send(photo).status)
    assertEquals(listOf(photo.copy(jpeg = null)), photos())
    assertEquals(photo, wireJson.decodeFromString(read("/v1/photos/${photo.id}").bodyAsText()))
    assertEquals(HttpStatusCode.NotFound, read("/v1/photos/${UUID.randomUUID()}").status)
  }

  @Test
  fun aDeletedPhotoStaysDeleted() = api {
    send(photo)
    send(photo.copy(jpeg = null, deletedAtMs = 9))
    // An answer that got lost makes a phone send again.
    send(photo)
    assertEquals(photo.copy(jpeg = null, deletedAtMs = 9), photos().single())
    assertEquals(null, wireJson.decodeFromString<WirePhoto>(read("/v1/photos/${photo.id}").bodyAsText()).jpeg)
  }

  @Test
  fun photosGoWithTheirRecording() = api {
    send(run)
    send(photo)
    send(run.copy(deletedAtMs = 20_000, updatedAtMs = 20_000))
    assertEquals(20_000, photos().single().deletedAtMs)
  }

  @Test
  fun onlyAPhotoIsTakenAsOne() = api {
    val text = Base64.getEncoder().encodeToString("<html>".encodeToByteArray())
    for (bad in listOf(photo.copy(jpeg = null), photo.copy(jpeg = "%"), photo.copy(jpeg = text), photo.copy(recordingId = "1"))) {
      assertEquals(HttpStatusCode.BadRequest, send(bad).status)
    }
    assertEquals(HttpStatusCode.BadRequest, send(photo, path = "${UUID.randomUUID()}").status)
    assertEquals(HttpStatusCode.Unauthorized, send(photo, token = "x").status)
    assertEquals(HttpStatusCode.Unauthorized, read("/v1/photos", "x").status)
    assertEquals(HttpStatusCode.Unauthorized, read("/v1/photos/${photo.id}", "x").status)
    assertEquals(0, photos().size)
  }

  private suspend fun HttpClient.send(photo: WirePhoto, token: String? = TOKEN, path: String = photo.id) =
    put("/v1/photos/$path") {
      if (token != null) header(HttpHeaders.Authorization, "Bearer $token")
      setBody(gzip(wireJson.encodeToString(photo)))
    }

  private suspend fun HttpClient.photos(): List<WirePhoto> =
    wireJson.decodeFromString(read("/v1/photos").bodyAsText())

  private fun api(source: DataSource = database, test: suspend HttpClient.() -> Unit) = testApplication {
    application { lopa(Recordings(source), Items(source), Photos(source), TOKEN) }
    client.test()
  }

  private suspend fun HttpClient.send(recording: WireRecording, token: String? = TOKEN) =
    put(recording.id, gzip(wireJson.encodeToString(recording)), token)

  private suspend fun HttpClient.send(
    item: WireItem,
    token: String? = TOKEN,
    path: String = "${item.kind}/${item.id}",
  ): HttpResponse =
    put("/v1/items/$path") {
      if (token != null) header(HttpHeaders.Authorization, "Bearer $token")
      setBody(gzip(wireJson.encodeToString(item)))
    }

  private suspend fun HttpClient.items(): List<WireItem> =
    wireJson.decodeFromString(read("/v1/items").bodyAsText())

  private suspend fun HttpClient.put(id: String, body: ByteArray, token: String? = TOKEN): HttpResponse =
    put("/v1/recordings/$id") {
      if (token != null) header(HttpHeaders.Authorization, "Bearer $token")
      setBody(body)
    }

  private suspend fun HttpClient.read(path: String, token: String? = TOKEN): HttpResponse =
    get(path) { if (token != null) header(HttpHeaders.Authorization, "Bearer $token") }

  private suspend fun HttpClient.recording(id: String): WireRecording {
    val answer = read("/v1/recordings/$id")
    assertEquals("gzip", answer.headers[HttpHeaders.ContentEncoding])
    val text = GZIPInputStream(answer.bodyAsBytes().inputStream()).readAllBytes().decodeToString()
    return wireJson.decodeFromString(text)
  }

  private suspend fun HttpClient.list(since: Long = 0): List<WireRecording> =
    wireJson.decodeFromString(read("/v1/recordings?since=$since").bodyAsText())

  private fun gzip(text: String): ByteArray =
    ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(text.encodeToByteArray()) } }.toByteArray()

  companion object {
    private const val TOKEN = "k3Qv9xY2mZ7pL1sD8fG4hJ6wR0tB5nC-aE_uI3oP7qX"
    private lateinit var postgres: EmbeddedPostgres
    private lateinit var database: DataSource

    @BeforeClass
    @JvmStatic
    fun start() {
      postgres = EmbeddedPostgres.start()
      database = postgres.postgresDatabase
      migrate(database)
    }

    @AfterClass @JvmStatic fun stop() = postgres.close()
  }
}
