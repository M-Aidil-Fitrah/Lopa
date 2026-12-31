package com.lopa.app.ui.progress

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.format.formatCount
import com.lopa.app.format.formatMonth
import com.lopa.app.format.formatWholeKm
import com.lopa.app.progress.Recap
import com.lopa.app.progress.recapOf
import com.lopa.app.progress.yearsOf
import com.lopa.app.share.share
import com.lopa.app.share.shareTarget
import com.lopa.app.ui.Arriving
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.kilo.drawKilo
import com.lopa.app.ui.motionAllowed
import com.lopa.app.ui.parts.BigButton
import com.lopa.app.ui.parts.pressable
import com.lopa.app.ui.share.brand
import com.lopa.app.ui.share.fitting
import com.lopa.app.ui.share.line
import com.lopa.app.ui.share.pictureOf
import com.lopa.app.ui.share.small
import com.lopa.app.ui.theme.DarkStatusBarInk
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun RecapRoute(onClose: () -> Unit) {
  val context = LocalContext.current
  val app = context.applicationContext as LopaApp
  val scope = rememberCoroutineScope()
  val recordings by remember { app.store.finished() }.collectAsStateWithLifecycle(null)
  val zone = ZoneId.systemDefault()
  val years = remember(recordings) { recordings?.let { yearsOf(it, zone) } } ?: return
  var picked by rememberSaveable { mutableStateOf<Int?>(null) }
  val year = picked ?: years.lastOrNull() ?: LocalDate.now().year
  val recap = remember(recordings, year) { recapOf(recordings.orEmpty(), year, zone) }
  val words = wordsOf(recap)
  var busy by remember { mutableStateOf(false) }
  RecapScreen(
    recap,
    words,
    LocalDate.now(),
    before = years.lastOrNull { it < year },
    after = years.firstOrNull { it > year },
    onYear = { picked = it },
    onShare = {
      if (!busy) {
        busy = true
        scope.launch {
          val picture = withContext(Dispatchers.Default) { pictureOf(context) { drawRecap(recap, words, it) } }
          if (!context.share(picture, context.shareTarget())) {
            Toast.makeText(context, R.string.share_failed, Toast.LENGTH_LONG).show()
          }
          busy = false
        }
      }
    },
    onClose = onClose,
  )
}

/** Everything the recap says, on the screen and in the picture. */
private class RecapWords(
  val screenTitle: String,
  val pictureTitle: String,
  val distance: String,
  val unit: String,
  val figures: List<Pair<String, String>>,
  /** Null without a best month. */
  val best: String?,
)

@Composable
private fun wordsOf(recap: Recap): RecapWords {
  val run = recap.main == ActivityType.RUN
  val hours = recap.movingMs / 3_600_000
  return RecapWords(
    stringResource(R.string.your_year, recap.year),
    stringResource(R.string.my_year, recap.year),
    formatWholeKm(recap.distanceM),
    stringResource(if (run) R.string.km_run else R.string.km_walked),
    listOfNotNull(
      formatCount(recap.times) to stringResource(if (run) R.string.times_run else R.string.times_walked),
      (if (hours > 0) stringResource(R.string.hours, formatCount(hours.toInt()))
      else stringResource(R.string.minutes, (recap.movingMs / 60_000).toInt())) to stringResource(R.string.on_the_road),
      if (run && recap.walkM > 0) "${formatWholeKm(recap.walkM)} km" to stringResource(R.string.on_foot) else null,
    ),
    recap.best?.let {
      val month = formatMonth(LocalDate.of(recap.year, it, 1))
      stringResource(R.string.best_month, month, formatWholeKm(recap.months[it.ordinal]))
    },
  )
}

