package com.lopa.app.sync

import com.lopa.wire.WireItem
import com.lopa.wire.WireRecording
import com.lopa.wire.wireJson
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class HttpSyncServerTest {

  private val web = MockWebServer()
  private val server by lazy { HttpSyncServer(web.url("/").toString().trimEnd('/'), "token-1", timeoutMs = 700) }
  private val run =
    WireRecording("id-1", "RUN", 1, 2, 3.5, 4, 5, 6, 7, updatedAtMs = 8, name = "Lari pagi 🦌")

  @After fun close() = web.shutdown()

  @Test
  fun aRecordingIsSentPackedWithTheToken() = runBlocking {
    web.enqueue(MockResponse().setResponseCode(204))
    assertEquals(Sent.SAVED, server.send(run))
    val request = web.takeRequest()
    assertEquals("PUT /v1/recordings/id-1 HTTP/1.1", request.requestLine)
    assertEquals("Bearer token-1", request.getHeader("Authorization"))
    val text = GZIPInputStream(request.body.inputStream()).readBytes().decodeToString()
    assertEquals(run, wireJson.decodeFromString<WireRecording>(text))
  }

  @Test
  fun everyAnswerHasItsMeaning() = runBlocking {
    web.enqueue(MockResponse().setResponseCode(409))
    assertEquals(Sent.OLDER_THAN_SERVER, server.send(run))
    web.enqueue(MockResponse().setResponseCode(400))
    assertEquals(Sent.REFUSED, server.send(run))
    web.enqueue(MockResponse().setResponseCode(413))
    assertEquals(Sent.REFUSED, server.send(run))
    assertProblem(SyncProblem.WRONG_TOKEN, MockResponse().setResponseCode(401))
    assertProblem(SyncProblem.SERVER_TROUBLE, MockResponse().setResponseCode(429))
    assertProblem(SyncProblem.SERVER_TROUBLE, MockResponse().setResponseCode(503))
    // Another site answers at this address, or a proxy points somewhere else.
    assertProblem(SyncProblem.NOT_LOPA, MockResponse().setResponseCode(404))
    assertProblem(SyncProblem.NOT_LOPA, MockResponse().setResponseCode(302).setHeader("Location", "/login"))
    assertProblem(SyncProblem.UNREACHABLE, MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
  }

  @Test
  fun aServerThatIsGoneIsUnreachable() = runBlocking {
    val gone = server.also { web.shutdown() }
    assertEquals(SyncProblem.UNREACHABLE, problemOf { gone.summaries() })
  }

  @Test
  fun summariesAndOneRecordingAreRead() = runBlocking {
    web.enqueue(MockResponse().setBody(wireJson.encodeToString(listOf(run))))
    assertEquals(listOf(run), server.summaries())
    assertEquals("/v1/recordings", web.takeRequest().path)

    val packed = ByteArrayOutputStream().also { out ->
      GZIPOutputStream(out).use { it.write(wireJson.encodeToString(run).encodeToByteArray()) }
    }
    web.enqueue(MockResponse().setHeader("Content-Encoding", "gzip").setBody(Buffer().write(packed.toByteArray())))
    assertEquals(run, server.recording("id-1"))
    web.enqueue(MockResponse().setResponseCode(404))
    assertNull(server.recording("id-1"))
  }

  @Test
  fun itemsAreSentAndRead() = runBlocking {
    val goal = WireItem("time-goal", "FIVE_KM", updatedAtMs = 3, body = "{}")
    web.enqueue(MockResponse().setResponseCode(204))
    assertEquals(Sent.SAVED, server.send(goal))
    val request = web.takeRequest()
    assertEquals("PUT /v1/items/time-goal/FIVE_KM HTTP/1.1", request.requestLine)
    val text = GZIPInputStream(request.body.inputStream()).readBytes().decodeToString()
    assertEquals(goal, wireJson.decodeFromString<WireItem>(text))
    web.enqueue(MockResponse().setBody(wireJson.encodeToString(listOf(goal, goal.copy(body = null)))))
    assertEquals(listOf(goal, goal.copy(body = null)), server.items())
    assertEquals("Bearer token-1", web.takeRequest().getHeader("Authorization"))
  }

  @Test
  fun aPageThatIsNotOursIsNotRead() = runBlocking {
    web.enqueue(MockResponse().setBody("<html>Welcome</html>"))
    assertEquals(SyncProblem.NOT_LOPA, problemOf { server.summaries() })
  }

  private suspend fun assertProblem(problem: SyncProblem, answer: MockResponse) {
    web.enqueue(answer)
    assertEquals(problem, problemOf { server.send(run) })
  }

  private suspend fun problemOf(block: suspend () -> Unit): SyncProblem? {
    try {
      block()
    } catch (failure: SyncException) {
      return failure.problem
    }
    fail("Nothing went wrong")
    return null
  }
}
