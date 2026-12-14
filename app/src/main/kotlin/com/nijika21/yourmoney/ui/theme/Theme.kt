package com.nijika21.yourmoney.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

val LocalYourMoneyColors: ProvidableCompositionLocal<YourMoneyColors> =
    staticCompositionLocalOf { YourMoneyDarkColors }

val LocalYourMoneyTypography: ProvidableCompositionLocal<YourMoneyTypography> =
    staticCompositionLocalOf { YourMoneyDefaultTypography }

val LocalYourMoneyDimens: ProvidableCompositionLocal<YourMoneyDimens> =
    staticCompositionLocalOf { YourMoneyDefaultDimens }

val LocalYourMoneyShapes: ProvidableCompositionLocal<YourMoneyShapes> =
    staticCompositionLocalOf { YourMoneyDefaultShapes }

/**
 * Dark-only theme root (`docs/DESIGN.md`).
 *
 * Proportional density scaling is computed on `shortestWidthDp` and clamped to
 * `[1.0f, 1.12f]` so 48dp touch targets never shrink on 360dp phones and rotating
 * to landscape never explodes UI scale.
 */
@Composable
fun YourMoneyTheme(content: @Composable () -> Unit) {
    val config = LocalConfiguration.current
    val shortestWidthDp = minOf(config.screenWidthDp, config.screenHeightDp)
    val densityScale = (shortestWidthDp / 390f).coerceIn(1.0f, 1.12f)
    val baseDensity = LocalDensity.current
    val haptics = rememberYourMoneyHaptics()

    CompositionLocalProvider(
        LocalDensity provides Density(
            density = baseDensity.density * densityScale,
            fontScale = baseDensity.fontScale,
        ),
        LocalYourMoneyColors provides YourMoneyDarkColors,
        LocalYourMoneyTypography provides YourMoneyDefaultTypography,
        LocalYourMoneyDimens provides YourMoneyDefaultDimens,
        LocalYourMoneyShapes provides YourMoneyDefaultShapes,
        LocalYourMoneyHaptics provides haptics,
        content = content,
    )
}

object YourMoneyTheme {
    val colors: YourMoneyColors
        @Composable @ReadOnlyComposable get() = LocalYourMoneyColors.current

    val typography: YourMoneyTypography
        @Composable @ReadOnlyComposable get() = LocalYourMoneyTypography.current

    val dimens: YourMoneyDimens
        @Composable @ReadOnlyComposable get() = LocalYourMoneyDimens.current

    val shapes: YourMoneyShapes
        @Composable @ReadOnlyComposable get() = LocalYourMoneyShapes.current

    val haptics: YourMoneyHaptics
        @Composable @ReadOnlyComposable get() = LocalYourMoneyHaptics.current
}
