package com.lopa.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.lopa.app.R
import com.lopa.app.ui.parts.BigButton
import com.lopa.app.ui.theme.Palette

/** Asks before something that cannot be undone. */
@Composable
fun Confirm(
  title: String,
  @StringRes text: Int,
  @StringRes action: Int,
  onDismiss: () -> Unit,
  onConfirm: () -> Unit,
) {
  Dialog(onDismiss) {
    Column(
      Modifier.background(Palette.surface, RoundedCornerShape(32.dp)).padding(20.dp),
      Arrangement.spacedBy(20.dp),
    ) {
      Column(Modifier.padding(4.dp), Arrangement.spacedBy(8.dp)) {
        Text(title, color = Palette.text, style = MaterialTheme.typography.titleLarge)
        Text(
          stringResource(text),
          color = Palette.textSecond,
          style = MaterialTheme.typography.bodyLarge,
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BigButton(
          stringResource(R.string.cancel),
          onDismiss,
          Modifier.weight(1f),
          Palette.raised,
          height = 56.dp,
        )
        BigButton(
          stringResource(action),
          {
            onDismiss()
            onConfirm()
          },
          Modifier.weight(1f),
          Palette.red,
          height = 56.dp,
        )
      }
    }
  }
}
