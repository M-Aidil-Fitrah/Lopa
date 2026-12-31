package com.lopa.app.ui.purpose

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.settings.Purpose
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.parts.pressable
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette

@get:StringRes
val Purpose.label
  get() =
    when (this) {
      Purpose.FASTER -> R.string.purpose_faster
      Purpose.WALKING -> R.string.purpose_walking
      Purpose.BOTH -> R.string.purpose_both
    }

/** The first question Lopa asks. The answer decides what the home screen opens with. */
@Composable
fun PurposeRoute(onDone: () -> Unit) {
  val settings = (LocalContext.current.applicationContext as LopaApp).settings
  PurposeScreen {
    settings.choose(it)
    onDone()
  }
}

@Composable
private fun PurposeScreen(onChoose: (Purpose) -> Unit) {
  BoxWithConstraints(
    Modifier.fillMaxSize().background(Palette.ground).statusBarsPadding().navigationBarsPadding()
  ) {
    // Room for Kilo is what the three cards leave.
    val stands = (maxHeight - 520.dp).coerceIn(172.dp, 276.dp)
    Column(
      Modifier.fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 24.dp)
    ) {
      Box(Modifier.fillMaxWidth().height(stands)) {
        Column {
          Text(
            stringResource(R.string.purpose_question),
            Modifier.semantics { heading() },
            color = Palette.text,
            style = MaterialTheme.typography.headlineMedium,
          )
          Text(
            stringResource(R.string.purpose_later),
            color = Palette.textSecond,
            style = MaterialTheme.typography.bodyLarge,
          )
        }
        // Kilo stands on the first card.
        val size = stands * (242f / 276)
        Kilo(
          KiloPose.STANDING,
          Modifier.align(Alignment.BottomEnd).offset(x = 9.dp, y = size * .029f).size(size),
        )
      }
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(Purpose.FASTER, R.string.purpose_faster_text, R.drawable.ic_run, Palette.run, onChoose)
        Card(Purpose.WALKING, R.string.purpose_walking_text, R.drawable.ic_walk, Palette.walk, onChoose)
        Card(Purpose.BOTH, R.string.purpose_both_text, R.drawable.ic_flag, Palette.amber, onChoose)
      }
    }
  }
}

@Composable
private fun Card(
  purpose: Purpose,
  @StringRes text: Int,
  @DrawableRes icon: Int,
  color: Color,
  onChoose: (Purpose) -> Unit,
) {
  Row(
    Modifier.fillMaxWidth()
      .pressable(onClick = { onChoose(purpose) }, shape = RoundedCornerShape(28.dp))
      .background(color)
      .drawBehind { track(lerp(color, Palette.onBright, .16f)) }
      .heightIn(min = 148.dp)
      .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 20.dp)
  ) {
    Column(Modifier.weight(1f).padding(end = 12.dp), Arrangement.spacedBy(4.dp)) {
      Text(
        stringResource(purpose.label),
        color = Palette.onBright,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(Numbers.small.fontSize, Numbers.medium.fontSize),
        style = Numbers.medium,
      )
      Text(stringResource(text), color = Palette.onBright, style = MaterialTheme.typography.bodyLarge)
    }
    LopaIcon(icon, 24.dp, Palette.onBright)
  }
}

/** The lanes of a track around the lower right corner. */
private fun DrawScope.track(color: Color) {
  val middle = Offset(size.width - 16.dp.toPx(), size.height + 16.dp.toPx())
  listOf(152, 116, 80, 44).forEach {
    drawCircle(color, it.dp.toPx(), middle, style = Stroke(14.dp.toPx()))
  }
}

@Preview(name = "tujuan", widthDp = 412, heightDp = 915)
@Composable
private fun PurposePreview() = LopaTheme { PurposeScreen {} }

@Preview(name = "tujuan kecil", widthDp = 360, heightDp = 640)
@Composable
private fun SmallPurposePreview() = LopaTheme { PurposeScreen {} }
