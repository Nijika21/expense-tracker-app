package com.nijika21.yourmoney.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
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
 * The app's theme. Material 3 is a base only (TDD §7): we deliberately do not
 * adopt `MaterialTheme.colorScheme`, because its naming does not match the
 * design's token set and the translation layer would be pure noise. Screens
 * read [YourMoneyTheme] instead.
 *
 * The density override is proportional fidelity (§7 §1): the design is drawn
 * on a 390dp-wide canvas, so dp/sp tokens are defined as if the phone were
 * 390dp wide. Overriding `LocalDensity` by `screenWidthDp / 390f` makes a
 * design token render at the same visual weight on any device — the hero is
 * still 40 design-px worth of presence on a 411dp screen, not 40 real dp that
 * would shrink relative to the device.
 */
@Composable
fun YourMoneyTheme(content: @Composable () -> Unit) {
    val densityScale = LocalConfiguration.current.screenWidthDp / 390f
    val baseDensity = LocalDensity.current

    CompositionLocalProvider(
        LocalDensity provides Density(
            density = baseDensity.density * densityScale,
            fontScale = baseDensity.fontScale,
        ),
        LocalYourMoneyColors provides YourMoneyDarkColors,
        LocalYourMoneyTypography provides YourMoneyDefaultTypography,
        LocalYourMoneyDimens provides YourMoneyDefaultDimens,
        LocalYourMoneyShapes provides YourMoneyDefaultShapes,
        content = content,
    )
}

/** Accessor object, so call sites read `YourMoneyTheme.colors.accentLime`. */
object YourMoneyTheme {
    val colors: YourMoneyColors
        @Composable @ReadOnlyComposable get() = LocalYourMoneyColors.current

    val typography: YourMoneyTypography
        @Composable @ReadOnlyComposable get() = LocalYourMoneyTypography.current

    val dimens: YourMoneyDimens
        @Composable @ReadOnlyComposable get() = LocalYourMoneyDimens.current

    val shapes: YourMoneyShapes
        @Composable @ReadOnlyComposable get() = LocalYourMoneyShapes.current
}

/** Convenience for the common "body text in the muted colour" pairing. */
@Composable
@ReadOnlyComposable
fun mutedBody(): TextStyle =
    YourMoneyTheme.typography.body.copy(color = YourMoneyTheme.colors.textMuted)
