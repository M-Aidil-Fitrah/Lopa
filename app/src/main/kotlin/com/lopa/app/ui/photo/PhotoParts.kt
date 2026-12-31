package com.lopa.app.ui.photo

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.photo.Photo
import com.lopa.app.photo.lightJpeg
import com.lopa.app.ui.Confirm
import com.lopa.app.ui.parts.RoundButton
import com.lopa.app.ui.parts.pressable
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The photos of a recording in a row, with a place for more when [onAdd] is given. */
@Composable
internal fun PhotoRow(photos: List<Photo>, onOpen: (Int) -> Unit, onAdd: (() -> Unit)? = null) {
  LazyRow(
    Modifier.fillMaxWidth().height(TILE),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    itemsIndexed(photos, key = { _, photo -> photo.id }) { index, photo ->
      val picture = rememberPhoto(photo.id, TILE)
      Box(
        Modifier.animateItem()
          .size(TILE)
          .pressable(onClick = { onOpen(index) }, shape = RoundedCornerShape(20.dp))
          .background(Palette.raised)
      ) {
        if (picture != null) {
          Image(
            picture,
            stringResource(R.string.photo_number, index + 1),
            Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
          )
        }
      }
    }
    if (onAdd != null) {
      item(key = "add") {
        Box(
          Modifier.animateItem()
            .size(TILE)
            .pressable(onClick = onAdd, shape = RoundedCornerShape(20.dp))
            .drawBehind {
              val line = 2.dp.toPx()
              drawRoundRect(
                Palette.lane,
                Offset(line / 2, line / 2),
                Size(size.width - line, size.height - line),
                CornerRadius(20.dp.toPx()),
                Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))),
              )
            },
          Alignment.Center,
        ) {
          Icon(
            painterResource(R.drawable.ic_add),
            stringResource(R.string.add_photo),
            Modifier.size(20.dp),
            Palette.text,
          )
        }
      }
    }
  }
}

/** The row, and the large picture that opens from it. */
@Composable
internal fun PhotosOf(photos: List<Photo>, onAdd: (() -> Unit)?, onDelete: (Photo) -> Unit) {
  var open by rememberSaveable { mutableStateOf<Int?>(null) }
  PhotoRow(photos, { open = it }, onAdd)
  open?.let { first -> PhotoViewer(photos, first, { open = null }, onDelete) }
}

private val TILE = 88.dp

/** Lets someone pick photos, and gives them to [id] once they are small enough. */
@Composable
internal fun rememberPhotoPicker(id: String, onAdded: () -> Unit = {}): () -> Unit {
  val context = LocalContext.current
  val app = context.applicationContext as LopaApp
  val picker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MOST_AT_ONCE)) { picked ->
      // Goes on when the screen closes, so no photo gets lost.
      app.scope.launch {
        var failed = false
        for (uri in picked) {
          val jpeg = context.contentResolver.lightJpeg(uri)
          try {
            if (jpeg == null) failed = true else app.photos.add(id, jpeg)
          } catch (_: IOException) {
            failed = true
          }
        }
        if (failed) Toast.makeText(app, R.string.photo_failed, Toast.LENGTH_LONG).show()
        if (picked.isNotEmpty()) onAdded()
      }
    }
  return {
    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
  }
}

private const val MOST_AT_ONCE = 10

/** Every photo as large as it fits, one next to the other. */
@Composable
internal fun PhotoViewer(
  photos: List<Photo>,
  first: Int,
  onClose: () -> Unit,
  onDelete: (Photo) -> Unit,
) {
  if (photos.isEmpty()) {
    LaunchedEffect(Unit) { onClose() }
    return
  }
  var deleting by remember { mutableStateOf<Photo?>(null) }
  Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
    val pages = rememberPagerState(first.coerceAtMost(photos.lastIndex)) { photos.size }
    Box(Modifier.fillMaxSize().background(Palette.deep)) {
      HorizontalPager(pages, Modifier.fillMaxSize(), key = { photos.getOrNull(it)?.id ?: it }) { page ->
        BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
          val picture = photos.getOrNull(page)?.let { rememberPhoto(it.id, maxHeight) }
          if (picture != null) {
            Image(
              picture,
              stringResource(R.string.photo_number, page + 1),
              Modifier.fillMaxSize(),
              contentScale = ContentScale.Fit,
            )
          }
        }
      }
      Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp),
        Arrangement.SpaceBetween,
      ) {
        RoundButton(R.drawable.ic_close, stringResource(R.string.close), onClose)
        RoundButton(
          R.drawable.ic_delete,
          stringResource(R.string.delete_photo),
          { deleting = photos.getOrNull(pages.currentPage) },
        )
      }
    }
  }
  deleting?.let {
    Confirm(
      stringResource(R.string.delete_photo),
      R.string.delete_photo_warning,
      R.string.delete,
      { deleting = null },
      { onDelete(it) },
    )
  }
}

/** The picture of a photo, read only as large as [side] needs. Null while it is read. */
@Composable
internal fun rememberPhoto(id: String, side: Dp): ImageBitmap? =
  rememberPhoto(id, with(LocalDensity.current) { side.roundToPx() })

@Composable
internal fun rememberPhoto(id: String, pixels: Int): ImageBitmap? {
  if (LocalInspectionMode.current) return remember(id) { previewPhoto(id) }
  val folder = (LocalContext.current.applicationContext as LopaApp).photoFolder
  val picture by
    produceState<ImageBitmap?>(null, id, pixels) {
      value = withContext(Dispatchers.IO) { readPicture(folder.file(id), pixels) }
    }
  return picture
}

internal fun readPicture(file: File, side: Int): ImageBitmap? {
  val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
  BitmapFactory.decodeFile(file.path, size)
  val options = BitmapFactory.Options()
  while (minOf(size.outWidth, size.outHeight) / (options.inSampleSize.coerceAtLeast(1) * 2) >= side) {
    options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
  }
  return BitmapFactory.decodeFile(file.path, options)?.asImageBitmap()
}

/** Stands in for a photo: a low sun. */
internal fun previewPhoto(id: String): ImageBitmap {
  val picture = ImageBitmap(400, 400)
  val evening = id.hashCode() % 2 == 0
  Canvas(picture).apply {
    val paint = Paint()
    paint.color = if (evening) Palette.redDark else Palette.mapRoad
    drawRect(0f, 0f, 400f, 400f, paint)
    paint.color = Palette.amber
    drawCircle(Offset(270f, 150f), 60f, paint)
    paint.color = Palette.mapLand
    drawRect(0f, 280f, 400f, 400f, paint)
  }
  return picture
}

@Preview(name = "foto", widthDp = 412, heightDp = 120)
@Composable
private fun PhotoRowPreview() = LopaTheme { PhotoRow(listOf(Photo("a"), Photo("b")), {}, {}) }
