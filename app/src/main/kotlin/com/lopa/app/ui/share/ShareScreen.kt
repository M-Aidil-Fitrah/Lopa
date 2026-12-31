package com.lopa.app.ui.share

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingEntity
import com.lopa.app.format.formatCount
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatPace
import com.lopa.app.format.paceSecPerKm
import com.lopa.app.photo.Photo
import com.lopa.app.share.ShareChoice
import com.lopa.app.share.ShareTarget
import com.lopa.app.share.Shown
import com.lopa.app.share.fileName
import com.lopa.app.share.saveToGallery
import com.lopa.app.share.share
import com.lopa.app.share.shareTarget
import com.lopa.app.share.shareableRoute
import com.lopa.app.ui.map.mapPicture
import com.lopa.app.ui.parts.BigButton
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.parts.ScreenTitle
import com.lopa.app.ui.parts.Segments
import com.lopa.app.ui.parts.pressable
import com.lopa.app.ui.photo.rememberPhoto
import com.lopa.app.ui.photo.rememberPhotoPicker
import com.lopa.app.ui.recording.WithRecording
import com.lopa.app.ui.recording.nameOf
import com.lopa.app.ui.recording.previewRoute
import com.lopa.app.ui.recording.previewRun
import com.lopa.app.ui.recording.rememberRoute
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color
import java.time.Instant
import java.time.ZoneId
import kotlin.math.absoluteValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ShareRoute(id: String, onClose: () -> Unit) {
  val context = LocalContext.current
  val app = context.applicationContext as LopaApp
  val scope = rememberCoroutineScope()
  val photos by remember(id) { app.photos.of(id) }.collectAsStateWithLifecycle(null)
  val addPhoto = rememberPhotoPicker(id)
  // Looks again on every visit, because Instagram may have been installed in between.
  var target by remember { mutableStateOf(ShareTarget.ANY_APP) }
  LifecycleResumeEffect(Unit) {
    target = context.shareTarget()
    onPauseOrDispose {}
  }
  WithRecording(id, onClose) { recording ->
    val whole = rememberRoute(id) ?: return@WithRecording
    val route = remember(whole, recording.hidesStart) { shareableRoute(recording, whole) }
    val content = ShareContent(recording.activity, wordsOf(recording), route)
    val name = nameOf(recording)
    var busy by remember { mutableStateOf(false) }
    fun make(card: ShareCard, choice: ShareChoice, then: suspend (Bitmap) -> Boolean, done: Int?) {
      if (busy) return
      busy = true
      scope.launch {
        try {
          val picture = withContext(Dispatchers.Default) { pictureOf(context, card, content, choice) }
          val said = if (then(picture)) done else R.string.share_failed
          said?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
        } finally {
          busy = false
        }
      }
    }
    ShareScreen(
      content,
      photos ?: return@WithRecording,
      target,
      onAddPhoto = addPhoto,
      onShare = { card, choice -> make(card, choice, { context.share(it, target) }, null) },
      onSave = { card, choice ->
        val date = Instant.ofEpochMilli(recording.startedAtMs).atZone(ZoneId.systemDefault())
        val file = fileName(date.toLocalDate(), name)
        make(card, choice, { context.saveToGallery(it, file) }, R.string.picture_saved)
      },
      onClose = onClose,
    )
  }
}

/** The kinds of cards, in the order of the tabs. */
private enum class Kind(@param:StringRes val label: Int) {
  FIGURES(R.string.figures),
  ROUTE(R.string.route),
  MAP(R.string.map),
  PHOTO(R.string.photos),
}

/** One card to swipe to. [photo] is null for the place that asks for one. */
private data class Page(val kind: Kind, val photo: Photo? = null)