@Composable
private fun RecapScreen(
  recap: Recap,
  words: RecapWords,
  today: LocalDate,
  before: Int? = null,
  after: Int? = null,
  onYear: (Int) -> Unit = {},
  onShare: () -> Unit = {},
  onClose: () -> Unit = {},
) {
  DarkStatusBarInk()
  Column(
    Modifier.fillMaxSize()
      .background(Palette.amber)
      .statusBarsPadding()
      .navigationBarsPadding()
      .padding(horizontal = 20.dp)
  ) {
    Row(
      Modifier.fillMaxWidth().padding(vertical = 8.dp),
      Arrangement.spacedBy(12.dp),
      Alignment.CenterVertically,
    ) {
      InkButton(R.drawable.ic_close, stringResource(R.string.close), onClose)
      Text(
        words.screenTitle,
        Modifier.weight(1f).semantics { heading() },
        color = Palette.onBright,
        style = MaterialTheme.typography.titleLarge,
      )
      if (before != null) InkButton(R.drawable.ic_back, "$before") { onYear(before) }
      if (after != null) InkButton(R.drawable.ic_chevron, "$after") { onYear(after) }
    }
    val text = rememberTextMeasurer()
    Spacer(
      Modifier.fillMaxWidth()
        .height(168.dp)
        .semantics { contentDescription = words.distance }
        .drawBehind {
          val distance = text.fitting(this, words.distance, 190.dp.toPx(), size.width, Palette.onBright)
          drawText(distance, topLeft = Offset(-4.dp.toPx(), 152.dp.toPx() - distance.lastBaseline))
        }
    )
    Text(words.unit, color = Palette.onBright, style = MaterialTheme.typography.headlineMedium)
    Row(Modifier.fillMaxWidth().padding(top = 16.dp)) {
      words.figures.forEach { (figure, label) ->
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
          Text(figure, color = Palette.onBright, maxLines = 1, style = Numbers.medium.copy(fontSize = 40.sp))
          Text(label, color = Palette.onBright, style = MaterialTheme.typography.bodyLarge)
        }
      }
    }
    Months(recap, words.best, today, Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp))
    BigButton(
      stringResource(R.string.share_recap),
      onShare,
      Modifier.padding(vertical = 20.dp),
      Palette.onBright,
      enabled = recap.times > 0,
      ink = Palette.amber,
    )
  }
}

/** A dark button on the bright screen. */
@Composable
private fun InkButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit) {
  Box(
    Modifier.size(48.dp).pressable(onClick = onClick, shape = CircleShape).background(Palette.onBright),
    Alignment.Center,
  ) {
    Icon(painterResource(icon), description, Modifier.size(20.dp), Palette.amber)
  }
}

@Composable
private fun Months(recap: Recap, best: String?, today: LocalDate, modifier: Modifier) {
  val text = rememberTextMeasurer()
  val animated = motionAllowed() && !LocalInspectionMode.current
  val grown = remember(recap.year) { List(12) { Animatable(if (animated) 0f else 1f) } }
  LaunchedEffect(recap.year) {
    grown.forEachIndexed { i, bar ->
      launch {
        delay(120L + i * 35)
        bar.animateTo(1f, tween(520, easing = Arriving))
      }
    }
  }
  Spacer(
    modifier.semantics { best?.let { contentDescription = it } }.drawBehind {
      drawMonths(recap, best, today, text, Rect(Offset.Zero, size), density) { grown[it].value }
    }
  )
}

/** A bar for every month. Kilo cheers on the highest one. One step of [s] is a dp on the screen. */
private fun DrawScope.drawMonths(
  recap: Recap,
  best: String?,
  today: LocalDate,
  text: TextMeasurer,
  area: Rect,
  s: Float,
  grown: (Int) -> Float,
) {
  val letters = 24 * s
  val side = minOf(136 * s, area.height * .45f)
  val base = area.bottom - letters
  val highest = minOf(220 * s, area.height - letters - side * CHEERING_GROUND)
  val top = recap.months.max().coerceAtLeast(1.0)
  val gap = 4.4f * s
  val wide = (area.width - gap * 11) / 12
  recap.months.forEachIndexed { i, meters ->
    val x = area.left + i * (wide + gap)
    val tall = if (meters > 0) maxOf(highest * (meters / top).toFloat(), 8 * s) * grown(i) else 4 * s
    val color =
      when {
        meters <= 0 -> lerp(Palette.amber, Palette.onBright, .24f)
        recap.best?.ordinal == i -> Palette.red
        recap.year == today.year && today.monthValue == i + 1 -> Palette.run
        else -> Palette.onBright
      }
    val round = CornerRadius(minOf(6 * s, tall / 2))
    drawRoundRect(color, Offset(x, base - tall), Size(wide, tall), round)
    val letter = text.line(this, formatMonth(LocalDate.of(recap.year, i + 1, 1)).take(1), small(12 * s), Palette.onBright)
    drawText(letter, topLeft = Offset(x + (wide - letter.size.width) / 2, base + 6 * s))
  }
  val at = recap.best?.ordinal ?: return
  val middle = area.left + at * (wide + gap) + wide / 2
  val left = (middle - side * CHEERING_HOOVES).coerceIn(area.left - 16 * s, area.right - side + 16 * s)
  val feet = base - highest * grown(at)
  drawKilo(KiloPose.CHEERING, Offset(left, feet - side * CHEERING_GROUND), side)
  if (best == null) return
  // Next to Kilo, on the side with more room.
  val onLeft = middle > area.center.x
  val from = if (onLeft) area.left else left + side
  val room = if (onLeft) left + side * .12f - area.left else area.right - from
  val said =
    text.measure(
      best,
      style = small(16 * s, FontWeight.SemiBold).style.copy(Palette.onBright, (16 * s).toSp()),
      constraints = Constraints(maxWidth = room.toInt().coerceAtLeast(1)),
      density = this,
    )
  drawText(said, topLeft = Offset(from, feet - side * .72f - said.size.height / 2))
}

