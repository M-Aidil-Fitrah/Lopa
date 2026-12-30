package com.lopa.app.ui.parts

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette

/** A label with a figure under it, and a small unit next to that. */
@Composable
fun Figure(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
  unit: String? = null,
  style: TextStyle = Numbers.medium,
  color: Color = Palette.text,
  quiet: Color = Palette.textSecond,
) {
  Column(modifier.semantics(mergeDescendants = true) {}) {
    Text(label, color = quiet, maxLines = 1, style = MaterialTheme.typography.bodyMedium)
    Row {
      Text(value, Modifier.alignByBaseline(), color = color, maxLines = 1, style = style)
      if (unit != null) {
        Text(
          unit,
          Modifier.alignByBaseline().padding(start = 3.dp),
          color = quiet,
          maxLines = 1,
          style = MaterialTheme.typography.bodyMedium,
        )
      }
    }
  }
}

class FigureText(val label: String, val value: String, val unit: String? = null)

/** Figures in equal columns. A long one, such as a time over an hour, gets the room it needs. */
@Composable
fun FigureRow(
  figures: List<FigureText>,
  modifier: Modifier = Modifier,
  color: Color = Palette.text,
  quiet: Color = Palette.textSecond,
) {
  val measurer = rememberTextMeasurer()
  val units = MaterialTheme.typography.bodyMedium
  BoxWithConstraints(modifier.fillMaxWidth()) {
    val room = constraints.maxWidth.toFloat()
    val wide =
      remember(figures.map { it.value }, room) {
        figures.map {
          val unit = it.unit?.let { unit -> measurer.measure(unit, units).size.width } ?: 0
          measurer.measure(it.value, Numbers.medium).size.width + unit + room * .05f
        }
      }
    val even = wide.all { it <= room / figures.size }
    val shrink = (room / wide.sum()).coerceAtMost(1f)
    val style = Numbers.medium.copy(fontSize = Numbers.medium.fontSize * shrink)
    Row {
      figures.forEachIndexed { i, figure ->
        Figure(
          figure.label,
          figure.value,
          Modifier.weight(if (even) 1f else wide[i]),
          figure.unit,
          style,
          color,
          quiet,
        )
      }
    }
  }
}

/**
 * One figure as big as its space allows, readable at a glance while running. The digits stand on
 * the bottom edge and are never taller than the space or [biggest]. The text size setting does not
 * change them, because they already fill the screen.
 */
@Composable
fun HugeFigure(
  value: String,
  modifier: Modifier = Modifier,
  color: Color = Palette.text,
  biggest: Dp = 228.dp,
  centred: Boolean = false,
) {
  val measurer = rememberTextMeasurer()
  Spacer(
    modifier
      .fillMaxWidth()
      .semantics { text = AnnotatedString(value) }
      .drawWithCache {
        fun digits(size: Dp) =
          measurer.measure(
            value,
            Numbers.huge.copy(
              fontSize = size.toSp(),
              lineHeight = TextUnit.Unspecified,
              letterSpacing = (-.02).em,
            ),
            softWrap = false,
            maxLines = 1,
          )
        val sample = digits(100.dp)
        val byWidth = 100.dp * (size.width / sample.size.width)
        val byHeight = size.height.toDp() / DIGIT_HEIGHT
        val layout = digits(minOf(biggest, byWidth, byHeight))
        val x = if (centred) (size.width - layout.size.width) / 2 else 0f
        onDrawBehind { drawText(layout, color, Offset(x, size.height - layout.firstBaseline)) }
      }
  )
}

/** How tall a digit is compared with the size of its font. */
private const val DIGIT_HEIGHT = .715f
