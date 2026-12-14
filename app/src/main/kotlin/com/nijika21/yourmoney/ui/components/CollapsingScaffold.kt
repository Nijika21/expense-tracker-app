package com.nijika21.yourmoney.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

/**
 * Scroll-driven collapse progress reader (`docs/DESIGN.md` Law #11).
 * Read inside `graphicsLayer` / `drawBehind` so scrolling triggers zero recompositions.
 */
@Stable
interface CollapseProgressSource {
    val scrollPx: Float
}

@Composable
fun rememberCollapseSource(listState: LazyListState): CollapseProgressSource =
    remember(listState) {
        object : CollapseProgressSource {
            override val scrollPx: Float
                get() = if (listState.firstVisibleItemIndex == 0) {
                    listState.firstVisibleItemScrollOffset.toFloat()
                } else {
                    Float.MAX_VALUE
                }
        }
    }

@Composable
fun rememberCollapseSource(scrollState: ScrollState): CollapseProgressSource =
    remember(scrollState) {
        object : CollapseProgressSource {
            override val scrollPx: Float
                get() = scrollState.value.toFloat()
        }
    }

val COLLAPSED_BAR_HEIGHT: Dp = 52.dp

/**
 * Unified collapsing-title screen scaffold (`docs/DESIGN.md` Law #11).
 *
 * Content scrolls edge-to-edge underneath the status bar while this pinned 52dp top
 * bar crossfades its backdrop (`0f -> 0.96f`), reveals a crisp 1dp bottom hairline,
 * and glides the compact docked title into view once the inline large title scrolls out.
 */
@Composable
fun CollapsingScreenScaffold(
    collapseSource: CollapseProgressSource,
    modifier: Modifier = Modifier,
    title: String = "",
    collapseRange: Dp = 56.dp,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    uncollapsedTitle: (@Composable () -> Unit)? = null,
    collapsedTitle: (@Composable () -> Unit)? = null,
    content: @Composable BoxScope.(topInsetPadding: Dp) -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val dimens = YourMoneyTheme.dimens
    val type = YourMoneyTheme.typography
    val density = LocalDensity.current
    val collapseRangePx = with(density) { collapseRange.toPx().coerceAtLeast(1f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        content(COLLAPSED_BAR_HEIGHT)

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .zIndex(1f)
                .drawBehind {
                    val p = (collapseSource.scrollPx / collapseRangePx).coerceIn(0f, 1f)
                    val bgAlpha = lerp(0f, 1f, (p / 0.35f).coerceIn(0f, 1f))
                    drawRect(colors.background.copy(alpha = bgAlpha))
                }
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(COLLAPSED_BAR_HEIGHT)
                    .padding(horizontal = dimens.gapM),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    Box(
                        modifier = Modifier
                            .size(dimens.touchTarget)
                            .semantics { contentDescription = "Kembali" }
                            .pressable(shape = YourMoneyTheme.shapes.controlCompact, onClick = onBack),
                        contentAlignment = Alignment.Center,
                    ) {
                        YmIcon(YourMoneyIcons.ArrowBack, tint = colors.textPrimary)
                    }
                } else {
                    Spacer(Modifier.size(dimens.gapS))
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = dimens.gapXs),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (uncollapsedTitle != null) {
                        Box(
                            modifier = Modifier.graphicsLayer {
                                val p = (collapseSource.scrollPx / collapseRangePx).coerceIn(0f, 1f)
                                val t = (1f - (p / 0.55f)).coerceIn(0f, 1f)
                                alpha = t
                                translationY = -(1f - t) * 4.dp.toPx()
                            },
                        ) {
                            uncollapsedTitle()
                        }
                    }

                    Box(
                        modifier = Modifier.graphicsLayer {
                            val p = (collapseSource.scrollPx / collapseRangePx).coerceIn(0f, 1f)
                            val t = ((p - 0.45f) / 0.55f).coerceIn(0f, 1f)
                            alpha = t
                            translationY = (1f - t) * 8.dp.toPx()
                        },
                    ) {
                        if (collapsedTitle != null) {
                            collapsedTitle()
                        } else if (title.isNotEmpty()) {
                            Text(
                                text = title,
                                style = type.rowTitle,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                trailing?.invoke()
            }

            Spacer(
                Modifier
                    .fillMaxWidth()
                    .height(dimens.hairline)
                    .graphicsLayer {
                        val p = (collapseSource.scrollPx / collapseRangePx).coerceIn(0f, 1f)
                        alpha = ((p - 0.55f) / 0.45f).coerceIn(0f, 1f)
                    }
                    .background(colors.border),
            )
        }
    }
}

/** Inline large title (24sp W800) that gently scales & fades as it docks into [CollapsingScreenScaffold]. */
@Composable
fun CollapsingLargeTitle(
    text: String,
    collapseSource: CollapseProgressSource,
    modifier: Modifier = Modifier,
    collapseRange: Dp = 56.dp,
) {
    val density = LocalDensity.current
    val collapseRangePx = with(density) { collapseRange.toPx().coerceAtLeast(1f) }
    Text(
        text = text,
        style = YourMoneyTheme.typography.screenTitle,
        color = YourMoneyTheme.colors.textPrimary,
        modifier = modifier.graphicsLayer {
            val p = (collapseSource.scrollPx / collapseRangePx).coerceIn(0f, 1f)
            val s = lerp(1f, 0.94f, p)
            scaleX = s
            scaleY = s
            transformOrigin = TransformOrigin(0f, 0.5f)
            alpha = 1f - ((p - 0.15f) / 0.65f).coerceIn(0f, 1f)
        },
    )
}
