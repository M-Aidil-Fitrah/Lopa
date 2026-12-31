package com.lopa.app.ui.share

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import com.lopa.app.data.ActivityType
import com.lopa.app.route.Padding
import com.lopa.app.route.RoutePoint
import com.lopa.app.route.frameOf
import com.lopa.app.share.ShareChoice
import com.lopa.app.share.Shown
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.kilo.drawKilo
import com.lopa.app.ui.kilo.drawMarker
import com.lopa.app.ui.map.routeLines
import com.lopa.app.ui.theme.DarkColors
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.barlow
import com.lopa.app.ui.theme.color
import kotlin.math.roundToInt

/** Everything a card may need, ready to be drawn. */
class ShareContent(
  val activity: ActivityType,
  val words: ShareWords,
  /** Without what stays private. */
  val route: List<RoutePoint>,
)

/** The figures as text, and what stands next to them. */
data class ShareWords(
  val figures: Map<Shown, String>,
  val labels: Map<Shown, String>,
  val km: String,
  /** What follows when the figure leads a sentence, like "per km" after a pace. */
  val leads: Map<Shown, String>,
  /** How the other figures go on, like "sejauh 8,02 km". */
  val rest: Map<Shown, String>,
  val mapCredit: String,
)

sealed interface ShareCard {
  data object Figures : ShareCard

  data object Route : ShareCard

  /** [map] is null while it loads, and without internet. */
  class OnMap(val map: ImageBitmap?) : ShareCard

  class OnPhoto(val photo: ImageBitmap?) : ShareCard
}

/** The size of every picture that leaves the phone, which is the one of a story. */
internal const val PICTURE_WIDTH = 1080
internal const val PICTURE_HEIGHT = 1920

/** The map of [route] under a card of that size. */
internal fun shareFrame(route: List<RoutePoint>) =
  frameOf(route, FRAME_WIDTH, FRAME_HEIGHT, Padding(top = 84f, side = 48f, bottom = 236f))

private const val FRAME_WIDTH = 360f
private const val FRAME_HEIGHT = 640f

/** The same on the screen and in the picture, whatever the size. */
internal fun DrawScope.drawShareCard(
  card: ShareCard,
  content: ShareContent,
  choice: ShareChoice,
  text: TextMeasurer,
) {
  when (card) {
    ShareCard.Figures -> drawFigures(content, choice, text)
    ShareCard.Route -> drawRoute(content, choice, text)
    is ShareCard.OnMap -> {
      drawRect(DarkColors.mapLand)
      card.map?.let { drawCropped(it) }
      val frame = shareFrame(content.route)
      val lines = routeLines(content.route, frame, size.width, size.height, content.activity, DarkColors)
      lines.forEach { it.draw(this, size.width * 9f / FRAME_WIDTH) }
      if (Shown.KILO in choice) {
        val end = content.route.last().let { frame.place(it.lat, it.lon) }
        val scale = size.width / frame.width
        val side = 46 * scale
        translate(end.x * scale - side / 2, end.y * scale - side / 2) {
          drawMarker(side, content.activity.color)
        }
      }
      drawOnPicture(content, choice, text, fromX = 213f)
      if (card.map != null) {
        val s = size.width / 231
        val credit = text.line(this, content.words.mapCredit, small(6.6f * s), DarkColors.textSecond)
        drawText(credit, topLeft = Offset(18 * s, 396 * s))
      }
    }
    is ShareCard.OnPhoto -> {
      drawRect(DarkColors.surface)
      card.photo?.let { drawCropped(it) }
      val kilo = Shown.KILO in choice
      drawOnPicture(content, choice, text, fromX = if (kilo) 160f else 213f)
      val s = size.width / 231
      if (kilo) drawKilo(KiloPose.RUNNING, Offset(162 * s, 326 * s), 66 * s)
    }
  }
}

