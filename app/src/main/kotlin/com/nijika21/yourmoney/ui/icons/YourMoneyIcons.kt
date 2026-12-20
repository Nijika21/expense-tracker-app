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

    val ChevronLeft: ImageVector by lazy {
        strokeIcon("ChevronLeft") {
            strokePath {
                moveTo(14.5f, 6.5f)
                lineTo(9f, 12f)
                lineTo(14.5f, 17.5f)
            }
        }
    }

    val Search: ImageVector by lazy {
        strokeIcon("Search") {
            strokePath {
                moveTo(17.5f, 11f)
                arcTo(6.5f, 6.5f, 0f, true, true, 4.5f, 11f)
                arcTo(6.5f, 6.5f, 0f, true, true, 17.5f, 11f)
                moveTo(16f, 16f)
                lineTo(20f, 20f)
            }
        }
    }

    val FileText: ImageVector by lazy {
        strokeIcon("FileText") {
            strokePath {
                moveTo(7f, 4f)
                lineTo(14f, 4f)
                lineTo(18.5f, 8.5f)
                lineTo(18.5f, 18.5f)
                curveTo(18.5f, 19.6f, 17.6f, 20.5f, 16.5f, 20.5f)
                lineTo(7.5f, 20.5f)
                curveTo(6.4f, 20.5f, 5.5f, 19.6f, 5.5f, 18.5f)
                lineTo(5.5f, 5.5f)
                curveTo(5.5f, 4.6f, 6.1f, 4f, 7f, 4f)
                close()
                moveTo(14f, 4f)
                lineTo(14f, 8.5f)
                lineTo(18.5f, 8.5f)
                moveTo(9f, 13f)
                lineTo(15f, 13f)
                moveTo(9f, 16.5f)
                lineTo(13.5f, 16.5f)
            }
        }
    }

    val Lock: ImageVector by lazy {
        strokeIcon("Lock") {
            strokePath {
                moveTo(7f, 11f)
                lineTo(17f, 11f)
                curveTo(18.1f, 11f, 19f, 11.9f, 19f, 13f)
                lineTo(19f, 18f)
                curveTo(19f, 19.1f, 18.1f, 20f, 17f, 20f)
                lineTo(7f, 20f)
                curveTo(5.9f, 20f, 5f, 19.1f, 5f, 18f)
                lineTo(5f, 13f)
                curveTo(5f, 11.9f, 5.9f, 11f, 7f, 11f)
                close()
                moveTo(8.5f, 11f)
                lineTo(8.5f, 8f)
                curveTo(8.5f, 6f, 10f, 4.5f, 12f, 4.5f)
                curveTo(14f, 4.5f, 15.5f, 6f, 15.5f, 8f)
                lineTo(15.5f, 11f)
            }
        }
    }

    val Shield: ImageVector by lazy {
        strokeIcon("Shield") {
            strokePath {
                moveTo(12f, 4f)
                lineTo(19f, 7f)
                lineTo(19f, 12.2f)
                curveTo(19f, 16.2f, 15.9f, 19.1f, 12f, 20.5f)
                curveTo(8.1f, 19.1f, 5f, 16.2f, 5f, 12.2f)
                lineTo(5f, 7f)
                close()
                moveTo(9.2f, 12.2f)
                lineTo(11.1f, 14.1f)
                lineTo(15f, 10.2f)
            }
        }
    }

    val Fingerprint: ImageVector by lazy {
        strokeIcon("Fingerprint") {
            strokePath {
                moveTo(7.5f, 7.2f)
                curveTo(8.7f, 5.8f, 10.3f, 5f, 12f, 5f)
                curveTo(15.3f, 5f, 18f, 7.7f, 18f, 11f)
                lineTo(18f, 14.5f)
                moveTo(6f, 11f)
                lineTo(6f, 14.5f)
                moveTo(9f, 11f)
                curveTo(9f, 9.3f, 10.3f, 8f, 12f, 8f)
                curveTo(13.7f, 8f, 15f, 9.3f, 15f, 11f)
                lineTo(15f, 16.5f)
                moveTo(9f, 14.5f)
                lineTo(9f, 17.5f)
                moveTo(12f, 11f)
                lineTo(12f, 19f)
            }
        }
    }

    val Backspace: ImageVector by lazy {
        strokeIcon("Backspace") {
            strokePath {
                moveTo(9.5f, 6.5f)
                lineTo(18.5f, 6.5f)
                curveTo(19.6f, 6.5f, 20.5f, 7.4f, 20.5f, 8.5f)
                lineTo(20.5f, 15.5f)
                curveTo(20.5f, 16.6f, 19.6f, 17.5f, 18.5f, 17.5f)
                lineTo(9.5f, 17.5f)
                lineTo(4.5f, 12f)
                close()
                moveTo(12.2f, 9.8f)
                lineTo(16.6f, 14.2f)
                moveTo(16.6f, 9.8f)
                lineTo(12.2f, 14.2f)
            }
        }
    }

    val Download: ImageVector by lazy {
        strokeIcon("Download") {
            strokePath {
                moveTo(12f, 4.5f)
                lineTo(12f, 15f)
                moveTo(8f, 11f)
                lineTo(12f, 15f)
                lineTo(16f, 11f)
                moveTo(5.5f, 17.5f)
                lineTo(5.5f, 18.5f)
                curveTo(5.5f, 19.3f, 6.2f, 20f, 7f, 20f)
                lineTo(17f, 20f)
                curveTo(17.8f, 20f, 18.5f, 19.3f, 18.5f, 18.5f)
                lineTo(18.5f, 17.5f)
            }
        }
    }

    val Upload: ImageVector by lazy {
        strokeIcon("Upload") {
            strokePath {
                moveTo(12f, 15f)
                lineTo(12f, 4.5f)
                moveTo(8f, 8.5f)
                lineTo(12f, 4.5f)
                lineTo(16f, 8.5f)
                moveTo(5.5f, 17.5f)
                lineTo(5.5f, 18.5f)
                curveTo(5.5f, 19.3f, 6.2f, 20f, 7f, 20f)
                lineTo(17f, 20f)
                curveTo(17.8f, 20f, 18.5f, 19.3f, 18.5f, 18.5f)
                lineTo(18.5f, 17.5f)
            }
        }
    }

    val Battery: ImageVector by lazy {
        strokeIcon("Battery") {
            strokePath {
                moveTo(5.5f, 8f)
                lineTo(16.5f, 8f)
                curveTo(17.6f, 8f, 18.5f, 8.9f, 18.5f, 10f)
                lineTo(18.5f, 14f)
                curveTo(18.5f, 15.1f, 17.6f, 16f, 16.5f, 16f)
                lineTo(5.5f, 16f)
                curveTo(4.4f, 16f, 3.5f, 15.1f, 3.5f, 14f)
                lineTo(3.5f, 10f)
                curveTo(3.5f, 8.9f, 4.4f, 8f, 5.5f, 8f)
                close()
                moveTo(21f, 10.5f)
                lineTo(21f, 13.5f)
            }
        }
    }

    val Sliders: ImageVector by lazy {
        strokeIcon("Sliders") {
            strokePath {
                moveTo(4f, 8f)
                lineTo(13f, 8f)
                moveTo(17f, 8f)
                lineTo(20f, 8f)
                moveTo(17f, 8f)
                arcTo(2f, 2f, 0f, true, true, 13f, 8f)
                arcTo(2f, 2f, 0f, true, true, 17f, 8f)
                moveTo(4f, 16f)
                lineTo(7f, 16f)
                moveTo(11f, 16f)
                lineTo(20f, 16f)
                moveTo(11f, 16f)
                arcTo(2f, 2f, 0f, true, true, 7f, 16f)
                arcTo(2f, 2f, 0f, true, true, 11f, 16f)
            }
        }
    }

    val Compass: ImageVector by lazy {
        strokeIcon("Compass") {
            strokePath {
                moveTo(20.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, true, true, 3.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, true, true, 20.5f, 12f)
                moveTo(15.2f, 8.8f)
                lineTo(13.2f, 13.2f)
                lineTo(8.8f, 15.2f)
                lineTo(10.8f, 10.8f)
                close()
            }
        }
    }

    val Eye: ImageVector by lazy {
        strokeIcon("Eye") {
            strokePath {
                moveTo(3f, 12f)
                curveTo(5.5f, 7.8f, 8.5f, 6f, 12f, 6f)
                curveTo(15.5f, 6f, 18.5f, 7.8f, 21f, 12f)
                curveTo(18.5f, 16.2f, 15.5f, 18f, 12f, 18f)
                curveTo(8.5f, 18f, 5.5f, 16.2f, 3f, 12f)
                close()
                moveTo(14.5f, 12f)
                arcTo(2.5f, 2.5f, 0f, true, true, 9.5f, 12f)
                arcTo(2.5f, 2.5f, 0f, true, true, 14.5f, 12f)
            }
        }
    }

    val EyeOff: ImageVector by lazy {
        strokeIcon("EyeOff") {
            strokePath {
                moveTo(3.5f, 12f)
                curveTo(5.8f, 8f, 8.8f, 6.2f, 12f, 6.2f)
                curveTo(15.2f, 6.2f, 18.2f, 8f, 20.5f, 12f)
                curveTo(18.2f, 16f, 15.2f, 17.8f, 12f, 17.8f)
                curveTo(8.8f, 17.8f, 5.8f, 16f, 3.5f, 12f)
                close()
                moveTo(4.5f, 4.5f)
                lineTo(19.5f, 19.5f)
            }
        }
    }

    val Edit: ImageVector by lazy {
        strokeIcon("Edit") {
            strokePath {
                moveTo(4f, 20f)
                lineTo(5f, 15.5f)
                lineTo(15.5f, 5f)
                curveTo(16.3f, 4.2f, 17.6f, 4.2f, 18.4f, 5f)
                lineTo(19f, 5.6f)
                curveTo(19.8f, 6.4f, 19.8f, 7.7f, 19f, 8.5f)
                lineTo(8.5f, 19f)
                close()
                moveTo(13.5f, 7f)
                lineTo(17f, 10.5f)
            }
        }
    }

    val Tag: ImageVector by lazy {
        strokeIcon("Tag") {
            strokePath {
                moveTo(4f, 6f)
                curveTo(4f, 4.9f, 4.9f, 4f, 6f, 4f)
                lineTo(11.3f, 4f)
                curveTo(11.8f, 4f, 12.3f, 4.2f, 12.7f, 4.6f)
                lineTo(19.6f, 11.5f)
                curveTo(20.4f, 12.3f, 20.4f, 13.6f, 19.6f, 14.4f)
                lineTo(14.4f, 19.6f)
                curveTo(13.6f, 20.4f, 12.3f, 20.4f, 11.5f, 19.6f)
                lineTo(4.6f, 12.7f)
                curveTo(4.2f, 12.3f, 4f, 11.8f, 4f, 11.3f)
                close()
                moveTo(9.6f, 8.5f)
                arcTo(1.1f, 1.1f, 0f, true, true, 7.4f, 8.5f)
                arcTo(1.1f, 1.1f, 0f, true, true, 9.6f, 8.5f)
            }
        }
    }

    val PieChart: ImageVector by lazy {
        strokeIcon("PieChart") {
            strokePath {
                moveTo(20.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, true, true, 3.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, true, true, 20.5f, 12f)
                moveTo(12f, 3.5f)
                lineTo(12f, 12f)
                lineTo(20.5f, 12f)
            }
        }
    }

    val ArrowSwap: ImageVector by lazy {
        strokeIcon("ArrowSwap") {
            strokePath {
                moveTo(4.5f, 8f)
                lineTo(19.5f, 8f)
                moveTo(16f, 4.5f)
                lineTo(19.5f, 8f)
                lineTo(16f, 11.5f)
                moveTo(19.5f, 16f)
                lineTo(4.5f, 16f)
                moveTo(8f, 12.5f)
                lineTo(4.5f, 16f)
                lineTo(8f, 19.5f)
            }
        }
    }

    val CalendarClock: ImageVector by lazy {
        strokeIcon("CalendarClock") {
            strokePath {
                moveTo(8f, 3.5f)
                lineTo(8f, 6.5f)
                moveTo(15f, 3.5f)
                lineTo(15f, 6.5f)
                moveTo(3.5f, 9.5f)
                lineTo(19.5f, 9.5f)
                moveTo(10.5f, 19f)
                lineTo(5.5f, 19f)
                curveTo(4.4f, 19f, 3.5f, 18.1f, 3.5f, 17f)
                lineTo(3.5f, 7f)
                curveTo(3.5f, 5.9f, 4.4f, 5f, 5.5f, 5f)
                lineTo(17.5f, 5f)
                curveTo(18.6f, 5f, 19.5f, 5.9f, 19.5f, 7f)
                lineTo(19.5f, 10.5f)
                moveTo(20.5f, 16.5f)
                arcTo(4f, 4f, 0f, true, true, 12.5f, 16.5f)
                arcTo(4f, 4f, 0f, true, true, 20.5f, 16.5f)
                moveTo(16.5f, 14.5f)
                lineTo(16.5f, 16.5f)
                lineTo(17.9f, 17.4f)
            }
        }
    }

    val Repeat: ImageVector by lazy {
        strokeIcon("Repeat") {
            strokePath {
                moveTo(17f, 4.5f)
                lineTo(20f, 7.5f)
                lineTo(17f, 10.5f)
                moveTo(4f, 11.5f)
                lineTo(4f, 10f)
                curveTo(4f, 8.6f, 5.1f, 7.5f, 6.5f, 7.5f)
                lineTo(20f, 7.5f)
                moveTo(7f, 19.5f)
                lineTo(4f, 16.5f)
                lineTo(7f, 13.5f)
                moveTo(20f, 12.5f)
                lineTo(20f, 14f)
                curveTo(20f, 15.4f, 18.9f, 16.5f, 17.5f, 16.5f)
                lineTo(4f, 16.5f)
            }
        }
    }

    val Globe: ImageVector by lazy {
        strokeIcon("Globe") {
            strokePath {
                moveTo(20.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, true, true, 3.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, true, true, 20.5f, 12f)
                moveTo(3.5f, 12f)
                lineTo(20.5f, 12f)
                moveTo(12f, 3.5f)
                arcTo(3.8f, 8.5f, 0f, false, true, 12f, 20.5f)
                arcTo(3.8f, 8.5f, 0f, false, true, 12f, 3.5f)
            }
        }
    }

    val Layers: ImageVector by lazy {
        strokeIcon("Layers") {
            strokePath {
                moveTo(12f, 4.5f)
                lineTo(19.5f, 8.5f)
                lineTo(12f, 12.5f)
                lineTo(4.5f, 8.5f)
                close()
                moveTo(4.5f, 12.2f)
                lineTo(12f, 16.2f)
                lineTo(19.5f, 12.2f)
                moveTo(4.5f, 15.9f)
                lineTo(12f, 19.9f)
                lineTo(19.5f, 15.9f)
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
