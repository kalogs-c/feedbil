package com.kalogsc.feedbil.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.kalogsc.feedbil.R

private const val SHARP_AXIS = "SHRP"
private const val SHARP_DISPLAY = 100f
private const val SOFT_BODY = 0f
private const val TABULAR_FIGURES = "tnum"

// Geologica is bundled so the theme works offline. Display roles use its
// sharpened corners; body roles keep the softer default corners for legibility.
@OptIn(ExperimentalTextApi::class)
private fun geologica(weight: FontWeight, sharpness: Float): Font = Font(
    resId = R.font.geologica_variable,
    weight = weight,
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight.weight),
        FontVariation.Setting(SHARP_AXIS, sharpness),
    ),
)

private val DisplayFamily = FontFamily(
    geologica(FontWeight.Light, SHARP_DISPLAY),
    geologica(FontWeight.Normal, SHARP_DISPLAY),
    geologica(FontWeight.Medium, SHARP_DISPLAY),
    geologica(FontWeight.SemiBold, SHARP_DISPLAY),
    geologica(FontWeight.Bold, SHARP_DISPLAY),
)

private val BodyFamily = FontFamily(
    geologica(FontWeight.Light, SOFT_BODY),
    geologica(FontWeight.Normal, SOFT_BODY),
    geologica(FontWeight.Medium, SOFT_BODY),
    geologica(FontWeight.SemiBold, SOFT_BODY),
    geologica(FontWeight.Bold, SOFT_BODY),
)

private fun vantageStyle(
    sizeSp: Int,
    lineHeightSp: Int,
    weight: FontWeight,
    family: FontFamily,
    letterSpacingSp: Float = 0f,
) = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = sizeSp.sp,
    lineHeight = lineHeightSp.sp,
    letterSpacing = letterSpacingSp.sp,
    fontFeatureSettings = TABULAR_FIGURES,
)

/** Vantage type scale: light, tight display text with a sturdier reading body. */
val Typography = Typography(
    displayLarge = vantageStyle(57, 60, FontWeight.Light, DisplayFamily, -2.00f),
    displayMedium = vantageStyle(45, 48, FontWeight.Light, DisplayFamily, -1.58f),
    displaySmall = vantageStyle(36, 40, FontWeight.Light, DisplayFamily, -1.26f),
    headlineLarge = vantageStyle(32, 36, FontWeight.Light, DisplayFamily, -1.12f),
    headlineMedium = vantageStyle(28, 32, FontWeight.Light, DisplayFamily, -0.98f),
    headlineSmall = vantageStyle(24, 28, FontWeight.Light, DisplayFamily, -0.84f),
    titleLarge = vantageStyle(22, 28, FontWeight.Normal, DisplayFamily, -0.44f),
    titleMedium = vantageStyle(16, 22, FontWeight.Normal, DisplayFamily, -0.16f),
    titleSmall = vantageStyle(14, 20, FontWeight.Normal, DisplayFamily),
    bodyLarge = vantageStyle(16, 24, FontWeight.Normal, BodyFamily),
    bodyMedium = vantageStyle(14, 21, FontWeight.Normal, BodyFamily),
    bodySmall = vantageStyle(12, 17, FontWeight.Normal, BodyFamily),
    labelLarge = vantageStyle(14, 20, FontWeight.Normal, BodyFamily),
    labelMedium = vantageStyle(12, 16, FontWeight.Normal, BodyFamily),
    labelSmall = vantageStyle(11, 16, FontWeight.Normal, BodyFamily),
)
