package com.lopa.app.ui.map

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapStyleTest {
  private val dark = File("src/main/assets/map_style.json").readText()
  private val color = Regex("#[0-9a-f]{6}")

  @Test
  fun everyColorHasALightOne() {
    val light = lightMap(dark)
    val before = color.findAll(dark).map { it.value }.toList()
    val after = color.findAll(light).map { it.value }.toList()
    assertEquals(before.size, after.size)
    assertTrue(before.toSet().none { it !in MAP_COLORS })
    assertTrue(after.all { it in MAP_COLORS.values })
  }

  @Test
  fun onlyTheColorsAreDifferent() {
    val light = lightMap(dark)
    assertEquals(color.replace(dark, ""), color.replace(light, ""))
    assertFalse(light == dark)
  }
}
