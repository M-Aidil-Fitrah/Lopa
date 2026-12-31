package com.lopa.app.route

import com.lopa.app.data.ItemDao
import com.lopa.wire.wireJson
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/** A route that was drawn before it was run. */
data class SavedRoute(val id: String, val name: String, val plan: RoutePlan)

/** The routes someone drew and kept. */
class RouteStore(
  private val items: ItemDao,
  private val now: () -> Long = System::currentTimeMillis,
  private val onChange: () -> Unit = {},
) {
  /** The one that was changed last comes first. */
  val all: Flow<List<SavedRoute>> =
    items.ofKind(KIND).map { all -> all.mapNotNull { read(it.id, it.body) } }

  /** Saves over the route [id], or as a new one when it is null. Gives the id back. */
  suspend fun save(id: String?, name: String, plan: RoutePlan): String {
    val key = id ?: UUID.randomUUID().toString()
    items.write(KIND, key, plan.toJson(name), now())
    onChange()
    return key
  }

  suspend fun delete(id: String) {
    items.write(KIND, id, null, now())
    onChange()
  }

  private fun read(id: String, body: String?): SavedRoute? {
    val route = body?.let(::bodyOf) ?: return null
    return SavedRoute(id, route.name, route.plan()).takeIf { it.plan.stops.size > 1 }
  }

  private companion object {
    const val KIND = "route"
  }
}

/** [ways] has the road of every leg, empty for a straight one. */
@Serializable
private class RouteBody(
  val name: String,
  val stops: String,
  val onRoads: Boolean,
  val loop: Boolean,
  val ways: List<String>,
) {
  fun plan(): RoutePlan {
    val plan = RoutePlan(routeOf(stops), onRoads, loop)
    val known = plan.legs.zip(ways) { leg, way -> leg to routeOf(way).ifEmpty { null } }
    return plan.copy(ways = known.toMap())
  }
}

private fun bodyOf(json: String): RouteBody? =
  try {
    wireJson.decodeFromString<RouteBody>(json)
  } catch (_: SerializationException) {
    null
  }

internal fun RoutePlan.toJson(name: String = ""): String {
  val roads = if (onRoads) legs.map { ways[it]?.toText().orEmpty() } else emptyList()
  return wireJson.encodeToString(RouteBody(name, stops.toText(), onRoads, loop, roads))
}

/** Reads what [toJson] wrote. */
internal fun routePlanOf(json: String): RoutePlan? = bodyOf(json)?.plan()
