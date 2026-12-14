package com.nijika21.yourmoney.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nijika21.yourmoney.R

@OptIn(ExperimentalTextApi::class)
private fun pjs(weight: FontWeight): Font = Font(
    resId = R.font.plus_jakarta_sans_variable,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

private val AppFontFamily = FontFamily(
    pjs(FontWeight.W400),
    pjs(FontWeight.W500),
    pjs(FontWeight.W600),
    pjs(FontWeight.W700),
    pjs(FontWeight.W800),
)

private const val TABULAR = "tnum"

/**
 * Strict 3-Size-Max typography (`docs/DESIGN.md` Law #2).
 *
 * Only 4 integer sizes exist globally: **12 / 16 / 24 / 40 sp**.
 * `40.sp` (Hero: Home & Catat) and `24.sp` (Title: non-Hero screens, sheets, dialogs)
 * are mutually exclusive per screen, guaranteeing at most 3 distinct font sizes
 * visible on any screen. Hierarchy is carried by weight, color, case, and `tnum`.
 */
@Immutable
data class YourMoneyTypography(
    // Tier 1: Hero — 40.sp / 48.sp (Home balance & Catat nominal only)
    val displayMoney: TextStyle,
    val catatMoney: TextStyle,

    // Tier 2: Title — 24.sp / 32.sp (Screen titles, sheet headers & amounts)
    val screenTitle: TextStyle,
    val titleMoney: TextStyle,

    // Tier 3: Body / UI — 16.sp / 20.sp (prose: 24.sp)
    val statMoney: TextStyle,
    val bodyMoney: TextStyle,
    val button: TextStyle,
    val rowTitle: TextStyle,
    val segment: TextStyle,
    val label: TextStyle,
    val body: TextStyle,

    // Tier 4: Meta — 12.sp / 16.sp
    val sectionTitle: TextStyle,
    val statLabel: TextStyle,
    val heroLabel: TextStyle,
    val pillLabel: TextStyle,
    val rowMeta: TextStyle,
    val caption: TextStyle,
)

private val HeroMoneyStyle = TextStyle(
    fontFamily = AppFontFamily,
    fontWeight = FontWeight.W800,
    fontSize = 40.sp,
    lineHeight = 48.sp,
    letterSpacing = (-0.03f).em,
    fontFeatureSettings = TABULAR,
)

val YourMoneyDefaultTypography = YourMoneyTypography(
    displayMoney = HeroMoneyStyle,
    catatMoney = HeroMoneyStyle,
    screenTitle = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W800,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.02f).em,
    ),
    titleMoney = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W700,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.02f).em,
        fontFeatureSettings = TABULAR,
    ),
    statMoney = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W800,
        fontSize = 16.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = TABULAR,
    ),
    bodyMoney = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W700,
        fontSize = 16.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = TABULAR,
    ),
    button = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W700,
        fontSize = 16.sp,
        lineHeight = 20.sp,
    ),
    rowTitle = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W600,
        fontSize = 16.sp,
        lineHeight = 20.sp,
    ),
    segment = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W600,
        fontSize = 16.sp,
        lineHeight = 20.sp,
    ),
    label = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W500,
        fontSize = 16.sp,
        lineHeight = 20.sp,
    ),
    body = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W400,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    sectionTitle = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W700,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.06f.em,
    ),
    statLabel = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W600,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.06f.em,
    ),
    heroLabel = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W600,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.02f.em,
    ),
    pillLabel = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W600,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    rowMeta = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W500,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    caption = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W500,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)
