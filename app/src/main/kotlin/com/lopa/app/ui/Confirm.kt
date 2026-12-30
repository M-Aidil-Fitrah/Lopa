package com.lopa.app.ui

import androidx.annotation.StringRes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.lopa.app.R

/** Asks before something that cannot be undone. */
@Composable
fun Confirm(
  title: String,
  @StringRes text: Int,
  @StringRes action: Int,
  onDismiss: () -> Unit,
  onConfirm: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = { Text(stringResource(text)) },
    confirmButton = {
      TextButton({
        onDismiss()
        onConfirm()
      }) {
        Text(stringResource(action))
      }
    },
    dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
  )
}
