package com.nijika21.yourmoney.ui.icons

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Unified custom vector icon set (`docs/DESIGN.md` Law #8).
 *
 * Every icon shares one 24×24 optical grid (`20u` live area, `1.9f` round stroke,
 * `StrokeCap.Round`, `StrokeJoin.Round`) and is built once as a cached `ImageVector`
 * singleton — zero per-frame `Path` allocations and zero `material-icons` APK bloat.
 */
object YourMoneyIcons {

    private const val STROKE = 1.9f

    private fun strokeIcon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(block).build()

    private fun ImageVector.Builder.strokePath(
        strokeWidth: Float = STROKE,
        block: PathBuilder.() -> Unit,
    ) {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }

    val ArrowBack: ImageVector by lazy {
        strokeIcon("ArrowBack") {
            strokePath {
                moveTo(19f, 12f)
                lineTo(5f, 12f)
                moveTo(11.5f, 5.5f)
                lineTo(5f, 12f)
                lineTo(11.5f, 18.5f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        strokeIcon("ChevronRight") {
            strokePath {
                moveTo(9.5f, 6.5f)
                lineTo(15f, 12f)
                lineTo(9.5f, 17.5f)
            }
        }
    }

    val Check: ImageVector by lazy {
        strokeIcon("Check") {
            strokePath {
                moveTo(5.5f, 12.5f)
                lineTo(10f, 17f)
                lineTo(18.5f, 7.5f)
            }
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("Close") {
            strokePath {
                moveTo(6.5f, 6.5f)
                lineTo(17.5f, 17.5f)
                moveTo(17.5f, 6.5f)
                lineTo(6.5f, 17.5f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        strokeIcon("Plus") {
            strokePath(strokeWidth = 2.2f) {
                moveTo(12f, 5.5f)
                lineTo(12f, 18.5f)
                moveTo(5.5f, 12f)
                lineTo(18.5f, 12f)
            }
        }
    }

    val Minus: ImageVector by lazy {
        strokeIcon("Minus") {
            strokePath(strokeWidth = 2.2f) {
                moveTo(5.5f, 12f)
                lineTo(18.5f, 12f)
            }
        }
    }

    val Bell: ImageVector by lazy {
        strokeIcon("Bell") {
            strokePath {
                moveTo(6f, 16f)
                lineTo(18f, 16f)
                curveTo(16.9f, 14.8f, 16.5f, 13.4f, 16.5f, 11f)
                curveTo(16.5f, 8.2f, 14.5f, 6f, 12f, 6f)
                curveTo(9.5f, 6f, 7.5f, 8.2f, 7.5f, 11f)
                curveTo(7.5f, 13.4f, 7.1f, 14.8f, 6f, 16f)
                close()
                moveTo(10f, 19f)
                curveTo(10.5f, 20f, 11.2f, 20.5f, 12f, 20.5f)
                curveTo(12.8f, 20.5f, 13.5f, 20f, 14f, 19f)
                moveTo(12f, 4f)
                lineTo(12f, 6f)
            }
        }
    }

    val Clock: ImageVector by lazy {
        strokeIcon("Clock") {
            strokePath {
                moveTo(20.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, true, true, 3.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, true, true, 20.5f, 12f)
                moveTo(12f, 7.5f)
                lineTo(12f, 12f)
                lineTo(15.2f, 13.8f)
            }
        }
    }

    val Wallet: ImageVector by lazy {
        strokeIcon("Wallet") {
            strokePath {
                moveTo(4f, 8.5f)
                curveTo(4f, 7.1f, 5.1f, 6f, 6.5f, 6f)
                lineTo(17.5f, 6f)
                curveTo(18.9f, 6f, 20f, 7.1f, 20f, 8.5f)
                lineTo(20f, 16.5f)
                curveTo(20f, 17.9f, 18.9f, 19f, 17.5f, 19f)
                lineTo(6.5f, 19f)
                curveTo(5.1f, 19f, 4f, 17.9f, 4f, 16.5f)
                close()
                moveTo(20f, 10.5f)
                lineTo(16f, 10.5f)
                curveTo(14.9f, 10.5f, 14f, 11.4f, 14f, 12.5f)
                curveTo(14f, 13.6f, 14.9f, 14.5f, 16f, 14.5f)
                lineTo(20f, 14.5f)
            }
        }
    }

    val CardPay: ImageVector by lazy {
        strokeIcon("CardPay") {
            strokePath {
                moveTo(3.5f, 8.5f)
                curveTo(3.5f, 7.1f, 4.6f, 6f, 6f, 6f)
                lineTo(18f, 6f)
                curveTo(19.4f, 6f, 20.5f, 7.1f, 20.5f, 8.5f)
                lineTo(20.5f, 15.5f)
                curveTo(20.5f, 16.9f, 19.4f, 18f, 18f, 18f)
                lineTo(6f, 18f)
                curveTo(4.6f, 18f, 3.5f, 16.9f, 3.5f, 15.5f)
                close()
                moveTo(3.5f, 10f)
                lineTo(20.5f, 10f)
                moveTo(7f, 14.5f)
                lineTo(10.5f, 14.5f)
            }
        }
    }

    val ArrowDownLeft: ImageVector by lazy {
        strokeIcon("ArrowDownLeft") {
            strokePath {
                moveTo(17.5f, 6.5f)
                lineTo(6.5f, 17.5f)
                moveTo(15f, 17.5f)
                lineTo(6.5f, 17.5f)
                lineTo(6.5f, 9f)
            }
        }
    }

    val Swap: ImageVector by lazy {
        strokeIcon("Swap") {
            strokePath {
                moveTo(4.5f, 9f)
                lineTo(19.5f, 9f)
                moveTo(15.5f, 5f)
                lineTo(19.5f, 9f)
                lineTo(15.5f, 13f)
                moveTo(19.5f, 15f)
                lineTo(4.5f, 15f)
                moveTo(8.5f, 11f)
                lineTo(4.5f, 15f)
                lineTo(8.5f, 19f)
            }
        }
    }

    val ScaleBalance: ImageVector by lazy {
        strokeIcon("ScaleBalance") {
            strokePath {
                moveTo(4.5f, 9.5f)
                lineTo(19.5f, 9.5f)
                moveTo(12f, 5f)
                lineTo(12f, 19f)
                moveTo(8f, 19f)
                lineTo(16f, 19f)
                moveTo(6.5f, 9.5f)
                lineTo(4.5f, 14.5f)
                lineTo(8.5f, 14.5f)
                close()
                moveTo(17.5f, 9.5f)
                lineTo(15.5f, 14.5f)
                lineTo(19.5f, 14.5f)
                close()
            }
        }
    }

    val Sliders: ImageVector by lazy {
        strokeIcon("Sliders") {
            strokePath {
                moveTo(4f, 8.5f)
                lineTo(9f, 8.5f)
                moveTo(13f, 8.5f)
                lineTo(20f, 8.5f)
                moveTo(13f, 8.5f)
                arcTo(2f, 2f, 0f, true, true, 9f, 8.5f)
                arcTo(2f, 2f, 0f, true, true, 13f, 8.5f)
                moveTo(4f, 15.5f)
                lineTo(12f, 15.5f)
                moveTo(16f, 15.5f)
                lineTo(20f, 15.5f)
                moveTo(16f, 15.5f)
                arcTo(2f, 2f, 0f, true, true, 12f, 15.5f)
                arcTo(2f, 2f, 0f, true, true, 16f, 15.5f)
            }
        }
    }

    val Activity: ImageVector by lazy {
        strokeIcon("Activity") {
            strokePath {
                moveTo(3.5f, 12.5f)
                lineTo(7.5f, 12.5f)
                lineTo(10f, 6.5f)
                lineTo(14f, 17.5f)
                lineTo(16.5f, 12.5f)
                lineTo(20.5f, 12.5f)
            }
        }
    }

    val Trash: ImageVector by lazy {
        strokeIcon("Trash") {
            strokePath {
                moveTo(4.5f, 7f)
                lineTo(19.5f, 7f)
                moveTo(9.5f, 7f)
                lineTo(10f, 4.5f)
                lineTo(14f, 4.5f)
                lineTo(14.5f, 7f)
                moveTo(7f, 7f)
                lineTo(8f, 19f)
                curveTo(8.1f, 19.8f, 8.7f, 20.5f, 9.5f, 20.5f)
                lineTo(14.5f, 20.5f)
                curveTo(15.3f, 20.5f, 15.9f, 19.8f, 16f, 19f)
                lineTo(17f, 7f)
            }
        }
    }

    val ListCheck: ImageVector by lazy {
        strokeIcon("ListCheck") {
            strokePath {
                moveTo(4.5f, 7.5f)
                lineTo(6.5f, 9.5f)
                lineTo(9.5f, 6f)
                moveTo(12.5f, 8f)
                lineTo(19.5f, 8f)
                moveTo(4.5f, 15.5f)
                lineTo(6.5f, 17.5f)
                lineTo(9.5f, 14f)
                moveTo(12.5f, 16f)
                lineTo(19.5f, 16f)
            }
        }
    }
}

@Composable
fun YmIcon(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    Image(
        painter = rememberVectorPainter(icon),
        contentDescription = null,
        colorFilter = ColorFilter.tint(tint),
        modifier = modifier.size(size),
    )
}
