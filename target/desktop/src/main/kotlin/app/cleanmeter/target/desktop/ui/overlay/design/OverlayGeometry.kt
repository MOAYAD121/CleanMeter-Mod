package app.cleanmeter.target.desktop.ui.overlay.design

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.cleanmeter.target.desktop.model.OverlayAppearance
import app.cleanmeter.target.desktop.model.OverlaySettings
import kotlin.math.max

/**
 * Single source of truth for the overlay geometry. The window, the tile
 * minimum height and the drawn content all use these numbers, so a tile can
 * never be taller than the space reserved for it.
 */
fun OverlayAppearance.scaleFactor(): Float = globalScale * density.scale

fun OverlayAppearance.estimatedTileHeight(progressType: OverlaySettings.ProgressType): Dp {
    val s = scaleFactor()
    val labelLine = if (showLabels && labelPosition == OverlayAppearance.LabelPosition.Top) {
        labelFontSize * s * 1.35f
    } else {
        0f
    }
    val ring = if (showProgress && progressType == OverlaySettings.ProgressType.Circular) {
        progressSize * s
    } else {
        0f
    }
    val header = max(labelLine, ring)
    val valueLine = valueFontSize * s * 1.32f
    // RAM and VRAM print a used/total line. Reserve the space for every tile so
    // rows keep a clean, uniform bottom edge.
    val secondaryLine = if (showUsedTotal) labelFontSize * s * 1.35f else 0f
    val bar = if (showProgress && progressType == OverlaySettings.ProgressType.Bar) {
        (progressThickness * s).coerceAtLeast(2f) + 2f * s
    } else {
        0f
    }
    val graph = if (graphStyle != OverlayAppearance.GraphStyle.None) {
        graphHeight * s + 2f * s
    } else {
        0f
    }
    val gaps = 9f * s
    val verticalPadding = tilePaddingVertical * s * 0.75f * 2f
    val total = header + valueLine + secondaryLine + bar + graph + gaps + verticalPadding
    return (total + 6f).dp
}

fun OverlayAppearance.estimatedHeaderHeight(): Dp {
    if (!showHeader) return 0.dp
    val s = scaleFactor()
    val label = labelFontSize * s * 1.35f
    val divider = if (dividerEnabled) 1f else 0f
    return (max(label, 14f * s) + divider + tileSpacing * s * 0.5f + 4f).dp
}
