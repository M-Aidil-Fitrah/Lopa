package com.lopa.app.ui.shoes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.format.formatCount
import com.lopa.app.shoes.Shoe
import com.lopa.app.ui.settings.Choice
import com.lopa.app.ui.settings.Open
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.training.ChoiceRow
import com.lopa.app.ui.training.SetUp
import com.lopa.app.ui.training.SettingsCard
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

/** A shoe with how much of its life is behind it. */
data class WornShoe(val shoe: Shoe, val wornM: Double) {
  val share: Float = (wornM / (shoe.limitKm * 1_000.0)).toFloat()
  val isWornOut: Boolean = wornM >= shoe.limitKm * 1_000.0
}

/** Shoes in use first, the one that was changed last before the others. */
@Composable
internal fun rememberShoes(): List<WornShoe>? {
  val app = LocalContext.current.applicationContext as LopaApp
  val shoes by app.shoes.all.collectAsStateWithLifecycle(null)
  val recordings by remember { app.store.finished() }.collectAsStateWithLifecycle(null)
  return remember(shoes, recordings) {
    val worn = recordings ?: return@remember null
    shoes?.map { WornShoe(it, it.wornM(worn)) }?.sortedBy { it.shoe.retired }
  }
}

/** "312 dari 700 km", or by how much it is over. */
@Composable
internal fun wearOf(worn: WornShoe): String {
  val km = (worn.wornM / 1_000).toInt()
  return when {
    worn.shoe.retired -> stringResource(R.string.shoe_retired_at, formatCount(km))
    worn.isWornOut -> stringResource(R.string.shoe_over, formatCount(km - worn.shoe.limitKm))
    else -> stringResource(R.string.shoe_worn, formatCount(km), formatCount(worn.shoe.limitKm))
  }
}

@Composable
internal fun ShoeRow(worn: WornShoe, onOpen: () -> Unit) {
  Column(
    Modifier.fillMaxWidth()
      .clickable(role = Role.Button, onClick = onOpen)
      .heightIn(min = 64.dp)
      .padding(horizontal = 20.dp, vertical = 12.dp),
    Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
  ) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
      Text(
        worn.shoe.name,
        Modifier.weight(1f).alignByBaseline(),
        color = if (worn.shoe.retired) Palette.textSecond else Palette.text,
        style = MaterialTheme.typography.titleMedium,
      )
      Text(
        wearOf(worn),
        Modifier.alignByBaseline(),
        color = if (worn.isWornOut && !worn.shoe.retired) Palette.red else Palette.textSecond,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
    if (!worn.shoe.retired) WearBar(worn)
  }
}

/** The shoes of a recording, in a card of their own. */
@Composable
internal fun ShoeCard(worn: WornShoe, onOpen: () -> Unit) {
  Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Palette.surface)) {
    Open(R.drawable.ic_run, worn.shoe.name, wearOf(worn), onOpen)
  }
}

@Composable
internal fun WearBar(worn: WornShoe) {
  Box(Modifier.fillMaxWidth().height(8.dp).background(Palette.raised, CircleShape)) {
    Box(
      Modifier.fillMaxWidth(worn.share.coerceIn(.02f, 1f))
        .fillMaxHeight()
        .background(if (worn.isWornOut) Palette.red else Palette.run, CircleShape)
    )
  }
}

/** Which shoes were worn, and whether the start stays hidden, under each other in a card. */
@Composable
internal fun ExtrasCard(
  shoes: List<WornShoe>,
  shoeId: String?,
  onShoe: () -> Unit,
  hidesStart: Boolean,
  onHideStart: (Boolean) -> Unit,
) {
  val worn = shoes.find { it.shoe.id == shoeId }
  Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Palette.surface)) {
    Open(
      R.drawable.ic_run,
      worn?.shoe?.name ?: stringResource(if (shoes.isEmpty()) R.string.add_shoe else R.string.no_shoe),
      when {
        worn != null -> wearOf(worn)
        shoes.isEmpty() -> stringResource(R.string.add_shoe_detail)
        else -> stringResource(R.string.no_shoe_detail)
      },
      onShoe,
    )
    Choice(
      R.drawable.ic_lock,
      stringResource(R.string.hide_start),
      stringResource(R.string.hide_start_detail),
      hidesStart,
      onHideStart,
    )
  }
}

/** Picks the shoes for a recording, or adds a pair. */
@Composable
internal fun PickShoe(shoes: List<WornShoe>, picked: String?, onPick: (String?) -> Unit, onClose: () -> Unit) {
  var adding by rememberSaveable { mutableStateOf(shoes.none { !it.shoe.retired }) }
  if (adding) {
    val close = { if (shoes.none { !it.shoe.retired }) onClose() else adding = false }
    EditShoe(null, onSaved = { onPick(it) }, onClose = close)
    return
  }
  PickShoeScreen(shoes.filter { !it.shoe.retired || it.shoe.id == picked }, picked, onPick, { adding = true }, onClose)
}

@Composable
private fun PickShoeScreen(
  shoes: List<WornShoe>,
  picked: String?,
  onPick: (String?) -> Unit = {},
  onAdd: () -> Unit = {},
  onClose: () -> Unit = {},
) {
  SetUp(stringResource(R.string.shoes), stringResource(R.string.add_shoe), onAdd, onClose, color = Palette.raised) {
    SettingsCard {
      shoes.forEach { worn ->
        ChoiceRow(worn.shoe.id == picked, worn.shoe.name, wearOf(worn), { onPick(worn.shoe.id) }) {
          Box(Modifier.width(72.dp)) { WearBar(worn) }
        }
      }
      ChoiceRow(picked == null, stringResource(R.string.no_shoe), stringResource(R.string.no_shoe_picked), { onPick(null) }) {}
    }
  }
}

@Preview(name = "pilih sepatu", widthDp = 375, heightDp = 834)
@Composable
private fun PickShoePreview() = LopaTheme { PickShoeScreen(previewShoes, "daily") }

internal val previewShoes =
  listOf(
    WornShoe(Shoe("daily", "Sepatu harian", 700), 312_400.0),
    WornShoe(Shoe("fast", "Sepatu interval", 500), 512_900.0),
  )
