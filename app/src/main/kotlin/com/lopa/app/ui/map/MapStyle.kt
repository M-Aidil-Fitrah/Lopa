package com.lopa.app.ui.map

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.lopa.app.R
import com.lopa.app.ui.theme.Palette
import org.maplibre.android.MapLibre
import org.maplibre.android.maps.Style

/** The map in the colours of the app. The map data comes from OpenFreeMap. */
internal object MapStyle {
  private val made = mutableMapOf<Boolean, String>()

  /** Also prepares the map library, which must happen before the first map. */
  fun load(context: Context, light: Boolean = Palette.isLight): Style.Builder {
    MapLibre.getInstance(context.applicationContext)
    val text =
      made.getOrPut(light) {
        val dark = context.assets.open("map_style.json").bufferedReader().use { it.readText() }
        if (light) lightMap(dark) else dark
      }
    return Style.Builder().fromJson(text)
  }
}

/** The same map by day. */
internal fun lightMap(dark: String): String =
  MAP_COLOR.replace(dark) { MAP_COLORS.getValue(it.value) }

private val MAP_COLOR = Regex("#[0-9a-f]{6}")

/** The colours of the dark map, and what they are in the light. */
internal val MAP_COLORS =
  mapOf(
    // Land, woods, parks, cemeteries, pitches, sand, water and airfields.
    "#232127" to "#efe9e5",
    "#27362d" to "#d3e2cd",
    "#29312d" to "#dce3d6",
    "#31463a" to "#bfd9b9",
    "#3a352f" to "#f1e4c9",
    "#2b4656" to "#b3d6e8",
    "#2a272d" to "#e6dedb",
    // Buildings and railways.
    "#2f2c34" to "#e2d9d5",
    "#3b3640" to "#cfc3c0",
    // Small roads up to motorways.
    "#37333c" to "#f7f3f1",
    "#433e49" to "#fffffe",
    "#4b4551" to "#fffdfb",
    "#524b58" to "#fff6ea",
    "#685c63" to "#ffe2c2",
    // Names.
    "#8fb4c7" to "#2c6a8a",
    "#8fb09a" to "#3f6b48",
    "#a89ca2" to "#75605e",
    "#c9bdc0" to "#5e4b4a",
  )

/** Whose map this is. The licence of the map data asks for it on every map. */
@Composable
fun MapCredit(modifier: Modifier = Modifier) {
  Text(
    stringResource(R.string.map_credit),
    modifier,
    color = Palette.textSecond,
    style = MaterialTheme.typography.labelSmall,
  )
}
