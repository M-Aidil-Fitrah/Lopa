package com.lopa.app.route

import com.lopa.app.data.inMemoryDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteStoreTest {
  private val phone = inMemoryDatabase()
  private var changes = 0
  private val routes = RouteStore(phone.items(), now = { 5 }, onChange = { changes++ })

  @After fun close() = phone.close()

  private val a = at(0, 0, 0)
  private val b = at(0, 1_000, 0)
  private val c = at(0, 1_000, 500)
  private val plan =
    RoutePlan(listOf(a, b, c), loop = true)
      .with(Leg(a, b), listOf(a, at(0, 500, 300), b))
      .with(Leg(b, c), null)
      .with(Leg(c, a), listOf(c, at(0, 0, 500), a))

  @Test
  fun aSavedRouteComesBackWithItsRoads() = runBlocking {
    val id = routes.save(null, "Taman", plan)
    val saved = routes.all.first().single()
    assertEquals(id, saved.id)
    assertEquals("Taman", saved.name)
    assertEquals(3, saved.plan.stops.size)
    assertTrue(saved.plan.loop && saved.plan.onRoads && saved.plan.isPartlyStraight)
    assertEquals(emptyList<Leg>(), saved.plan.unknown)
    assertEquals(plan.distanceM, saved.plan.distanceM, 5.0)
    assertEquals(plan.route.size, saved.plan.route.size)
    assertEquals(1, changes)
  }

  @Test
  fun savingAgainKeepsOneRoute() = runBlocking {
    val id = routes.save(null, "Taman", plan)
    routes.save(id, "Taman kota", plan.undo())
    assertEquals(listOf("Taman kota"), routes.all.first().map { it.name })
  }

  @Test
  fun aDeletedRouteIsGone() = runBlocking {
    val id = routes.save(null, "Taman", plan)
    routes.delete(id)
    assertEquals(emptyList<SavedRoute>(), routes.all.first())
    assertNull(phone.items().find("route", id)!!.body)
  }

  @Test
  fun whatCannotBeReadIsLeftOut() = runBlocking {
    phone.items().write("route", "lama", "{\"lain\":1}", 1)
    phone.items().write("route", "rusak", "bukan json", 1)
    assertEquals(emptyList<SavedRoute>(), routes.all.first())
  }
}
