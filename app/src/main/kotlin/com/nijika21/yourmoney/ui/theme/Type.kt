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

/**
 * Plus Jakarta Sans, bundled as the variable .ttf (`res/font/`). The design
 * names one family and weights 500/600/700/800 only — no italic, no fallback
 * to the system sans (an offline cold start is a requirement, so the runtime
 * google-fonts downloader is deliberately not used).
 *
 * Each weight is registered as its own `Font` carrying the matching `wght`
 * variation. A bare single `Font(...)` gives Compose nothing to map a requested
 * weight onto — it falls back to synthetic bolding, which reads thin and off
 * next to real weight masters. Selecting the variable font's true instances is
 * what makes the 800 hero and 700 figures actually render bold on device.
 */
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

/**
 * `tnum` on every money glyph (§7). Without it, digits change width as the
 * amount changes and every column in Riwayat/Dompet jitters while scrolling.
 */
private const val TABULAR = "tnum"

@Immutable
data class YourMoneyTypography(
    /** Hero total, 40/800, −0.03em tracking. */
    val displayMoney: TextStyle,
    /** Catat nominal, 46/800. */
    val catatMoney: TextStyle,
    /** Headline inside notifications/setup cards, 22/700. */
    val titleMoney: TextStyle,
    /** Screen title (Riwayat, Dompet, Pengaturan), 26/800, −0.02em. */
    val screenTitle: TextStyle,
    /** Stat figure (Masuk/Keluar cards), 19/700. */
    val statMoney: TextStyle,
    /** Row amount / wallet balance, 15/700. */
    val bodyMoney: TextStyle,
    /** Row title, 15/600. */
    val rowTitle: TextStyle,
    /** Row meta line, 12/500. */
    val rowMeta: TextStyle,
    /** Plain body copy, 15/400. */
    val body: TextStyle,
    /** Form label, 14/500. */
    val label: TextStyle,
    /** Small tracked label ("Perkiraan total"), 12/600, +0.02em. */
    val heroLabel: TextStyle,
    /** Stat card label (MASUK / KELUAR), 11/600 uppercase, +0.06em. */
    val statLabel: TextStyle,
    /** Pill tag ("otomatis" / "manual"), 11/600, sentence case. */
    val pillLabel: TextStyle,
    /** Section header (ONLINE / TUNAI), 11.5/700 uppercase, +0.08em. */
    val sectionTitle: TextStyle,
    /** Segmented track / minitrack text, 13.5/600. */
    val segment: TextStyle,
    /** Main button, 15.5/700. */
    val button: TextStyle,
    /** Caption / footnote, 12.5/500, 1.6 line. */
    val caption: TextStyle,
)

val YourMoneyDefaultTypography = YourMoneyTypography(
    displayMoney = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W800,
        fontSize = 40.sp,
        lineHeight = 46.sp,
        letterSpacing = (-0.03f).em,
        fontFeatureSettings = TABULAR,
    ),
    catatMoney = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W800,
        fontSize = 46.sp,
        lineHeight = 52.sp,
        letterSpacing = (-0.03f).em,
        fontFeatureSettings = TABULAR,
    ),
    titleMoney = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W700,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.02f).em,
        fontFeatureSettings = TABULAR,
    ),
    screenTitle = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W800,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.02f).em,
    ),
    statMoney = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W700,
        fontSize = 19.sp,
        lineHeight = 24.sp,
        fontFeatureSettings = TABULAR,
    ),
    bodyMoney = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W700,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = TABULAR,
    ),
    rowTitle = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W600,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    rowMeta = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W500,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    body = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W400,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    label = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W500,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    heroLabel = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W600,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.02f.em,
    ),
    statLabel = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W600,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.06f.em,
    ),
    pillLabel = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W600,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
    sectionTitle = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W700,
        fontSize = 11.5f.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.08f.em,
    ),
    segment = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W600,
        fontSize = 13.5f.sp,
        lineHeight = 18.sp,
    ),
    button = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W700,
        fontSize = 15.5f.sp,
        lineHeight = 20.sp,
    ),
    caption = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.W500,
        fontSize = 12.5f.sp,
        lineHeight = 20.sp,
    ),
)