/** One large figure, and the others in a sentence under it. */
private fun DrawScope.drawFigures(content: ShareContent, choice: ShareChoice, text: TextMeasurer) {
  val s = size.width / 231
  val words = content.words
  drawRect(content.activity.color)
  val bend = lerp(content.activity.color, Palette.onBright, .16f)
  repeat(6) {
    drawCircle(bend, (219 - it * 20) * s, Offset(115.5f * s, 546 * s), style = Stroke(10 * s))
  }
  drawText(text.line(this, NAME, brand(18 * s), Palette.onBright), topLeft = Offset(18 * s, 20 * s))
  val (lead, others) = choice.ranked(Shown.PACE, Shown.DISTANCE, Shown.TIME)
  val figure = text.fitting(this, words.figures.getValue(lead), 128 * s, 199 * s, Palette.onBright)
  drawText(figure, topLeft = Offset(15 * s, 146 * s - figure.lastBaseline))
  val sentence =
    listOfNotNull(words.leads[lead]).plus(others.mapNotNull { words.rest[it] }).joinToString(" ")
  val said =
    text.measure(
      sentence,
      style = TextStyle(Palette.onBright, (12 * s).toSp(), FontWeight.SemiBold, fontFamily = barlow),
      constraints = Constraints(maxWidth = (195 * s).toInt()),
      density = this,
    )
  drawText(said, topLeft = Offset(18 * s, 157 * s))
  if (Shown.KILO in choice) drawKilo(KiloPose.RUNNING, Offset(48 * s, 196 * s), 134 * s)
}

/** Only the way, over a track. */
private fun DrawScope.drawRoute(content: ShareContent, choice: ShareChoice, text: TextMeasurer) {
  val s = size.width / 272
  drawRect(DarkColors.ground)
  val middle = Offset(136 * s, 670 * s)
  listOf(DarkColors.red, Palette.run, DarkColors.amber, Palette.cream, Palette.walk).forEachIndexed { i, it ->
    drawCircle(it, (257.5f - i * 24) * s, middle, style = Stroke(21 * s))
  }
  drawText(text.line(this, NAME, brand(21 * s), DarkColors.text), topLeft = Offset(21 * s, 18 * s))
  if (content.route.isNotEmpty()) {
    val width = 172f
    val height = 196f
    // A larger frame, because a frame never comes closer than a few streets.
    val frame = frameOf(content.route, width * 3, height * 3, Padding(top = 12f, side = 12f, bottom = 12f))
    translate(50 * s, 42 * s) {
      routeLines(content.route, frame, width * s, height * s, content.activity, DarkColors).forEach {
        it.draw(this, 7 * s)
      }
    }
  }
  val kilo = Shown.KILO in choice
  drawSummary(content, choice, text, s, 21f, if (kilo) 174f else 251f, figureBase = 319f, labelTop = 326f, smallBase = 370f)
  if (kilo) drawKilo(KiloPose.RUNNING, Offset(166 * s, 331 * s), 98 * s)
}

/** The figures over a picture that fills the card. The small ones end before [fromX]. */
private fun DrawScope.drawOnPicture(
  content: ShareContent,
  choice: ShareChoice,
  text: TextMeasurer,
  fromX: Float,
) {
  val s = size.width / 231
  drawRect(
    Brush.verticalGradient(
      0f to Palette.deep.copy(alpha = .55f),
      .16f to Color.Transparent,
      .5f to Color.Transparent,
      .86f to Palette.deep.copy(alpha = .92f),
      1f to Palette.deep.copy(alpha = .92f),
    )
  )
  drawText(text.line(this, NAME, brand(18 * s), DarkColors.text), topLeft = Offset(18 * s, 20 * s))
  drawSummary(content, choice, text, s, 18f, fromX, figureBase = 340f, labelTop = 346f, smallBase = 387f)
}

