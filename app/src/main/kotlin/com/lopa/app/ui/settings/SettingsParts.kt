package com.lopa.app.ui.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.parts.Toggle
import com.lopa.app.ui.theme.Palette

/** Lines that belong together, mostly under a name. */
@Composable
internal fun Group(title: String? = null, content: @Composable () -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    if (title != null) {
      Text(
        title,
        Modifier.semantics { heading() },
        color = Palette.text,
        style = MaterialTheme.typography.titleLarge,
      )
    }
    Column(
      Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Palette.surface)
    ) {
      content()
    }
  }
}

@Composable
internal fun Choice(
  @DrawableRes icon: Int,
  title: String,
  detail: String,
  on: Boolean,
  onChange: (Boolean) -> Unit,
) {
  Line(icon, title, detail, Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange)) {
    Toggle(on)
  }
}

@Composable
internal fun Open(
  @DrawableRes icon: Int,
  title: String,
  detail: String,
  onOpen: () -> Unit,
) {
  Line(icon, title, detail, Modifier.clickable(role = Role.Button, onClick = onOpen)) {
    LopaIcon(R.drawable.ic_chevron, 20.dp, Palette.textSecond)
  }
}

@Composable
private fun Line(
  @DrawableRes icon: Int,
  title: String,
  detail: String,
  modifier: Modifier,
  end: @Composable () -> Unit,
) {
  Row(
    modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 20.dp, vertical = 12.dp),
    Arrangement.spacedBy(16.dp),
    Alignment.CenterVertically,
  ) {
    LopaIcon(icon, 22.dp, Palette.accent)
    Column(Modifier.weight(1f)) {
      Text(
        title,
        color = Palette.text,
        style = MaterialTheme.typography.titleMedium,
      )
      Text(
        detail,
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
    end()
  }
}

/** What went wrong, and what to do about it. */
@Composable
internal fun Problem(text: String, @DrawableRes icon: Int = R.drawable.ic_close) {
  Row(
    Modifier.fillMaxWidth()
      .background(Palette.redDark, RoundedCornerShape(20.dp))
      .padding(horizontal = 16.dp, vertical = 14.dp)
      .semantics { liveRegion = LiveRegionMode.Polite },
    Arrangement.spacedBy(12.dp),
  ) {
    LopaIcon(icon, 20.dp, Palette.red)
    Text(text, color = Palette.text, style = MaterialTheme.typography.bodyMedium)
  }
}
