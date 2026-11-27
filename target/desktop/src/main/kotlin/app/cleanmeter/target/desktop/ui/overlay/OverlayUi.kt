package app.cleanmeter.target.desktop.ui.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.awt.Toolkit
import app.cleanmeter.core.common.hardwaremonitor.FPS
import app.cleanmeter.core.common.hardwaremonitor.HardwareMonitorData
import app.cleanmeter.target.desktop.model.OverlayAppearance
import app.cleanmeter.target.desktop.model.OverlaySettings
import app.cleanmeter.target.desktop.ui.overlay.design.MetricTile
import app.cleanmeter.target.desktop.ui.overlay.design.OverlayHeader
import app.cleanmeter.target.desktop.ui.overlay.design.OverlaySurface
import app.cleanmeter.target.desktop.ui.overlay.design.asColor
import app.cleanmeter.target.desktop.ui.overlay.design.buildMetrics

inline fun Modifier.conditional(
    predicate: Boolean,
    ifTrue: Modifier.() -> Modifier,
    ifFalse: Modifier.() -> Modifier = { this },
): Modifier = if (predicate) ifTrue(this) else ifFalse(this)

/**
 * Completely rebuilt overlay. Metrics are resolved first (with accurate units
 * and automatic sensor fallbacks) and then painted with the user's appearance
 * settings. Changing a colour, size or layout therefore never touches the
 * sensor code.
 */
