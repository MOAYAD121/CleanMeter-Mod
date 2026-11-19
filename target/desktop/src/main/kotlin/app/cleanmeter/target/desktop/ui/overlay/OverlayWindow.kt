package app.cleanmeter.target.desktop.ui.overlay

import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import androidx.lifecycle.viewmodel.compose.viewModel
import app.cleanmeter.core.os.win32.WindowsService
import app.cleanmeter.target.desktop.ApplicationViewModelStoreOwner
import app.cleanmeter.target.desktop.KeyboardEvent
import app.cleanmeter.target.desktop.KeyboardManager
import app.cleanmeter.target.desktop.model.OverlayAppearance
import app.cleanmeter.target.desktop.model.OverlaySettings
import app.cleanmeter.target.desktop.ui.overlay.design.estimatedHeaderHeight
import app.cleanmeter.target.desktop.ui.overlay.design.estimatedTileHeight
import app.cleanmeter.target.desktop.ui.overlay.design.scaleFactor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.awt.GraphicsEnvironment
import java.awt.Toolkit
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import kotlin.math.ceil

val positions = listOf(
    Alignment.TopStart,
    Alignment.TopCenter,
    Alignment.TopEnd,
    Alignment.BottomStart,
    Alignment.BottomCenter,
    Alignment.BottomEnd,
)

@Composable
fun ApplicationScope.OverlayWindow(
    viewModel: OverlayViewModel = viewModel(ApplicationViewModelStoreOwner),
    onPositionChanged: (IntOffset) -> Unit
) {
    val overlayState by viewModel.state.collectAsState(OverlayState())

    if (overlayState.overlaySettings == null) return

    var isVisible by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        KeyboardManager.filter(KeyboardEvent.ToggleOverlay).collectLatest {
            isVisible = !isVisible
        }
    }

    val graphicsEnvironment = GraphicsEnvironment.getLocalGraphicsEnvironment()
    val screenDevices = graphicsEnvironment.screenDevices
    val graphicsConfiguration = screenDevices[overlayState.overlaySettings!!.selectedDisplayIndex].defaultConfiguration
    val taskbarHeight = Toolkit.getDefaultToolkit().screenSize.height - graphicsEnvironment.maximumWindowBounds.height
    val density = LocalDensity.current
    val screenWidth = with(density) { graphicsConfiguration.bounds.width.toDp() }
    val screenHeight = with(density) { graphicsConfiguration.bounds.height.toDp() }

    val settings = overlayState.overlaySettings!!
    val overlayWindowState = rememberWindowState(
        size = computeOverlaySize(settings, screenWidth, screenHeight),
        placement = WindowPlacement.Floating,
    )

    Window(
        state = overlayWindowState,
        onCloseRequest = { exitApplication() },
        visible = isVisible,
        title = "Clean Meter",
        resizable = false,
        alwaysOnTop = true,
        transparent = true,
        undecorated = true,
        focusable = !overlayState.overlaySettings!!.isPositionLocked,
        enabled = !overlayState.overlaySettings!!.isPositionLocked,
    ) {
        window.addComponentListener(object : ComponentAdapter() {
            override fun componentMoved(e: ComponentEvent) {
                onPositionChanged(IntOffset(e.component.x, e.component.y))
            }
        })

        LaunchedEffect(overlayState.overlaySettings) {
            val current = overlayState.overlaySettings!!
            val size = computeOverlaySize(current, screenWidth, screenHeight)
            overlayWindowState.size = size

            val widthPx = with(density) { size.width.roundToPx() }
            val heightPx = with(density) { size.height.roundToPx() }
            if (window.width != widthPx || window.height != heightPx) {
                window.setSize(widthPx, heightPx)
            }

            val bounds = graphicsConfiguration.bounds
            if (current.positionIndex < 6) {
                val alignment = positions[current.positionIndex]
                val location = when (alignment) {
                    Alignment.TopStart -> IntSize(bounds.x, bounds.y)
                    Alignment.TopCenter -> IntSize(
                        bounds.x + (bounds.width / 2) - (widthPx / 2),
                        bounds.y
                    )

                    Alignment.TopEnd -> IntSize(
                        bounds.x + bounds.width - widthPx,
                        bounds.y
                    )

                    Alignment.BottomStart -> IntSize(
                        bounds.x,
                        bounds.y + bounds.height - heightPx - taskbarHeight
                    )

                    Alignment.BottomCenter -> IntSize(
                        bounds.x + (bounds.width / 2) - (widthPx / 2),
                        bounds.y + bounds.height - heightPx - taskbarHeight
                    )

                    Alignment.BottomEnd -> IntSize(
                        bounds.x + bounds.width - widthPx,
                        bounds.y + bounds.height - heightPx - taskbarHeight
                    )

                    else -> IntSize.Zero
                }

                overlayWindowState.position = WindowPosition.Aligned(alignment)
                window.setLocation(
                    location.width.coerceIn(bounds.x, (bounds.x + bounds.width - widthPx).coerceAtLeast(bounds.x)),
                    location.height.coerceIn(bounds.y, (bounds.y + bounds.height - taskbarHeight - heightPx).coerceAtLeast(bounds.y)),
                )
            } else {
                overlayWindowState.position =
                    WindowPosition.Absolute(
                        current.positionX.dp,
                        current.positionY.dp
                    )
            }

            window.toFront()
        }

        WindowsService.changeWindowTransparency(window, overlayState.overlaySettings!!.isPositionLocked)

        // Keep the panel above windowed and borderless-windowed apps without
        // ever stealing their focus, and re-assert it when something else
        // reshuffles the z-order.
        LaunchedEffect(Unit) {
            WindowsService.applyOverlayWindowStyle(window)
            while (true) {
                WindowsService.applyOverlayWindowStyle(window)
                WindowsService.reassertTopmost(window)
                delay(2000)
            }
        }

        WindowDraggableArea {
            Overlay(
                overlaySettings = overlayState.overlaySettings!!,
                data = overlayState.hardwareData
            )
        }
    }
}

