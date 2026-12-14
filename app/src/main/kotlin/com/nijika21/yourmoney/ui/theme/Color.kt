package com.nijika21.yourmoney.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Dark-only semantic color palette calibrated from OKLCH tokens (`docs/DESIGN.md`).
 * Every color in the UI lives here — zero raw `Color(0x...)` literals in screens/components.
 */
@Immutable
data class YourMoneyColors(
    // Surface ramp, darkest -> lightest
    val background: Color,
    val surface: Color,
    val card: Color,
    val cardElevated: Color,
    val border: Color,
    val borderStrong: Color,

    // Text
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,

    // Accent & tactile ledges
    val accentLime: Color,
    val accentLimeInk: Color,
    val accentLimeLedge: Color,
    val tonalFace: Color,
    val tonalBorder: Color,
    val tonalLedge: Color,
    val accentTonalFace: Color,
    val accentTonalLedge: Color,
    val disabledFace: Color,
    val disabledInk: Color,
    val dangerLedge: Color,

    // Money semantics — direction is carried by Jenis, never sign.
    val masuk: Color,
    val masukInk: Color,
    val keluar: Color,
    val keluarInk: Color,
    val koreksi: Color,

    // Status
    val warning: Color,
    val danger: Color,
    val success: Color,

    // Pills, tracks & status dots
    val pillOtomatisBg: Color,
    val pillOtomatisTeks: Color,
    val pillManualBg: Color,
    val pillManualTeks: Color,
    val hintNonTunaiBg: Color,
    val hintNonTunaiTeks: Color,
    val minitrack: Color,
    val tunaiDot: Color,
    val dotBelumAktif: Color,
)

val YourMoneyDarkColors = YourMoneyColors(
    background = Color(0xFF0C0F17),      // oklch(17% 0.018 265)
    surface = Color(0xFF10141C),         // oklch(19% 0.018 265)
    card = Color(0xFF161B23),            // oklch(22% 0.018 265)
    cardElevated = Color(0xFF292E38),    // oklch(30% 0.02 265)
    border = Color(0xFF22262F),          // oklch(27% 0.018 265)
    borderStrong = Color(0xFF333842),    // oklch(34% 0.018 265)

    textPrimary = Color(0xFFF0F2F5),     // oklch(96% 0.005 265)
    textSecondary = Color(0xFF888C94),   // oklch(64% 0.012 265)
    textMuted = Color(0xFF777A82),       // oklch(58% 0.012 265)

    accentLime = Color(0xFFADE74E),      // oklch(86% 0.19 128)
    accentLimeInk = Color(0xFF162800),   // oklch(25% 0.07 130)
    accentLimeLedge = Color(0xFF73A325), // tactile 3D bottom ledge for lime
    tonalFace = Color(0xFF2E3646),       // crisp elevated slate button face
    tonalBorder = Color(0xFF424C61),     // crisp rim over card & canvas
    tonalLedge = Color(0xFF191E29),      // darker 3D bottom ledge
    accentTonalFace = Color(0xFF1E2E14), // crisp active chip fill
    accentTonalLedge = Color(0xFF4F7222),// active chip border/ledge
    disabledFace = Color(0xFF1B2029),    // unmistakable inactive state
    disabledInk = Color(0xFF5A606D),     // muted inactive label
    dangerLedge = Color(0xFFC4524B),     // tactile 3D bottom ledge for danger

    masuk = Color(0xFF5EE295),           // oklch(82% 0.16 155)
    masukInk = Color(0xFF002712),        // oklch(24% 0.06 155)
    keluar = Color(0xFFFF847C),          // oklch(76% 0.16 25)
    keluarInk = Color(0xFF310D0C),       // oklch(22% 0.06 25)
    koreksi = Color(0xFFC08BFF),

    warning = Color(0xFFFFB366),         // Golden Angle H2 (~52°) warm amber
    danger = Color(0xFFFF847C),          // same as keluar
    success = Color(0xFF5EE295),         // same as masuk

    pillOtomatisBg = Color(0xFF09311B),
    pillOtomatisTeks = Color(0xFF6CD092),
    pillManualBg = Color(0xFF3A2108),    // Golden Angle H2 dark amber surface
    pillManualTeks = Color(0xFFFFB366),  // unified with warning
    hintNonTunaiBg = Color(0xFF2C1806),
    hintNonTunaiTeks = Color(0xFFFFC588),
    minitrack = Color(0xFF10141C),       // unified with surface
    tunaiDot = Color(0xFFFFB366),        // unified with H2 warm amber
    dotBelumAktif = Color(0xFF333842),   // unified with borderStrong
)