/** The distance with the other figures under it. Places are in steps of [s]. */
private fun DrawScope.drawSummary(
  content: ShareContent,
  choice: ShareChoice,
  text: TextMeasurer,
  s: Float,
  left: Float,
  right: Float,
  figureBase: Float,
  labelTop: Float,
  smallBase: Float,
) {
  val words = content.words
  val (lead, others) = choice.ranked(Shown.DISTANCE, Shown.TIME, Shown.PACE)
  val size = if (left > 20) 90 else 76
  val figure = text.fitting(this, words.figures.getValue(lead), size * s, 170 * s, DarkColors.text)
  drawText(figure, topLeft = Offset((left - 2) * s, figureBase * s - figure.lastBaseline))
  val unit = if (lead == Shown.DISTANCE) words.km else words.labels.getValue(lead)
  val km = text.line(this, unit, small(size * .235f * s, FontWeight.SemiBold), DarkColors.textSecond)
  drawText(km, topLeft = Offset((left + 2) * s + figure.size.width, figureBase * s - km.lastBaseline))
  // Long figures become smaller together, so they never run into Kilo.
  fun values(pixels: Float) =
    others.map { text.line(this, words.figures.getValue(it), brand(pixels), DarkColors.text) }
  val gaps = GAP * (others.size - 1).coerceAtLeast(0)
  val wide = values(31 * s).sumOf { it.size.width }
  val room = (right - left - gaps) * s
  var x = left * s
  values(31 * s * minOf(1f, room / wide.coerceAtLeast(1))).forEachIndexed { i, value ->
    val label = text.line(this, words.labels.getValue(others[i]), small(10.5f * s), DarkColors.textSecond)
    drawText(label, topLeft = Offset(x, labelTop * s))
    drawText(value, topLeft = Offset(x - s, smallBase * s - value.lastBaseline))
    x += maxOf(label.size.width, value.size.width) + GAP * s
  }
}

/** Between two small figures. */
private const val GAP = 18f

private const val NAME = "Lopa"

/** Fills the card without changing the shape of [picture]. */
private fun DrawScope.drawCropped(picture: ImageBitmap) {
  val scale = maxOf(size.width / picture.width, size.height / picture.height)
  val width = (size.width / scale).roundToInt().coerceAtMost(picture.width)
  val height = (size.height / scale).roundToInt().coerceAtMost(picture.height)
  drawImage(
    picture,
    IntOffset((picture.width - width) / 2, (picture.height - height) / 2),
    IntSize(width, height),
    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
    filterQuality = FilterQuality.High,
  )
}

internal fun brand(pixels: Float) = Look(pixels, Numbers.brand)

internal fun small(pixels: Float, weight: FontWeight = FontWeight.Medium) =
  Look(pixels, TextStyle(fontWeight = weight, fontFamily = barlow))

/** A style whose size is in pixels, so a card looks the same whatever the phone is set to. */
internal class Look(val pixels: Float, val style: TextStyle)

internal fun TextMeasurer.line(on: DrawScope, words: String, look: Look, color: Color): TextLayoutResult =
  measure(
    words,
    with(on) {
      look.style.copy(
        color = color,
        fontSize = look.pixels.toSp(),
        lineHeight = TextUnit.Unspecified,
        letterSpacing = TextUnit.Unspecified,
      )
    },
    maxLines = 1,
    softWrap = false,
    density = on,
  )

/** As large as [pixels], or as fits into [width]. */
internal fun TextMeasurer.fitting(on: DrawScope, words: String, pixels: Float, width: Float, color: Color) =
  line(on, words, brand(pixels), color).let {
    if (it.size.width <= width) it
    else line(on, words, brand(pixels * width / it.size.width), color)
  }

/** The card as a picture for a story. */
internal fun pictureOf(
  context: Context,
  card: ShareCard,
  content: ShareContent,
  choice: ShareChoice,
): Bitmap = pictureOf(context) { drawShareCard(card, content, choice, it) }

/** Anything as a picture, for a story unless it says how large. */
internal fun pictureOf(
  context: Context,
  width: Int = PICTURE_WIDTH,
  height: Int = PICTURE_HEIGHT,
  draw: DrawScope.(TextMeasurer) -> Unit,
): Bitmap {
  val picture = ImageBitmap(width, height)
  val density = Density(1f)
  val text = TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr)
  CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(picture), Size(width.toFloat(), height.toFloat())) {
    draw(text)
  }
  return picture.asAndroidBitmap()
}
