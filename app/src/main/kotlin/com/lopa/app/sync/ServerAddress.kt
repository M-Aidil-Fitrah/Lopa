package com.lopa.app.sync

import java.net.URI
import java.net.URISyntaxException

/**
 * What someone typed as the address of their server, completed and tidied. Null when it cannot be
 * one, or would send routes in the open.
 */
fun serverAddress(typed: String): String? {
  val text = typed.trim().trimEnd('/')
  val full = if ("://" in text) text else "https://$text"
  val uri =
    try {
      URI(full)
    } catch (_: URISyntaxException) {
      return null
    }
  val host = uri.host?.lowercase() ?: return null
  val plain = uri.userInfo == null && uri.query == null && uri.fragment == null
  if (uri.scheme.lowercase() != "https" || '.' !in host || !plain) return null
  val port = if (uri.port == -1) "" else ":${uri.port}"
  return "https://$host$port${uri.path.orEmpty()}"
}
