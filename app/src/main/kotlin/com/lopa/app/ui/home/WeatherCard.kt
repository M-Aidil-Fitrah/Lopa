package com.lopa.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.format.formatTime
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.training.band
import com.lopa.app.weather.BestHour
import com.lopa.app.weather.Rain
import java.time.LocalDate

/** The best hour of today, or of tomorrow when today is over or done. */
internal class BestDay(val isToday: Boolean, val hour: BestHour) {
  companion object {
    fun of(today: LocalDate, rested: Boolean, bestOn: (LocalDate) -> BestHour?): BestDay? {
      if (rested) bestOn(today)?.let { return BestDay(true, it) }
      return bestOn(today.plusDays(1))?.let { BestDay(false, it) }
    }
  }
}

@Composable
internal fun rainOf(hour: BestHour): String =
  stringResource(
    when (hour.rain) {
      Rain.DRY -> R.string.rain_dry
      Rain.MAYBE -> R.string.rain_maybe
      Rain.WET -> R.string.rain_wet
    }
  )

/** For someone who does not follow a plan. */
@Composable
internal fun BestHourCard(day: BestDay, modifier: Modifier) {
  Row(
    modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(22.dp))
      .background(Palette.surface)
      .heightIn(min = 80.dp)
      .band(Palette.amber)
      .padding(start = 28.dp, end = 20.dp)
      .semantics(mergeDescendants = true) {},
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
      Text(
        stringResource(
          if (day.isToday) R.string.best_today else R.string.best_tomorrow,
          formatTime(day.hour.time),
        ),
        color = Palette.text,
        style = MaterialTheme.typography.titleMedium,
      )
      Text(
        stringResource(R.string.degrees_and_rain, day.hour.temperature, rainOf(day.hour)),
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
    LopaIcon(R.drawable.ic_weather, 24.dp, Palette.accent)
  }
}

/** The licence of the forecast asks for this link wherever it is shown. */
@Composable
internal fun WeatherCredit() {
  val links = LocalUriHandler.current
  Text(
    stringResource(R.string.weather_credit),
    Modifier.padding(start = 12.dp)
      .clip(RoundedCornerShape(8.dp))
      .clickable { links.openUri("https://open-meteo.com/") }
      .padding(horizontal = 8.dp, vertical = 8.dp),
    color = Palette.textSecond,
    style = MaterialTheme.typography.labelMedium,
  )
}
