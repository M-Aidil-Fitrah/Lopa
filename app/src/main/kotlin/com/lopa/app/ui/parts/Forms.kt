package com.lopa.app.ui.parts

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.lopa.app.ui.theme.Palette

/** The way out of a screen, with the name of the screen next to it and room for one more [action]. */
@Composable
fun ScreenTitle(
  @DrawableRes icon: Int,
  description: String,
  title: String,
  onClose: () -> Unit,
  action: (@Composable () -> Unit)? = null,
) {
  Row(
    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
  ) {
    RoundButton(icon, description, onClose)
    Text(
      title,
      Modifier.weight(1f).semantics { heading() },
      color = Palette.text,
      style = MaterialTheme.typography.titleLarge,
    )
    action?.invoke()
  }
}

/** A label above something to fill in. */
@Composable
fun Labelled(label: String, content: @Composable () -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(label, color = Palette.textSecond, style = MaterialTheme.typography.bodyMedium)
    content()
  }
}

@Composable
fun TextBox(
  value: String,
  onChange: (String) -> Unit,
  hint: String,
  description: String,
  modifier: Modifier = Modifier,
  keyboard: KeyboardOptions =
    KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
  secret: Boolean = false,
) {
  val focus = LocalFocusManager.current
  BasicTextField(
    value,
    onChange,
    modifier.fillMaxWidth().semantics { contentDescription = description },
    textStyle = MaterialTheme.typography.bodyLarge.copy(color = Palette.text),
    keyboardOptions = keyboard,
    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
    singleLine = true,
    visualTransformation =
      if (secret) PasswordVisualTransformation() else VisualTransformation.None,
    cursorBrush = SolidColor(Palette.accent),
    decorationBox = { field ->
      Box(
        Modifier.heightIn(min = 56.dp)
          .background(Palette.surface, RoundedCornerShape(20.dp))
          .padding(horizontal = 16.dp, vertical = 14.dp),
        Alignment.CenterStart,
      ) {
        if (value.isEmpty()) {
          Text(hint, color = Palette.textFaint, style = MaterialTheme.typography.bodyLarge)
        }
        field()
      }
    },
  )
}

/** One of a few answers. */
@Composable
fun Pill(
  text: String,
  picked: Boolean,
  pickedBack: Color = Palette.strong,
  pickedText: Color = Palette.onStrong,
  otherBack: Color = Palette.surface,
  otherText: Color = Palette.textSecond,
  onPick: () -> Unit,
) {
  val back by animateColorAsState(if (picked) pickedBack else otherBack)
  val color by animateColorAsState(if (picked) pickedText else otherText)
  Box(
    Modifier.clip(CircleShape)
      .background(back)
      .selectable(picked, role = Role.RadioButton, onClick = onPick)
      .heightIn(min = 48.dp)
      .padding(horizontal = 16.dp),
    Alignment.Center,
  ) {
    Text(text, color = color, style = MaterialTheme.typography.titleMedium)
  }
}