@Composable
private fun ShareScreen(
  content: ShareContent,
  photos: List<Photo>,
  target: ShareTarget,
  first: Int = 1,
  onAddPhoto: () -> Unit = {},
  onShare: (ShareCard, ShareChoice) -> Unit = { _, _ -> },
  onSave: (ShareCard, ShareChoice) -> Unit = { _, _ -> },
  onClose: () -> Unit = {},
) {
  BackHandler(onBack = onClose)
  val run = content.activity == ActivityType.RUN
  // Without a way there is nothing to draw one from.
  val kinds = Kind.entries.filter { content.route.isNotEmpty() || (it != Kind.ROUTE && it != Kind.MAP) }
  val pages = kinds.flatMap { kind ->
    if (kind == Kind.PHOTO && photos.isNotEmpty()) photos.map { Page(kind, it) } else listOf(Page(kind))
  }
  val pager = rememberPagerState(first.coerceAtMost(kinds.lastIndex)) { pages.size }
  val scope = rememberCoroutineScope()
  var shown by rememberSaveable(stateSaver = choiceSaver) { mutableStateOf(ShareChoice()) }
  val page = pages[pager.currentPage.coerceAtMost(pages.lastIndex)]
  val map = if (kinds.contains(Kind.MAP)) mapPicture(shareFrame(content.route), MAP_DENSITY, light = false) else null
  val card = cardOf(page, map)
  Column(Modifier.fillMaxSize().background(Palette.ground).navigationBarsPadding()) {
    ScreenTitle(
      R.drawable.ic_close,
      stringResource(R.string.close),
      stringResource(if (run) R.string.share_run else R.string.share_walk),
      onClose,
    )
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), Alignment.Center) {
      val height = minOf(maxHeight, 483.dp, maxWidth * .74f * 16 / 9)
      val width = height * 9 / 16
      HorizontalPager(
        pager,
        Modifier.fillMaxWidth().height(height),
        contentPadding = PaddingValues(horizontal = (maxWidth - width) / 2),
        pageSpacing = 8.dp,
        beyondViewportPageCount = 1,
      ) { index ->
        val at = pages[index]
        val away = { (index - pager.currentPage - pager.currentPageOffsetFraction).absoluteValue.coerceAtMost(1f) }
        Box(
          Modifier.fillMaxSize()
            .graphicsLayer {
              val away = away()
              scaleX = 1 - .15f * away
              scaleY = 1 - .15f * away
              alpha = 1 - .25f * away
            }
            .clip(RoundedCornerShape(32.dp))
            .border(1.dp, Palette.hairline, RoundedCornerShape(32.dp))
        ) {
          if (at.kind == Kind.PHOTO && at.photo == null) AddPhoto(onAddPhoto)
          else CardPicture(cardOf(at, map), content, shown, stringResource(at.kind.label))
        }
      }
    }
    Column(
      Modifier.fillMaxWidth().padding(horizontal = 20.dp),
      Arrangement.spacedBy(16.dp),
      Alignment.CenterHorizontally,
    ) {
      Segments(
        kinds.map { stringResource(it.label) },
        kinds.indexOf(page.kind),
        { picked -> scope.launch { pager.animateScrollToPage(pages.indexOfFirst { it.kind == kinds[picked] }) } },
        Modifier.width((82 * kinds.size).dp),
        height = 50.dp,
      )
      Row(Modifier.requiredWidthIn(max = 400.dp), Arrangement.spacedBy(8.dp)) {
        listOf(
            Shown.DISTANCE to R.string.distance,
            Shown.PACE to if (run) R.string.pace else R.string.steps,
            Shown.TIME to R.string.time,
            Shown.KILO to R.string.kilo,
          )
          .forEach { (it, label) ->
            Tick(stringResource(label), it in shown) { shown = shown.toggle(it) }
          }
      }
    }
    BigButton(
      stringResource(
        when (target) {
          ShareTarget.STORY -> R.string.share_to_story
          ShareTarget.INSTAGRAM -> R.string.share_to_instagram
          ShareTarget.ANY_APP -> R.string.share
        }
      ),
      { onShare(card, shown) },
      Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp),
      content.activity.color,
      enabled = page != Page(Kind.PHOTO),
      height = 72.dp,
    )
    Row(
      Modifier.align(Alignment.CenterHorizontally)
        .padding(vertical = 8.dp)
        .pressable(page != Page(Kind.PHOTO), { onSave(card, shown) }, CircleShape)
        .heightIn(min = 48.dp)
        .padding(horizontal = 16.dp),
      Arrangement.spacedBy(8.dp),
      Alignment.CenterVertically,
    ) {
      val color = if (page == Page(Kind.PHOTO)) Palette.textFaint else Palette.text
      LopaIcon(R.drawable.ic_download, 20.dp, color)
      Text(
        stringResource(R.string.save_picture),
        color = color,
        style = MaterialTheme.typography.titleMedium,
      )
    }
  }
}

private const val MAP_DENSITY = 3f

private val choiceSaver =
  listSaver<ShareChoice, String>(
    { choice -> Shown.entries.filter { it in choice }.map { it.name } },
    { names -> ShareChoice(names.map(Shown::valueOf).toSet()) },
  )

@Composable
private fun cardOf(page: Page, map: Bitmap?): ShareCard =
  when (page.kind) {
    Kind.FIGURES -> ShareCard.Figures
    Kind.ROUTE -> ShareCard.Route
    Kind.MAP -> remember(map) { ShareCard.OnMap(map?.asImageBitmap()) }
    Kind.PHOTO -> ShareCard.OnPhoto(page.photo?.let { rememberPhoto(it.id, PICTURE_WIDTH) })
  }

@Composable
private fun CardPicture(card: ShareCard, content: ShareContent, choice: ShareChoice, description: String) {
  val text = rememberTextMeasurer()
  Spacer(
    Modifier.fillMaxSize()
      .semantics { contentDescription = description }
      .drawBehind { drawShareCard(card, content, choice, text) }
  )
}

