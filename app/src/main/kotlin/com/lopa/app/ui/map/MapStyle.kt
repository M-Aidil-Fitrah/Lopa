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

/** The dark map in the colours of the app. The map data comes from OpenFreeMap. */
internal object MapStyle {
  private var json: String? = null

  /** Also prepares the map library, which must happen before the first map. */
  fun load(context: Context): Style.Builder {
    MapLibre.getInstance(context.applicationContext)
    val text =
      json ?: context.assets.open("map_style.json").bufferedReader().use { it.readText() }
    json = text
    return Style.Builder().fromJson(text)
  }
}

/** Whose map this is. The licence of the map data asks for it on every map. */
@Composable
fun MapCredit(modifier: Modifier = Modifier) {
  Text(
    stringResource(R.string.map_credit),
    modifier,
    color = Palette.textSecond,
    maxLines = 1,
    style = MaterialTheme.typography.labelSmall,
  )
}
