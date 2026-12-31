package com.lopa.app.ui.shoes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.format.formatCount
import com.lopa.app.shoes.Shoe
import com.lopa.app.ui.Confirm
import com.lopa.app.ui.parts.Labelled
import com.lopa.app.ui.parts.TextBox
import com.lopa.app.ui.parts.TextLink
import com.lopa.app.ui.settings.Choice
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.training.SetUp
import com.lopa.app.ui.training.SettingsCard
import com.lopa.app.ui.training.StepperRow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/** Changes the shoes with [id], or adds a pair. */
@Composable
fun ShoeRoute(id: String?, onClose: () -> Unit) = EditShoe(id, onSaved = { onClose() }, onClose)

@Composable
internal fun EditShoe(id: String?, onSaved: (String) -> Unit, onClose: () -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val scope = rememberCoroutineScope()
  val shoes = rememberShoes() ?: return
  val worn = shoes.find { it.shoe.id == id }
  // Deleted, also while the screen slides away.
  if (id != null && worn == null) return
  ShoeScreen(
    worn,
    isFirst = shoes.isEmpty(),
    onSave = { scope.launch { onSaved(app.shoes.save(it)) } },
    onDelete = {
      scope.launch {
        worn?.let { app.shoes.delete(it.shoe.id) }
        onClose()
      }
    },
    onClose,
  )
}

@Composable
private fun ShoeScreen(
  worn: WornShoe?,
  isFirst: Boolean,
  onSave: (Shoe) -> Unit = {},
  onDelete: () -> Unit = {},
  onClose: () -> Unit = {},
) {
  val usual = stringResource(if (isFirst) R.string.daily_shoe else R.string.new_shoe)
  val before = worn?.shoe
  var name by rememberSaveable { mutableStateOf(before?.name ?: if (isFirst) usual else "") }
  var limitKm by rememberSaveable { mutableIntStateOf(before?.limitKm ?: USUAL_LIMIT_KM) }
  var startKm by rememberSaveable { mutableStateOf(before?.startKm?.takeIf { it > 0 }?.toString().orEmpty()) }
  var retired by rememberSaveable { mutableStateOf(before?.retired ?: false) }
  var deleting by rememberSaveable { mutableStateOf(false) }
  var saving by remember { mutableStateOf(false) }
  SetUp(
    stringResource(if (worn == null) R.string.add_shoe else R.string.shoe),
    stringResource(R.string.save),
    {
      // Twice would be two pairs.
      if (!saving) {
        saving = true
        onSave(Shoe(before?.id.orEmpty(), name.trim().ifEmpty { usual }, limitKm, startKm.toIntOrNull() ?: 0, retired))
      }
    },
    onClose,
  ) {
    if (worn != null) {
      Column(
        Modifier.fillMaxWidth().background(Palette.surface, RoundedCornerShape(28.dp)).padding(20.dp),
        Arrangement.spacedBy(12.dp),
      ) {
        val now = worn.copy(shoe = worn.shoe.copy(limitKm = limitKm))
        Row {
          Text(
            formatCount((worn.wornM / 1_000).toInt()),
            Modifier.alignByBaseline(),
            color = Palette.text,
            style = Numbers.large,
          )
          Text(
            stringResource(R.string.of_km, formatCount(limitKm)),
            Modifier.alignByBaseline().padding(start = 8.dp),
            color = Palette.textSecond,
            style = MaterialTheme.typography.titleMedium,
          )
        }
        WearBar(now)
      }
    }
    val label = stringResource(R.string.name)
    Labelled(label) { TextBox(name, { name = it.take(LONGEST_NAME) }, usual, label) }
    SettingsCard {
      StepperRow(
        stringResource(R.string.shoe_limit),
        stringResource(R.string.shoe_limit_detail),
        formatCount(limitKm),
        { limitKm -= LIMIT_STEP_KM }.takeIf { limitKm > LIMIT_STEP_KM },
        { limitKm += LIMIT_STEP_KM }.takeIf { limitKm < MOST_KM },
      )
    }
    val start = stringResource(R.string.shoe_start)
    Labelled(start) {
      TextBox(
        startKm,
        { typed -> startKm = typed.filter { it.isDigit() }.take(4) },
        "0",
        start,
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
      )
    }
    if (worn != null) {
      SettingsCard {
        Choice(
          R.drawable.ic_check,
          stringResource(R.string.retire_shoe),
          stringResource(R.string.retire_shoe_detail),
          retired,
          { retired = it },
        )
      }
      TextLink(
        stringResource(R.string.delete_shoe),
        { deleting = true },
        Modifier.align(Alignment.CenterHorizontally),
        Palette.red,
      )
    }
  }
  if (deleting) {
    Confirm(
      stringResource(R.string.delete_question, before?.name.orEmpty()),
      R.string.delete_shoe_warning,
      R.string.delete,
      { deleting = false },
      onDelete,
    )
  }
}

private const val USUAL_LIMIT_KM = 700
private const val LIMIT_STEP_KM = 50
private const val MOST_KM = 2_000
private const val LONGEST_NAME = 40

@Preview(name = "sepatu", widthDp = 375, heightDp = 834)
@Composable
private fun ShoePreview() = LopaTheme { ShoeScreen(previewShoes[0], isFirst = false) }

@Preview(name = "sepatu baru", widthDp = 375, heightDp = 834)
@Composable
private fun NewShoePreview() = LopaTheme { ShoeScreen(null, isFirst = true) }