@Composable
fun OverlayUi(
    data: HardwareMonitorData?,
    overlaySettings: OverlaySettings,
) {
    if (data == null) return

    val appearance = overlaySettings.appearance
    val fpsNow = data.FPS

    // Kept in composition memory so average / 1% low survive recomposition
    // while staying independent of the settings repository.
    val fpsHistory = remember { mutableStateListOf<Float>() }
    LaunchedEffect(fpsNow) {
        if (fpsNow > 0) {
            fpsHistory.add(fpsNow.toFloat())
            while (fpsHistory.size > 240) fpsHistory.removeAt(0)
        }
    }

    var lastActiveAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var nowTick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(fpsNow) {
        if (fpsNow > 1) lastActiveAt = System.currentTimeMillis()
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2_000)
            nowTick = System.currentTimeMillis()
        }
    }
    val idle = appearance.autoHideWhenIdle && fpsNow <= 1 &&
        (nowTick - lastActiveAt) > 15_000L

    val rawMetrics = buildMetrics(data, overlaySettings, appearance, fpsHistory)
    val metrics = when (appearance.metricOrder) {
        OverlayAppearance.MetricOrder.Default -> rawMetrics
        OverlayAppearance.MetricOrder.Alphabetical ->
            rawMetrics.sortedBy { it.label.lowercase() }
        OverlayAppearance.MetricOrder.Reverse -> rawMetrics.asReversed()
    }.let { list ->
        if (appearance.hideUnknown) list.filter { it.value != "—" } else list
    }
    if (metrics.isEmpty()) return

    // Alerting is edge-triggered: one beep when a reading crosses the limit,
    // another only after it recovers and crosses again.
    val alertActive = appearance.soundAlerts &&
        ((fpsNow > 0 && fpsNow < appearance.alertFpsThreshold) ||
            rawMetrics.any { it.breached })
    var lastAlertActive by remember { mutableStateOf(false) }
    LaunchedEffect(alertActive) {
        if (alertActive && !lastAlertActive) {
            runCatching { Toolkit.getDefaultToolkit().beep() }
        }
        lastAlertActive = alertActive
    }

    val scale = appearance.globalScale * appearance.density.scale
    val spacing = (appearance.tileSpacing * scale).dp
    val horizontal = overlaySettings.isHorizontal

    // Mini mode is a real compact bar: a small, fixed set of readings in one
    // row, without a header, dividers or graphs. The full appearance model is
    // left untouched so switching back restores every user choice.
    val miniAppearance = if (appearance.miniMode) {
        appearance.copy(
            showHeader = false,
            dividerEnabled = false,
            graphStyle = OverlayAppearance.GraphStyle.None,
            globalScale = appearance.globalScale * 0.85f,
            tilePaddingHorizontal = 6,
            tilePaddingVertical = 3,
        )
    } else {
        appearance
    }
    val visibleMetrics = if (appearance.miniMode) {
        val preferred = listOf("fps", "cpu_usage", "cpu_temp", "gpu_usage", "gpu_temp", "ram", "net_down")
        metrics.filter { metric -> preferred.any { metric.id.startsWith(it) } }
            .ifEmpty { metrics.take(4) }
    } else {
        metrics
    }

    OverlaySurface(
        appearance = appearance,
        modifier = Modifier.padding((appearance.overlayPadding * scale).dp),
    ) {
        if (idle) {
            Box(
                modifier = Modifier
                    .size((10 * scale).dp.coerceAtLeast(6.dp))
                    .clip(CircleShape)
                    .background(appearance.accentColor.asColor().copy(alpha = 0.75f))
            )
        } else if (appearance.miniMode) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                visibleMetrics.forEachIndexed { index, metric ->
                    MetricTile(
                        metric = metric,
                        settings = overlaySettings,
                        appearance = miniAppearance,
                        shapeIndex = index,
                        showTileChrome = false,
                        modifier = Modifier.width((appearance.minTileWidth * miniAppearance.globalScale).dp),
                    )
                }
            }
        } else {
        Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
            if (appearance.showHeader) {
                OverlayHeader(
                    appearance = appearance,
                    lowFps = appearance.showLowFps && fpsNow > 0 &&
                        fpsNow < appearance.alertFpsThreshold,
                )
                if (appearance.dividerEnabled) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(appearance.borderColor.asColor().copy(alpha = 0.5f))
                    )
                }
            }

            when (appearance.layout) {
                OverlayAppearance.OverlayLayout.Strip -> {
                    if (horizontal) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(spacing),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            metrics.forEachIndexed { index, metric ->
                                MetricTile(
                                    metric = metric,
                                    settings = overlaySettings,
                                    appearance = appearance,
                                    shapeIndex = metrics.indexOf(metric),
                                    showTileChrome = false,
                                    modifier = Modifier.width((appearance.minTileWidth * scale).dp),
                                )
                                if (
                                    appearance.dividerEnabled &&
                                    index != metrics.lastIndex
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(1.dp)
                                            .height((appearance.valueFontSize * scale * 1.8f).dp)
                                            .background(appearance.borderColor.asColor().copy(alpha = 0.4f))
                                    )
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
                            metrics.forEach { metric ->
                                MetricTile(
                                    metric = metric,
                                    settings = overlaySettings,
                                    appearance = appearance,
                                    shapeIndex = metrics.indexOf(metric),
                                    showTileChrome = false,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                OverlayAppearance.OverlayLayout.Cards -> {
                    if (horizontal) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
                            metrics.chunked(6).forEach { rowMetrics ->
                                Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                                    rowMetrics.forEach { metric ->
                                        MetricTile(
                                            metric = metric,
                                            settings = overlaySettings,
                                            appearance = appearance,
                                    shapeIndex = metrics.indexOf(metric),
                                            showTileChrome = true,
                                            modifier = Modifier.width((appearance.minTileWidth * scale).dp),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
                            metrics.forEach { metric ->
                                MetricTile(
                                    metric = metric,
                                    settings = overlaySettings,
                                    appearance = appearance,
                                    shapeIndex = metrics.indexOf(metric),
                                    showTileChrome = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                OverlayAppearance.OverlayLayout.Grid -> {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
                        metrics.chunked(2).forEach { rowMetrics ->
                            Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                                rowMetrics.forEach { metric ->
                                    MetricTile(
                                        metric = metric,
                                        settings = overlaySettings,
                                        appearance = appearance,
                                    shapeIndex = metrics.indexOf(metric),
                                        showTileChrome = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (rowMetrics.size == 1) {
                                    Box(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                OverlayAppearance.OverlayLayout.Minimal -> {
                    if (horizontal) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(spacing),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            metrics.forEach { metric ->
                                MetricTile(
                                    metric = metric,
                                    settings = overlaySettings,
                                    appearance = appearance,
                                    shapeIndex = metrics.indexOf(metric),
                                    showTileChrome = false,
                                    modifier = Modifier.width((appearance.minTileWidth * scale).dp),
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
                            metrics.forEach { metric ->
                                MetricTile(
                                    metric = metric,
                                    settings = overlaySettings,
                                    appearance = appearance,
                                    shapeIndex = metrics.indexOf(metric),
                                    showTileChrome = false,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

