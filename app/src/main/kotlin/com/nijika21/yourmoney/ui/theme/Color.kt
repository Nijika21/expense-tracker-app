package com.nijika21.yourmoney.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Design tokens, named to match the design handoff one-to-one (TDD §7).
 *
 * Values below are a deterministic oklch → sRGB conversion (Ottosson's OKLab
 * math: oklch → Oklab → linear sRGB via the OKLab/LMS matrices → sRGB gamma
 * companding) of the literal `oklch(L% C H)` triples in
 * `docs/design-handoff/Your Money App.dc.html` — the design bundle §7 asks
 * for, not a pixel-sampled or hand-eyeballed guess. Each token's source oklch
 * is in the comment beside it. Neutral-ramp roles were picked by grepping
 * frequency across all 14 screens in that file and taking the dominant value.
 *
 * `pindah` and `koreksi` have no source in the bundle — none of the 14
 * screens render a dedicated color for either (Pindah amounts render in
 * plain `textMuted`; the reconcile delta uses signed masuk/keluar). They stay
 * hand-built and provisional until a real design decision exists for them.
 */
@Immutable
data class YourMoneyColors(
    // surface ramp, darkest → lightest
    val background: Color,
    val surface: Color,
    val card: Color,
    val cardElevated: Color,
    val border: Color,
    val borderStrong: Color,

    // text
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,

    // accent
    val accentLime: Color,
    val accentLimeInk: Color,
    val accentLimeDim: Color,

    // money semantics — direction is carried by `jenis`, never by sign (§2.3),
    // so these are keyed to the semantic role, not to a positive/negative number.
    val masuk: Color,
    val keluar: Color,
    val pindah: Color,
    val koreksi: Color,

    // status
    val warning: Color,
    val danger: Color,
    val success: Color,

    // pills & tracks — the design's per-state surface/text pairs, added
    // in the §7 §1 redesign setup. Otomatis/manual are the two Home section
    // pills (01/07); Non-Tunai is the Catat 02b hint; minitrack is Catat's
    // Keluar/Masuk track surface; tunaiDot is the Dompet Tunai wallet dot.
    val pillOtomatisBg: Color,
    val pillOtomatisTeks: Color,
    val pillManualBg: Color,
    val pillManualTeks: Color,
    val hintNonTunaiBg: Color,
    val hintNonTunaiTeks: Color,
    val minitrack: Color,
    val tunaiDot: Color,
    /** A connected (non-Tunai) wallet before its first real notification lands
     * — distinct from [tunaiDot] (Tunai only) and [success] (proven live). */
    val dotBelumAktif: Color,
)

/**
 * The one palette. The app is dark-only by design — there is no light variant.
 *
 * Recalibrated 2026-08-09 from `Your Money App.dc.html`'s exact oklch tokens
 * (see the class doc above) — replaces both the original hand-built palette
 * and the same day's earlier pixel-sampling pass. `background` and `card`
 * happen to be byte-identical to that pixel-sampled pass, a good sign the
 * sampling instinct was right even before the exact source turned up.
 */
val YourMoneyDarkColors = YourMoneyColors(
    background = Color(0xFF0C0F17),    // oklch(17% 0.018 265)
    surface = Color(0xFF10141C),       // oklch(19% 0.018 265)
    card = Color(0xFF161B23),          // oklch(22% 0.018 265)
    cardElevated = Color(0xFF292E38),  // oklch(30% 0.02 265)
    border = Color(0xFF22262F),        // oklch(27% 0.018 265)
    borderStrong = Color(0xFF333842),  // oklch(34% 0.018 265)

    textPrimary = Color(0xFFF0F2F5),   // oklch(96% 0.005 265)
    textSecondary = Color(0xFF888C94), // oklch(64% 0.012 265)
    textMuted = Color(0xFF777A82),     // oklch(58% 0.012 265)

    accentLime = Color(0xFFADE74E),    // oklch(86% 0.19 128)
    accentLimeInk = Color(0xFF162800), // oklch(25% 0.07 130)
    accentLimeDim = Color(0xFFA5CE6F), // oklch(80% 0.13 128)

    masuk = Color(0xFF5EE295),         // oklch(82% 0.16 155)
    keluar = Color(0xFFFF847C),        // oklch(76% 0.16 25)
    pindah = Color(0xFF6FA8FF),        // no source in the bundle — provisional
    koreksi = Color(0xFFC08BFF),       // no source in the bundle — provisional

    warning = Color(0xFFFFB56F),       // oklch(84% 0.13 60)
    danger = Color(0xFFFF847C),        // oklch(76% 0.16 25), same as keluar
    success = Color(0xFF5EE295),       // oklch(82% 0.16 155), same as masuk

    pillOtomatisBg = Color(0xFF09311B),    // oklch(28% 0.06 155)
    pillOtomatisTeks = Color(0xFF6CD092),  // oklch(78% 0.13 155)
    pillManualBg = Color(0xFF472400),      // oklch(30% 0.07 60)
    pillManualTeks = Color(0xFFFFB56F),    // oklch(84% 0.13 60)
    hintNonTunaiBg = Color(0xFF301904),    // oklch(24% 0.05 60)
    hintNonTunaiTeks = Color(0xFFFFC68C),  // oklch(88% 0.11 60)
    minitrack = Color(0xFF0E121A),         // oklch(18% 0.018 265)
    tunaiDot = Color(0xFFF5AE39),          // oklch(80% 0.15 75)
    dotBelumAktif = Color(0xFF333842),     // = borderStrong, no source in the bundle — new state
)