/**
 * Computes the exact transparent-window size for the current appearance.
 *
 * The previous formula forgot the surface padding (the rounded panel draws its
 * own padding inside [OverlaySurface]) and was only evaluated once, so enabling
 * a metric or changing the scale left the second row clipped by the window.
 */
private fun computeOverlaySize(
    settings: OverlaySettings,
    screenWidth: Dp,
    screenHeight: Dp,
): DpSize {
    val appearance = settings.appearance
    val scale = appearance.scaleFactor()
    val maxWidth = (screenWidth - 24.dp).coerceAtLeast(320.dp)
    val maxHeight = (screenHeight - 80.dp).coerceAtLeast(280.dp)

    val count = settings.sensors.enabledMetricCount.coerceAtLeast(1)
    val spacing = appearance.tileSpacing * scale
    val surfacePaddingH = appearance.tilePaddingHorizontal * scale
    val surfacePaddingV = appearance.tilePaddingVertical * scale
    val outerPadding = appearance.overlayPadding * scale
    val tileHeight = appearance.estimatedTileHeight(settings.progressType).value
    val headerHeight = appearance.estimatedHeaderHeight().value
    // The header and the optional divider are children of the same spaced
    // column, so they contribute one extra gap each.
    val headerGaps = when {
        !appearance.showHeader -> 0f
        appearance.dividerEnabled -> spacing * 2f
        else -> spacing
    }

    // One formula for every layout: how many tiles share a row, and how many
    // rows the window needs. A vertical stack used to return a fixed
    // 460x1180 block, which left a huge invisible always-on-top window over
    // the desktop while the content floated in its top-left corner.
    val columns = when (appearance.layout) {
        OverlayAppearance.OverlayLayout.Grid -> 2
        OverlayAppearance.OverlayLayout.Cards -> if (settings.isHorizontal) minOf(6, count) else 1
        else -> if (settings.isHorizontal) count else 1
    }.coerceAtLeast(1)
    val rows = ceil(count.toFloat() / columns.toFloat()).toInt()

    val neededWidth = columns * appearance.minTileWidth * scale +
        (columns - 1) * spacing +
        (outerPadding + surfacePaddingH) * 2f + 8f
    val neededHeight = headerHeight + headerGaps +
        rows * tileHeight + (rows - 1) * spacing +
        (outerPadding + surfacePaddingV) * 2f + 8f

    return DpSize(minOf(neededWidth.dp, maxWidth), minOf(neededHeight.dp, maxHeight))
}