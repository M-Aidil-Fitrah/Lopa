package com.lopa.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.lopa.app.R

internal val barlow =
  FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_bold, FontWeight.Bold),
  )

private val barlowCondensed =
  FontFamily(
    Font(R.font.barlow_condensed_semibold_italic, FontWeight.SemiBold, FontStyle.Italic),
    Font(R.font.barlow_condensed_bold_italic, FontWeight.Bold, FontStyle.Italic),
  )

private fun text(size: Int, line: Int, weight: FontWeight, spacing: Float = 0f) =
  TextStyle(
    fontFamily = barlow,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = spacing.sp,
  )

internal val typography =
  Typography(
    headlineMedium = text(32, 40, FontWeight.Bold, spacing = -0.32f),
    headlineSmall = text(24, 32, FontWeight.Bold),
    titleLarge = text(20, 28, FontWeight.SemiBold),
    titleMedium = text(16, 24, FontWeight.SemiBold),
    titleSmall = text(14, 20, FontWeight.SemiBold),
    bodyLarge = text(16, 24, FontWeight.Normal),
    bodyMedium = text(14, 20, FontWeight.Normal),
    bodySmall = text(12, 16, FontWeight.Medium),
    labelLarge = text(16, 24, FontWeight.SemiBold),
    labelMedium = text(12, 16, FontWeight.Medium),
    labelSmall = text(12, 16, FontWeight.Medium),
  )

/** Leaning, narrow figures: the face of the app. */
object Numbers {
  val huge = number(228, 184, spacing = -4.5f)
  val large = number(80, 76, spacing = -0.8f)
  val medium = number(48, 48)
  val small = number(28, 28, FontWeight.SemiBold)
  val brand = number(32, 32)

  private fun number(
    size: Int,
    line: Int,
    weight: FontWeight = FontWeight.Bold,
    spacing: Float = 0f,
  ) =
    TextStyle(
      fontFamily = barlowCondensed,
      fontStyle = FontStyle.Italic,
      fontWeight = weight,
      fontSize = size.sp,
      lineHeight = line.sp,
      letterSpacing = spacing.sp,
    )
}

/** Every digit as wide as the next, for figures that keep changing on screen. */
fun TextStyle.steady(): TextStyle = copy(fontFeatureSettings = "tnum")
