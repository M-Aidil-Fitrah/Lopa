package com.lopa.app.route

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TileFilesTest {
  @get:Rule val folder = TemporaryFolder()
  private val server = MockWebServer()
  private var online = true
  private var now = 0L
  private val tile = tile(road("minor", 0 to 0, 100 to 0))
  private val asked = mutableListOf<String>()

  @Before
  fun start() {
    server.dispatcher =
      object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
          val path = request.path!!
          asked += path
          return when {
            !online -> MockResponse().setResponseCode(503)
            path == "/planet" -> MockResponse().setBody("{\"tiles\":[\"${server.url("/v1/")}{z}/{x}/{y}.pbf\"]}")
            path == "/v1/14/3/4.pbf" -> MockResponse().setBody(Buffer().write(tile))
            else -> MockResponse().setResponseCode(404)
          }
        }
      }
    server.start()
  }

  @After fun stop() = server.shutdown()

  private fun files() = TileFiles(folder.root, server.url("/planet").toString(), now = { now })

  @Test
  fun aTileIsFetchedOnceAndThenKept() = runBlocking {
    assertArrayEquals(tile, files().tile(3, 4))
    online = false
    assertArrayEquals(tile, files().tile(3, 4))
    assertEquals(listOf("/planet", "/v1/14/3/4.pbf"), asked)
  }

  @Test
  fun nothingThereIsAnEmptyTile() = runBlocking {
    assertArrayEquals(ByteArray(0), files().tile(9, 9))
  }

  @Test
  fun withoutInternetThereIsNoTile() = runBlocking {
    online = false
    assertNull(files().tile(3, 4))
    online = true
    assertArrayEquals(tile, files().tile(3, 4))
  }

  @Test
  fun anOldTileIsFetchedAgainButStillUsedOffline() = runBlocking {
    files().tile(3, 4)
    now += TimeUnit.DAYS.toMillis(61)
    online = false
    assertArrayEquals(tile, files().tile(3, 4))
    online = true
    asked.clear()
    files().tile(3, 4)
    assertEquals(listOf("/planet", "/v1/14/3/4.pbf"), asked)
  }

  @Test
  fun theOldestTilesMakeRoom() = runBlocking {
    val files = TileFiles(folder.root, server.url("/planet").toString(), now = { now }, mostBytes = tile.size * 2L)
    listOf("1-1", "1-2").forEach { folder.newFile("$it.pbf").apply { writeBytes(tile); setLastModified(1_000) } }
    now = 5_000
    files.tile(3, 4)
    assertEquals(2, folder.root.listFiles()!!.size)
    assertArrayEquals(tile, folder.root.resolve("3-4.pbf").readBytes())
  }
}