/** Where the hooves of a cheering Kilo are, as a share of its square. It stands taller than that. */
private const val CHEERING_GROUND = 1.12f
private const val CHEERING_HOOVES = .38f

/** The recap as a picture for a story. */
private fun DrawScope.drawRecap(recap: Recap, words: RecapWords, text: TextMeasurer) {
  val s = size.width / 412
  val left = 24 * s
  val wide = size.width - 2 * left
  drawRect(Palette.amber)
  drawText(text.line(this, "Lopa", brand(32 * s), Palette.onBright), topLeft = Offset(left, 36 * s))
  val year = text.line(this, words.pictureTitle, small(18 * s, FontWeight.SemiBold), Palette.onBright)
  drawText(year, topLeft = Offset(size.width - left - year.size.width, 42 * s))
  val distance = text.fitting(this, words.distance, 190 * s, wide, Palette.onBright)
  drawText(distance, topLeft = Offset(left - 4 * s, 226 * s - distance.lastBaseline))
  drawText(text.line(this, words.unit, small(30 * s, FontWeight.Bold), Palette.onBright), topLeft = Offset(left, 236 * s))
  words.figures.forEachIndexed { i, (figure, label) ->
    val x = left + i * wide / 3
    val value = text.line(this, figure, brand(40 * s), Palette.onBright)
    drawText(value, topLeft = Offset(x, 330 * s - value.lastBaseline))
    drawText(text.line(this, label, small(15 * s), Palette.onBright), topLeft = Offset(x, 336 * s))
  }
  val area = Rect(left, 368 * s, size.width - left, 704 * s)
  // The month is only marked while the year goes on, which a picture outlives.
  drawMonths(recap, words.best, LocalDate.MIN, text, area, s) { 1f }
}

private val previewRecap =
  Recap(
    2026,
    ActivityType.RUN,
    1_042_000.0,
    214,
    99 * 3_600_000L,
    186_000.0,
    listOf(71, 78, 92, 84, 102, 97, 110, 98, 84, 64, 72, 90).map { it * 1_000.0 },
  )

@Preview(name = "rekap", widthDp = 412, heightDp = 915)
@Composable
private fun RecapPreview() = LopaTheme { RecapScreen(previewRecap, wordsOf(previewRecap), previewToday, before = 2025) }

@Preview(name = "awaltahun", widthDp = 375, heightDp = 834)
@Composable
private fun FirstMonthPreview() = LopaTheme {
  val recap = previewRecap.copy(distanceM = 8_020.0, times = 1, movingMs = 2_563_000, walkM = 0.0, months = listOf(8_020.0) + List(11) { 0.0 })
  RecapScreen(recap, wordsOf(recap), LocalDate.of(2026, 1, 4))
}

@Preview(name = "gambar", widthDp = 412, heightDp = 732)
@Composable
private fun RecapPicturePreview() = LopaTheme {
  val text = rememberTextMeasurer()
  val words = wordsOf(previewRecap)
  Spacer(Modifier.fillMaxSize().drawBehind { drawRecap(previewRecap, words, text) })
}