@Composable
private fun AddPhoto(onAdd: () -> Unit) {
  Column(
    Modifier.fillMaxSize()
      .background(Palette.surface)
      .clickable(role = Role.Button, onClick = onAdd)
      .padding(24.dp),
    Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    Alignment.CenterHorizontally,
  ) {
    LopaIcon(R.drawable.ic_add, 32.dp, Palette.accent)
    Text(
      stringResource(R.string.add_photo),
      color = Palette.text,
      style = MaterialTheme.typography.titleLarge,
    )
    Text(
      stringResource(R.string.add_photo_detail),
      color = Palette.textSecond,
      textAlign = TextAlign.Center,
      style = MaterialTheme.typography.bodyMedium,
    )
  }
}

/** Something that is on the card or not. */
@Composable
private fun Tick(text: String, on: Boolean, onChange: () -> Unit) {
  val narrow = LocalConfiguration.current.screenWidthDp < 400
  val back by animateColorAsState(if (on) Palette.surface else Palette.ground)
  val color by animateColorAsState(if (on) Palette.text else Palette.textFaint)
  Row(
    Modifier.clip(CircleShape)
      .background(back)
      .border(1.dp, Palette.surface, CircleShape)
      .toggleable(on, role = Role.Checkbox, onValueChange = { onChange() })
      .heightIn(min = 48.dp)
      .padding(horizontal = if (narrow) 9.dp else 12.dp),
    Arrangement.spacedBy(if (narrow) 4.dp else 6.dp),
    Alignment.CenterVertically,
  ) {
    if (on) LopaIcon(R.drawable.ic_check, 16.dp, Palette.accent)
    Text(
      text,
      color = color,
      maxLines = 1,
      style =
        if (narrow) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
    )
  }
}

@Composable
private fun wordsOf(recording: RecordingEntity): ShareWords {
  val run = recording.activity == ActivityType.RUN
  val km = formatDistanceKm(recording.distanceM)
  val time = formatDuration(recording.movingMs)
  val pace =
    if (run) formatPace(paceSecPerKm(recording.distanceM, recording.movingMs))
    else formatCount(recording.steps)
  return ShareWords(
    figures = mapOf(Shown.DISTANCE to km, Shown.PACE to pace, Shown.TIME to time),
    labels =
      mapOf(
        Shown.DISTANCE to stringResource(R.string.distance),
        Shown.PACE to stringResource(if (run) R.string.pace else R.string.steps),
        Shown.TIME to stringResource(R.string.time),
      ),
    km = stringResource(R.string.km),
    leads =
      mapOf(
        Shown.PACE to stringResource(if (run) R.string.share_per_km else R.string.share_steps),
        Shown.DISTANCE to stringResource(R.string.share_kilometres),
        Shown.TIME to stringResource(if (run) R.string.share_running else R.string.share_walking),
      ),
    rest =
      mapOf(
        Shown.DISTANCE to stringResource(R.string.share_as_far_as, km),
        Shown.TIME to stringResource(R.string.share_within, time),
      ),
    mapCredit = stringResource(R.string.map_credit),
  )
}

@Composable
private fun SharePreview(recording: RecordingEntity, first: Int, photos: List<Photo> = emptyList()) =
  LopaTheme {
    val content = ShareContent(recording.activity, wordsOf(recording), previewRoute)
    ShareScreen(content, photos, ShareTarget.INSTAGRAM, first)
  }

private val previewWalk =
  previewRun.copy(activity = ActivityType.WALK, distanceM = 3_100.0, movingMs = 2_220_000, steps = 4_290)

@Preview(name = "bagikan angka", widthDp = 412, heightDp = 915)
@Composable
private fun ShareFiguresPreview() = SharePreview(previewRun, 0)

@Preview(name = "bagikan rute", widthDp = 412, heightDp = 915)
@Composable
private fun ShareWayPreview() = SharePreview(previewRun, 1)

@Preview(name = "bagikan peta", widthDp = 375, heightDp = 834)
@Composable
private fun ShareMapPreview() = SharePreview(previewWalk, 2)

@Preview(name = "bagikan foto", widthDp = 375, heightDp = 834)
@Composable
private fun SharePhotoPreview() = SharePreview(previewRun.copy(distanceM = 21_100.0, movingMs = 7_863_000), 3, listOf(Photo("a")))

@Preview(name = "bagikan tanpa foto", widthDp = 360, heightDp = 640)
@Composable
private fun ShareNoPhotoPreview() = SharePreview(previewWalk, 3)

@Preview(name = "bagikan angka jalan", widthDp = 412, heightDp = 915)
@Composable
private fun ShareStepsPreview() = SharePreview(previewWalk, 0)
