package com.lopa.app.ui.record

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.parts.BigButton
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.parts.TextLink
import com.lopa.app.ui.parts.glass
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Palette

/** Says why Lopa needs the location, before Android asks. */
@Composable
internal fun PermissionScreen(
  onlyApproximate: Boolean,
  onAllow: () -> Unit = {},
  onLater: () -> Unit = {},
) {
  Column(Modifier.fillMaxSize().background(Palette.ground)) {
    Box(
      Modifier.fillMaxWidth().weight(1f).drawBehind {
        drawRect(Palette.mapLand)
        val street = Palette.mapRoad
        for (i in -1..5) {
          val y = size.height * i / 4
          drawLine(street, Offset(0f, y), Offset(size.width, y + size.width * .24f), 7.dp.toPx())
          val x = size.width * i / 4
          drawLine(street, Offset(x + size.height * .16f, 0f), Offset(x, size.height), 5.dp.toPx())
        }
        // The ground Kilo stands on, with a ripple around it like a position on a map.
        val middle = Offset(size.width / 2, size.height - 40.dp.toPx())
        for (ring in 3 downTo 1) {
          val wide = 200.dp.toPx() + ring * 56.dp.toPx()
          drawOval(
            Palette.amber.copy(alpha = .5f - ring * .12f),
            middle - Offset(wide / 2, wide * .15f),
            Size(wide, wide * .3f),
            style = Stroke(2.dp.toPx()),
          )
        }
        val wide = 200.dp.toPx()
        drawOval(Palette.run, middle - Offset(wide / 2, wide * .15f), Size(wide, wide * .3f))
      },
      Alignment.BottomCenter,
    ) {
      Kilo(KiloPose.STANDING, Modifier.padding(bottom = 36.dp).size(264.dp))
    }
    Column(
      Modifier.navigationBarsPadding()
        .padding(start = 20.dp, end = 20.dp, bottom = 16.dp)
        .glass(null, 32.dp)
        .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
      Arrangement.spacedBy(16.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          stringResource(R.string.location_title),
          color = Palette.text,
          style = MaterialTheme.typography.headlineMedium,
        )
        Text(
          stringResource(
            if (onlyApproximate) R.string.need_precise_location else R.string.need_location
          ),
          color = Palette.textSecond,
          style = MaterialTheme.typography.bodyLarge,
        )
      }
      Reason(R.drawable.ic_gps, stringResource(R.string.location_only_recording))
      Reason(R.drawable.ic_lock, stringResource(R.string.location_screen_off))
      Reason(R.drawable.ic_download, stringResource(R.string.location_private))
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        BigButton(stringResource(R.string.allow_location), onAllow)
        TextLink(stringResource(R.string.later), onLater, Modifier.fillMaxWidth())
      }
    }
  }
}

@Composable
private fun Reason(@DrawableRes icon: Int, text: String) {
  Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
    LopaIcon(icon, 20.dp, Palette.accent)
    Text(text, color = Palette.text, style = MaterialTheme.typography.titleMedium)
  }
}

@Preview(name = "izin", widthDp = 412, heightDp = 915)
@Composable
private fun PermissionPreview() = LopaTheme { PermissionScreen(onlyApproximate = false) }
