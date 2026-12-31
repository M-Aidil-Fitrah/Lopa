package com.lopa.server

import com.lopa.wire.WireItem
import com.lopa.wire.WirePhoto
import com.lopa.wire.WireRecording
import com.lopa.wire.wireJson
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.contentLength
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.put
import io.ktor.server.routing.routing
import io.ktor.utils.io.readBuffer
import java.io.IOException
import java.util.Base64
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray
import kotlinx.serialization.SerializationException
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("lopa")

fun Application.lopa(recordings: Recordings, items: Items, photos: Photos, token: String) {
  val door = Door(token)

  intercept(ApplicationCallPipeline.Monitoring) {
    val start = System.nanoTime()
    proceed()
    val status = call.response.status()?.value
    // Coolify asks for the health every few seconds, which only matters when it is bad.
    if (call.request.path() != "/health" || status != 200) {
      val ms = (System.nanoTime() - start) / 1_000_000
      log.info("{} {} {} {} ms", call.request.httpMethod.value, call.request.path(), status, ms)
    }
  }

  install(StatusPages) {
    exception<Refused> { call, refused -> call.respond(refused.status) }
    exception<TooLarge> { call, _ -> call.respond(HttpStatusCode.PayloadTooLarge) }
    exception<Throwable> { call, failure ->
      // Without the message, which can quote a part of what was sent.
      log.error("{} in {}", failure.javaClass.name, failure.stackTrace.firstOrNull { "lopa" in it.className })
      call.respond(HttpStatusCode.InternalServerError)
    }
  }

  routing {
    get("/health") {
      if (withContext(Dispatchers.IO) { recordings.alive() }) call.respondText("ok")
      else call.respond(HttpStatusCode.ServiceUnavailable)
    }

    get("/v1/recordings") {
      door.check(call)
      val since = call.request.queryParameters["since"] ?: "0"
      val sinceMs = since.toLongOrNull() ?: throw Refused(HttpStatusCode.BadRequest)
      val changed = withContext(Dispatchers.IO) { recordings.changedSince(sinceMs) }
      call.respondText(wireJson.encodeToString(changed), ContentType.Application.Json)
    }

    get("/v1/recordings/{id}") {
      door.check(call)
      val id = uuidOf(call.parameters["id"]) ?: throw Refused(HttpStatusCode.NotFound)
      val packed =
        withContext(Dispatchers.IO) { recordings.find(id)?.let { gzip(wireJson.encodeToString(it)) } }
          ?: throw Refused(HttpStatusCode.NotFound)
      call.response.header(HttpHeaders.ContentEncoding, "gzip")
      call.respondBytes(packed, ContentType.Application.Json)
    }

    put("/v1/recordings/{id}") {
      door.check(call)
      val recording = call.unpack<WireRecording>()
      if (uuidOf(recording.id) == null || recording.id != call.parameters["id"]) {
        throw Refused(HttpStatusCode.BadRequest)
      }
      val saved = withContext(Dispatchers.IO) { recordings.save(recording) }
      call.respond(if (saved) HttpStatusCode.NoContent else HttpStatusCode.Conflict)
    }

    get("/v1/items") {
      door.check(call)
      val all = withContext(Dispatchers.IO) { items.all() }
      call.respondText(wireJson.encodeToString(all), ContentType.Application.Json)
    }

    get("/v1/photos") {
      door.check(call)
      val all = withContext(Dispatchers.IO) { photos.all() }
      call.respondText(wireJson.encodeToString(all), ContentType.Application.Json)
    }

    get("/v1/photos/{id}") {
      door.check(call)
      val id = uuidOf(call.parameters["id"]) ?: throw Refused(HttpStatusCode.NotFound)
      val photo =
        withContext(Dispatchers.IO) { photos.find(id) } ?: throw Refused(HttpStatusCode.NotFound)
      call.respondText(wireJson.encodeToString(photo), ContentType.Application.Json)
    }

    put("/v1/photos/{id}") {
      door.check(call)
      val photo = call.unpack<WirePhoto>()
      val named = uuidOf(photo.id) != null && uuidOf(photo.recordingId) != null
      val jpeg = if (photo.deletedAtMs == null) jpegOf(photo.jpeg) else null
      if (!named || photo.id != call.parameters["id"] || (jpeg == null && photo.deletedAtMs == null)) {
        throw Refused(HttpStatusCode.BadRequest)
      }
      withContext(Dispatchers.IO) { photos.save(photo, jpeg) }
      call.respond(HttpStatusCode.NoContent)
    }

    put("/v1/items/{kind}/{id}") {
      door.check(call)
      val item = call.unpack<WireItem>()
      if (item.kind != call.parameters["kind"] || item.id != call.parameters["id"] || !item.isNamed()) {
        throw Refused(HttpStatusCode.BadRequest)
      }
      val saved = withContext(Dispatchers.IO) { items.save(item) }
      call.respond(if (saved) HttpStatusCode.NoContent else HttpStatusCode.Conflict)
    }
  }
}

private class Refused(val status: HttpStatusCode) : Exception()

private fun Door.check(call: ApplicationCall) {
  when (knock(call.request.headers[HttpHeaders.Authorization])) {
    Door.Answer.IN -> {}
    Door.Answer.WRONG -> throw Refused(HttpStatusCode.Unauthorized)
    Door.Answer.SLOW_DOWN -> throw Refused(HttpStatusCode.TooManyRequests)
  }
}

private suspend inline fun <reified T> ApplicationCall.unpack(): T {
  if ((request.contentLength() ?: 0) > MOST_BYTES) throw TooLarge()
  val packed = receiveChannel().readBuffer(MOST_BYTES + 1L).readByteArray()
  if (packed.size > MOST_BYTES) throw TooLarge()
  return withContext(Dispatchers.Default) {
    try {
      wireJson.decodeFromString<T>(gunzip(packed, MOST_UNPACKED_BYTES))
    } catch (_: IOException) {
      throw Refused(HttpStatusCode.BadRequest)
    } catch (_: SerializationException) {
      throw Refused(HttpStatusCode.BadRequest)
    }
  }
}

private fun WireItem.isNamed() = NAME.matches(kind) && NAME.matches(id)

private val NAME = Regex("[A-Za-z0-9_-]{1,64}")

/** Null when it is not a JPEG. */
private fun jpegOf(text: String?): ByteArray? =
  try {
    Base64.getDecoder().decode(text.orEmpty()).takeIf {
      it.size > 2 && it[0] == 0xFF.toByte() && it[1] == 0xD8.toByte()
    }
  } catch (_: IllegalArgumentException) {
    null
  }

/** Only the usual way of writing one, because `UUID.fromString` also accepts "1-1-1-1-1". */
private fun uuidOf(text: String?): UUID? =
  try {
    UUID.fromString(text.orEmpty()).takeIf { it.toString() == text }
  } catch (_: IllegalArgumentException) {
    null
  }
