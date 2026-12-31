package com.lopa.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletteTest {
  @After
  fun darkAgain() {
    Palette.isLight = false
  }

  private fun contrast(a: Color, b: Color): Float {
    val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
    return (light + .05f) / (dark + .05f)
  }

  private fun inBoth(check: (String) -> Unit) =
    listOf(false, true).forEach {
      Palette.isLight = it
      check(if (it) "light" else "dark")
    }

  @Test
  fun wordsAreReadableOnEverySurface() = inBoth { mode ->
    val backs = mapOf("ground" to Palette.ground, "surface" to Palette.surface, "raised" to Palette.raised)
    val inks =
      mapOf(
        "text" to Palette.text,
        "second" to Palette.textSecond,
        "faint" to Palette.textFaint,
        "accent" to Palette.accentText,
      )
    backs.forEach { (back, behind) ->
      inks.forEach { (ink, color) ->
        val contrast = contrast(color, behind)
        // Only large figures are faint on a raised surface.
        val least = if (ink == "faint" && back == "raised") 3f else 4.5f
        assertTrue("$mode $ink on $back is $contrast", contrast >= least)
      }
    }
    assertTrue(contrast(Palette.onStrong, Palette.strong) >= 4.5f)
    assertTrue(contrast(Palette.text, Palette.redDark) >= 4.5f)
  }

  @Test
  fun wordsAreReadableOnTheBrightColors() = inBoth { mode ->
    listOf(Palette.run, Palette.walk, Palette.amber, Palette.red, Palette.cream).forEach {
      val contrast = contrast(Palette.onBright, it)
      assertTrue("$mode $it is $contrast", contrast >= 4.5f)
    }
  }

  @Test
  fun theModeChangesTheGround() {
    Palette.isLight = false
    assertEquals(Color(0xFF1E1C20), Palette.ground)
    Palette.isLight = true
    assertEquals(Color(0xFFF8F4F2), Palette.ground)
    assertEquals(Color(0xFF1E1C20), DarkColors.ground)
  }
}
