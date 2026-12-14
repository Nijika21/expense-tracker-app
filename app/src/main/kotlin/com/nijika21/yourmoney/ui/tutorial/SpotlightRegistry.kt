package com.nijika21.yourmoney.ui.tutorial

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned

enum class SpotlightTarget {
    HOME_HERO,
    FAB_BUTTON,
    FAB_SHORTCUT_CARD,
    BOTTOM_NAV_BAR,
    RIWAYAT_FILTER,
    DOMPET_SAMAKAN,
}

/** Tracks root-relative bounds of spotlight-annotated targets for the interactive tutorial. */
@Stable
class SpotlightRegistry {
    private var rootCoords: LayoutCoordinates? = null
    private val rawCoords = mutableMapOf<SpotlightTarget, LayoutCoordinates>()
    val rects = mutableStateMapOf<SpotlightTarget, Rect>()

    fun updateRoot(coords: LayoutCoordinates) {
        rootCoords = coords
        if (!coords.isAttached) return
        for ((target, targetCoords) in rawCoords) {
            if (targetCoords.isAttached) {
                val bounds = coords.localBoundingBoxOf(targetCoords, clipBounds = true)
                if (!bounds.isEmpty && rects[target] != bounds) {
                    rects[target] = bounds
                }
            }
        }
    }

    fun updateTarget(target: SpotlightTarget, coords: LayoutCoordinates) {
        rawCoords[target] = coords
        val root = rootCoords
        if (root != null && root.isAttached && coords.isAttached) {
            val bounds = root.localBoundingBoxOf(coords, clipBounds = true)
            if (!bounds.isEmpty && rects[target] != bounds) {
                rects[target] = bounds
            }
        }
    }

    fun clear(target: SpotlightTarget) {
        rawCoords.remove(target)
        rects.remove(target)
    }
}

val LocalSpotlightRegistry = staticCompositionLocalOf<SpotlightRegistry?> { null }

/** Registers this composable's root-relative bounding box under [target]. */
fun Modifier.spotlightTarget(target: SpotlightTarget): Modifier = composed {
    val registry = LocalSpotlightRegistry.current ?: return@composed this
    DisposableEffect(registry, target) {
        onDispose { registry.clear(target) }
    }
    onGloballyPositioned { coords ->
        registry.updateTarget(target, coords)
    }
}
