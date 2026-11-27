package app.cleanmeter.target.desktop.ui.settings.tabs.customize

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cleanmeter.core.designsystem.LocalColorScheme
import app.cleanmeter.core.designsystem.LocalTypography
import app.cleanmeter.target.desktop.i18n.tr
import app.cleanmeter.target.desktop.model.OverlayAppearance
import app.cleanmeter.target.desktop.model.OverlaySettings
import app.cleanmeter.target.desktop.ui.components.Toggle
import app.cleanmeter.target.desktop.ui.components.section.Section
import app.cleanmeter.target.desktop.ui.overlay.design.asColor
import java.util.Locale

private val Swatches = listOf(
    0xFFFFFFFF, 0xFFE6E6E6, 0xFF9E9E9E, 0xFFCBD5E1,
    0xFF35E0C0, 0xFF2ED3B7, 0xFF37D67A, 0xFF7BE495,
    0xFFFFC857, 0xFFFFB000, 0xFFFF8A3D, 0xFFFF5C5C,
    0xFFFF3D9A, 0xFFB18CFF, 0xFF7A5CFF, 0xFF55A6FF,
    0xFF00E5FF, 0xFF1565C0, 0xFF0E7C66, 0xFF101418,
    0xFF0E1116, 0xFF1A2230, 0xFF8FA0B3, 0xFF000000,
)

@Composable
fun CustomizeUi(
    appearance: OverlayAppearance,
    progressType: OverlaySettings.ProgressType,
    onAppearanceChange: (OverlayAppearance) -> Unit,
    onProgressTypeChange: (OverlaySettings.ProgressType) -> Unit,
    onReset: () -> Unit,
) = Column(
    modifier = Modifier.fillMaxSize().padding(top = 4.dp).verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(16.dp),
) {
    Section(title = tr("THEMES")) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val activePreset = remember(appearance) {
                OverlayAppearance.ThemePreset.entries.firstOrNull { preset ->
                    val palette = OverlayAppearance().withPreset(preset)
                    palette.accentColor == appearance.accentColor &&
                        palette.backgroundColor == appearance.backgroundColor &&
                        palette.fpsColor == appearance.fpsColor &&
                        palette.cpuColor == appearance.cpuColor &&
                        palette.gpuColor == appearance.gpuColor &&
                        palette.ramColor == appearance.ramColor
                }
            }
            OverlayAppearance.ThemePreset.entries.chunked(2).forEach { rowPresets ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowPresets.forEach { preset ->
                        PresetChip(
                            preset = preset,
                            selected = preset == activePreset,
                            modifier = Modifier.weight(1f),
                            onClick = { onAppearanceChange(appearance.withPreset(preset)) },
                        )
                    }
                    repeat(2 - rowPresets.size) {
                        Box(modifier = Modifier.weight(1f))
                    }
                }
            }

            ChoiceRow(
                title = tr("Accent mode"),
                options = OverlayAppearance.AccentMode.entries,
                selected = appearance.accentMode,
                label = {
                    when (it) {
                        OverlayAppearance.AccentMode.PerMetric -> tr("Per metric")
                        OverlayAppearance.AccentMode.Uniform -> tr("Uniform")
                        OverlayAppearance.AccentMode.Threshold -> tr("Threshold")
                    }
                },
                onSelect = { onAppearanceChange(appearance.copy(accentMode = it)) },
            )
        }
    }

    Section(title = tr("COLORS")) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ColorRow(tr("Accent"), appearance.accentColor) {
                onAppearanceChange(appearance.copy(accentColor = it))
            }
            ColorRow(tr("Background"), appearance.backgroundColor) {
                onAppearanceChange(appearance.copy(backgroundColor = it))
            }
            ColorRow(tr("Background shade"), appearance.backgroundAccentColor) {
                onAppearanceChange(appearance.copy(backgroundAccentColor = it))
            }
            ColorRow(tr("Text"), appearance.textColor) {
                onAppearanceChange(appearance.copy(textColor = it))
            }
            ColorRow(tr("Labels"), appearance.labelColor) {
                onAppearanceChange(appearance.copy(labelColor = it))
            }
            ColorRow(tr("Units"), appearance.unitColor) {
                onAppearanceChange(appearance.copy(unitColor = it))
            }
            ColorRow(tr("Good"), appearance.goodColor) {
                onAppearanceChange(appearance.copy(goodColor = it))
            }
            ColorRow(tr("Warning"), appearance.warningColor) {
                onAppearanceChange(appearance.copy(warningColor = it))
            }
            ColorRow(tr("Critical"), appearance.criticalColor) {
                onAppearanceChange(appearance.copy(criticalColor = it))
            }
            ColorRow(tr("Border"), appearance.borderColor) {
                onAppearanceChange(appearance.copy(borderColor = it))
            }
            ColorRow(tr("FPS color"), appearance.fpsColor) {
                onAppearanceChange(appearance.copy(fpsColor = it))
            }
            ColorRow(tr("CPU color"), appearance.cpuColor) {
                onAppearanceChange(appearance.copy(cpuColor = it))
            }
            ColorRow(tr("GPU color"), appearance.gpuColor) {
                onAppearanceChange(appearance.copy(gpuColor = it))
            }
            ColorRow(tr("RAM color"), appearance.ramColor) {
                onAppearanceChange(appearance.copy(ramColor = it))
            }
            ColorRow(tr("Network color"), appearance.netColor) {
                onAppearanceChange(appearance.copy(netColor = it))
            }
            ColorRow(tr("Tile fill"), appearance.tileFillColor) {
                onAppearanceChange(appearance.copy(tileFillColor = it))
            }
        }
    }

    Section(title = tr("BACKGROUND & FRAME")) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ChoiceRow(
                title = tr("Background style"),
                options = OverlayAppearance.BackgroundStyle.entries,
                selected = appearance.backgroundStyle,
                label = {
                    when (it) {
                        OverlayAppearance.BackgroundStyle.Solid -> tr("Solid")
                        OverlayAppearance.BackgroundStyle.Gradient -> tr("Gradient")
                        OverlayAppearance.BackgroundStyle.Glass -> tr("Glass")
                        OverlayAppearance.BackgroundStyle.None -> tr("None")
                    }
                },
                onSelect = { onAppearanceChange(appearance.copy(backgroundStyle = it)) },
            )
            NumericSlider(
                title = tr("Corner radius"),
                value = appearance.cornerRadius.toFloat(),
                range = 0f..40f,
                steps = 39,
                format = { "${it.toInt()} px" },
            ) { onAppearanceChange(appearance.copy(cornerRadius = it.toInt())) }
            NumericSlider(
                title = tr("Border width"),
                value = appearance.borderWidth.toFloat(),
                range = 0f..4f,
                steps = 3,
                format = { String.format(Locale.US, "%.1f px", it) },
            ) { onAppearanceChange(appearance.copy(borderWidth = it.toInt())) }
            ToggleOption(tr("Show tile background"), appearance.tileBackgroundEnabled) {
                onAppearanceChange(appearance.copy(tileBackgroundEnabled = it))
            }
            ToggleOption(tr("Show border"), appearance.borderEnabled) {
                onAppearanceChange(appearance.copy(borderEnabled = it))
            }
            ToggleOption(tr("Show dividers"), appearance.dividerEnabled) {
                onAppearanceChange(appearance.copy(dividerEnabled = it))
            }
            ToggleOption(tr("Show shadow"), appearance.shadowEnabled) {
                onAppearanceChange(appearance.copy(shadowEnabled = it))
            }
        }
    }

    Section(title = tr("SHAPES & MERGE")) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ChoiceRow(
                title = tr("Tile shape"),
                options = OverlayAppearance.TileShape.entries,
                selected = appearance.tileShape,
                label = {
                    when (it) {
                        OverlayAppearance.TileShape.Rounded -> tr("Rounded")
                        OverlayAppearance.TileShape.Pill -> tr("Pill")
                        OverlayAppearance.TileShape.Square -> tr("Square")
                        OverlayAppearance.TileShape.CutCorner -> tr("Cut corner")
                        OverlayAppearance.TileShape.Circle -> tr("Circle")
                        OverlayAppearance.TileShape.Mixed -> tr("Mixed (merge)")
                    }
                },
                onSelect = { onAppearanceChange(appearance.copy(tileShape = it)) },
            )
            ToggleOption(tr("Merge (cycle) shapes per tile"), appearance.mixedTileShapes) {
                onAppearanceChange(appearance.copy(mixedTileShapes = it))
            }
            ToggleOption(tr("Mini mode (compact bar)"), appearance.miniMode) {
                onAppearanceChange(appearance.copy(miniMode = it))
            }
            NumericSlider(
                title = tr("Tile opacity"),
                value = appearance.perTileOpacity,
                range = 0.1f..1f,
                steps = 17,
                format = { String.format(Locale.US, "%.2f", it) },
            ) { onAppearanceChange(appearance.copy(perTileOpacity = it)) }
        }
    }

    Section(title = tr("NETWORK (ACCURACY)")) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ToggleOption(tr("Auto-select highest-throughput interface"), appearance.networkAutoInterface) {
                onAppearanceChange(appearance.copy(networkAutoInterface = it))
            }
            NumericSlider(
                title = tr("Smoothing"),
                value = appearance.networkSmoothing,
                range = 0f..0.9f,
                steps = 17,
                format = { String.format(Locale.US, "%.2f", it) },
            ) { onAppearanceChange(appearance.copy(networkSmoothing = it)) }
            ToggleOption(tr("Show monitor refresh rate when FPS unavailable"), appearance.showMonitorRefreshRate) {
                onAppearanceChange(appearance.copy(showMonitorRefreshRate = it))
            }
            ToggleOption(tr("Network speed in bits"), appearance.networkBits) {
                onAppearanceChange(appearance.copy(networkBits = it))
            }
            ToggleOption(tr("Show transferred totals"), appearance.showTotals) {
                onAppearanceChange(appearance.copy(showTotals = it))
            }
        }
    }

    Section(title = tr("ALERTS & BEHAVIOR")) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ToggleOption(tr("Auto-hide overlay when idle"), appearance.autoHideWhenIdle) {
                onAppearanceChange(appearance.copy(autoHideWhenIdle = it))
            }
            ToggleOption(tr("Sound alerts"), appearance.soundAlerts) {
                onAppearanceChange(appearance.copy(soundAlerts = it))
            }
            ToggleOption(tr("Highlight readings over limits"), appearance.highlightBreaches) {
                onAppearanceChange(appearance.copy(highlightBreaches = it))
            }
            ToggleOption(tr("Low FPS badge in header"), appearance.showLowFps) {
                onAppearanceChange(appearance.copy(showLowFps = it))
            }
            NumericSlider(
                title = tr("FPS alert limit"),
                value = appearance.alertFpsThreshold.toFloat(),
                range = 10f..120f,
                steps = 21,
                format = { "${it.toInt()} fps" },
            ) { onAppearanceChange(appearance.copy(alertFpsThreshold = it.toInt())) }
            NumericSlider(
                title = tr("Temperature alert limit"),
                value = appearance.alertTempThreshold.toFloat(),
                range = 50f..110f,
                steps = 29,
                format = { "${it.toInt()} °" },
            ) { onAppearanceChange(appearance.copy(alertTempThreshold = it.toInt())) }
            ToggleOption(tr("Average FPS and 1% low"), appearance.showFpsAverage) {
                onAppearanceChange(appearance.copy(showFpsAverage = it))
            }
            ToggleOption(tr("Frame time beside FPS"), appearance.showFrametimeInline) {
                onAppearanceChange(appearance.copy(showFrametimeInline = it))
            }
            ToggleOption(tr("CPU clock reading"), appearance.showCpuClock) {
                onAppearanceChange(appearance.copy(showCpuClock = it))
            }
            ToggleOption(tr("GPU/CPU fan reading"), appearance.showFanSensor) {
                onAppearanceChange(appearance.copy(showFanSensor = it))
            }
        }
    }

    Section(title = tr("LAYOUT & SIZE")) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ChoiceRow(
                title = tr("Layout"),
                options = OverlayAppearance.OverlayLayout.entries,
                selected = appearance.layout,
                label = {
                    when (it) {
                        OverlayAppearance.OverlayLayout.Strip -> tr("Strip")
                        OverlayAppearance.OverlayLayout.Cards -> tr("Cards")
                        OverlayAppearance.OverlayLayout.Grid -> tr("Grid")
                        OverlayAppearance.OverlayLayout.Minimal -> tr("Minimal")
                    }
                },
                onSelect = { onAppearanceChange(appearance.copy(layout = it)) },
            )
            ChoiceRow(
                title = tr("Density"),
                options = OverlayAppearance.OverlayDensity.entries,
                selected = appearance.density,
                label = {
                    when (it) {
                        OverlayAppearance.OverlayDensity.Compact -> tr("Compact")
                        OverlayAppearance.OverlayDensity.Normal -> tr("Normal")
                        OverlayAppearance.OverlayDensity.Comfortable -> tr("Comfortable")
                    }
                },
                onSelect = { onAppearanceChange(appearance.copy(density = it)) },
            )
            NumericSlider(
                title = tr("Scale"),
                value = appearance.globalScale,
                range = 0.6f..1.8f,
                steps = 23,
                format = { String.format(Locale.US, "%.2fx", it) },
            ) { onAppearanceChange(appearance.copy(globalScale = it)) }
            NumericSlider(
                title = tr("Tile spacing"),
                value = appearance.tileSpacing.toFloat(),
                range = 0f..24f,
                steps = 23,
                format = { "${it.toInt()} px" },
            ) { onAppearanceChange(appearance.copy(tileSpacing = it.toInt())) }
            NumericSlider(
                title = tr("Overlay padding"),
                value = appearance.overlayPadding.toFloat(),
                range = 0f..32f,
                steps = 31,
                format = { "${it.toInt()} px" },
            ) { onAppearanceChange(appearance.copy(overlayPadding = it.toInt())) }
            NumericSlider(
                title = tr("Min tile width"),
                value = appearance.minTileWidth.toFloat(),
                range = 72f..180f,
                steps = 26,
                format = { "${it.toInt()} px" },
            ) { onAppearanceChange(appearance.copy(minTileWidth = it.toInt())) }
            ChoiceRow(
                title = tr("Metric order"),
                options = OverlayAppearance.MetricOrder.entries,
                selected = appearance.metricOrder,
                label = {
                    when (it) {
                        OverlayAppearance.MetricOrder.Default -> tr("Default")
                        OverlayAppearance.MetricOrder.Alphabetical -> tr("Alphabetical")
                        OverlayAppearance.MetricOrder.Reverse -> tr("Reversed")
                    }
                },
                onSelect = { onAppearanceChange(appearance.copy(metricOrder = it)) },
            )
            ToggleOption(tr("Hide unavailable readings"), appearance.hideUnknown) {
                onAppearanceChange(appearance.copy(hideUnknown = it))
            }
        }
    }

    Section(title = tr("TYPOGRAPHY")) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            NumericSlider(
                title = tr("Value size"),
                value = appearance.valueFontSize.toFloat(),
                range = 12f..36f,
                steps = 23,
                format = { "${it.toInt()} sp" },
            ) { onAppearanceChange(appearance.copy(valueFontSize = it.toInt())) }
            NumericSlider(
                title = tr("Label size"),
                value = appearance.labelFontSize.toFloat(),
                range = 7f..18f,
                steps = 10,
                format = { "${it.toInt()} sp" },
            ) { onAppearanceChange(appearance.copy(labelFontSize = it.toInt())) }
            NumericSlider(
                title = tr("Unit size"),
                value = appearance.unitFontSize.toFloat(),
                range = 7f..18f,
                steps = 10,
                format = { "${it.toInt()} sp" },
            ) { onAppearanceChange(appearance.copy(unitFontSize = it.toInt())) }
            ChoiceRow(
                title = tr("Value weight"),
                options = OverlayAppearance.ValueWeight.entries,
                selected = appearance.valueWeight,
                label = {
                    when (it) {
                        OverlayAppearance.ValueWeight.Normal -> tr("Normal")
                        OverlayAppearance.ValueWeight.Medium -> tr("Medium")
                        OverlayAppearance.ValueWeight.Bold -> tr("Bold")
                    }
                },
                onSelect = { onAppearanceChange(appearance.copy(valueWeight = it)) },
            )
            ChoiceRow(
                title = tr("Label position"),
                options = OverlayAppearance.LabelPosition.entries,
                selected = appearance.labelPosition,
                label = {
                    when (it) {
                        OverlayAppearance.LabelPosition.Top -> tr("Top")
                        OverlayAppearance.LabelPosition.Inline -> tr("Inline")
                    }
                },
                onSelect = { onAppearanceChange(appearance.copy(labelPosition = it)) },
            )
            ChoiceRow(
                title = tr("Label alignment"),
                options = OverlayAppearance.TextAlign.entries,
                selected = appearance.labelAlign,
                label = { alignLabel(it) },
                onSelect = { onAppearanceChange(appearance.copy(labelAlign = it)) },
            )
            ChoiceRow(
                title = tr("Value alignment"),
                options = OverlayAppearance.TextAlign.entries,
                selected = appearance.valueAlign,
                label = { alignLabel(it) },
                onSelect = { onAppearanceChange(appearance.copy(valueAlign = it)) },
            )
            ToggleOption(tr("Monospace numbers"), appearance.monospaceNumbers) {
                onAppearanceChange(appearance.copy(monospaceNumbers = it))
            }
            ToggleOption(tr("Uppercase labels"), appearance.uppercaseLabels) {
                onAppearanceChange(appearance.copy(uppercaseLabels = it))
            }
            NumericSlider(
                title = tr("Decimals"),
                value = appearance.decimals.toFloat(),
                range = 0f..2f,
                steps = 1,
                format = { it.toInt().toString() },
            ) { onAppearanceChange(appearance.copy(decimals = it.toInt())) }
            NumericSlider(
                title = tr("FPS decimals"),
                value = appearance.fpsDecimals.toFloat(),
                range = 0f..2f,
                steps = 1,
                format = { it.toInt().toString() },
            ) { onAppearanceChange(appearance.copy(fpsDecimals = it.toInt())) }
        }
    }

    Section(title = tr("ELEMENTS")) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ToggleOption(tr("Show icons"), appearance.showIcons) {
                onAppearanceChange(appearance.copy(showIcons = it))
            }
            ToggleOption(tr("Show labels"), appearance.showLabels) {
                onAppearanceChange(appearance.copy(showLabels = it))
            }
            ToggleOption(tr("Show units"), appearance.showUnits) {
                onAppearanceChange(appearance.copy(showUnits = it))
            }
            ToggleOption(tr("Show header"), appearance.showHeader) {
                onAppearanceChange(appearance.copy(showHeader = it))
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = tr("Header title"),
                    color = LocalColorScheme.current.text.heading,
                    style = LocalTypography.current.labelLMedium,
                )
                var title by remember(appearance.headerTitle) {
                    mutableStateOf(appearance.headerTitle)
                }
                BasicTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        onAppearanceChange(appearance.copy(headerTitle = it.take(32)))
                    },
                    singleLine = true,
                    textStyle = LocalTypography.current.labelLMedium.copy(
                        color = LocalColorScheme.current.text.heading,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(LocalColorScheme.current.background.surfaceSunken)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
            ToggleOption(tr("24-hour clock"), appearance.clock24h) {
                onAppearanceChange(appearance.copy(clock24h = it))
            }
            ToggleOption(tr("Show date"), appearance.showDate) {
                onAppearanceChange(appearance.copy(showDate = it))
            }
            ToggleOption(tr("Show clock"), appearance.showClock) {
                onAppearanceChange(appearance.copy(showClock = it))
            }
            ToggleOption(tr("Show session time"), appearance.showSessionTime) {
                onAppearanceChange(appearance.copy(showSessionTime = it))
            }
            ToggleOption(tr("Show used / total"), appearance.showUsedTotal) {
                onAppearanceChange(appearance.copy(showUsedTotal = it))
            }
            ToggleOption(tr("Show progress"), appearance.showProgress) {
                onAppearanceChange(appearance.copy(showProgress = it))
            }
            ToggleOption(tr("Value glow"), appearance.valueGlow) {
                onAppearanceChange(appearance.copy(valueGlow = it))
            }
        }
    }

    Section(title = tr("PROGRESS & GRAPHS")) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ChoiceRow(
                title = tr("Progress style"),
                options = OverlaySettings.ProgressType.entries,
                selected = progressType,
                label = {
                    when (it) {
                        OverlaySettings.ProgressType.Circular -> tr("Ring")
                        OverlaySettings.ProgressType.Bar -> tr("Bar")
                        OverlaySettings.ProgressType.None -> tr("None")
                    }
                },
                onSelect = onProgressTypeChange,
            )
            NumericSlider(
                title = tr("Progress size"),
                value = appearance.progressSize.toFloat(),
                range = 14f..48f,
                steps = 33,
                format = { "${it.toInt()} px" },
            ) { onAppearanceChange(appearance.copy(progressSize = it.toInt())) }
            NumericSlider(
                title = tr("Progress thickness"),
                value = appearance.progressThickness.toFloat(),
                range = 1f..8f,
                steps = 6,
                format = { "${it.toInt()} px" },
            ) { onAppearanceChange(appearance.copy(progressThickness = it.toInt())) }
            ChoiceRow(
                title = tr("Graph style"),
                options = OverlayAppearance.GraphStyle.entries,
                selected = appearance.graphStyle,
                label = {
                    when (it) {
                        OverlayAppearance.GraphStyle.Line -> tr("Line")
                        OverlayAppearance.GraphStyle.Area -> tr("Area")
                        OverlayAppearance.GraphStyle.Bars -> tr("Bars")
                        OverlayAppearance.GraphStyle.None -> tr("None")
                    }
                },
                onSelect = { onAppearanceChange(appearance.copy(graphStyle = it)) },
            )
            NumericSlider(
                title = tr("Graph width"),
                value = appearance.graphWidth.toFloat(),
                range = 32f..160f,
                steps = 31,
                format = { "${it.toInt()} px" },
            ) { onAppearanceChange(appearance.copy(graphWidth = it.toInt())) }
            NumericSlider(
                title = tr("Graph height"),
                value = appearance.graphHeight.toFloat(),
                range = 8f..60f,
                steps = 25,
                format = { "${it.toInt()} px" },
            ) { onAppearanceChange(appearance.copy(graphHeight = it.toInt())) }
            NumericSlider(
                title = tr("Graph smoothing"),
                value = appearance.graphSmoothing,
                range = 0f..0.9f,
                steps = 17,
                format = { String.format(Locale.US, "%.2f", it) },
            ) { onAppearanceChange(appearance.copy(graphSmoothing = it)) }
            ToggleOption(tr("Zero baseline in graphs"), appearance.graphBaseline) {
                onAppearanceChange(appearance.copy(graphBaseline = it))
            }
            ToggleOption(tr("Auto-scale graphs"), appearance.graphAutoScale) {
                onAppearanceChange(appearance.copy(graphAutoScale = it))
            }
        }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(LocalColorScheme.current.background.surfaceSunken)
                .clickable(onClick = onReset)
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            Text(
                text = tr("Reset appearance"),
                color = LocalColorScheme.current.text.heading,
                style = LocalTypography.current.labelLMedium,
            )
        }
    }
}

@Composable
private fun PresetChip(
    preset: OverlayAppearance.ThemePreset,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val preview = remember(preset) { OverlayAppearance().withPreset(preset) }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(LocalColorScheme.current.background.surfaceSunkenSubtle)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) LocalColorScheme.current.border.brand
                else LocalColorScheme.current.border.subtle,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(preview.accentColor, preview.gpuColor, preview.cpuColor, preview.ramColor)
                .forEach { value ->
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(toColor(value))
                            .border(1.dp, LocalColorScheme.current.border.subtle, CircleShape)
                    )
                }
            Spacer(modifier = Modifier.weight(1f))
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(LocalColorScheme.current.background.brand, CircleShape)
                )
            }
        }
        Text(
            text = tr(preset.label),
            color = if (selected) LocalColorScheme.current.text.heading
            else LocalColorScheme.current.text.paragraph1,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ColorRow(title: String, selectedColor: Long, onSelect: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            color = LocalColorScheme.current.text.heading,
            style = LocalTypography.current.labelLMedium,
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Swatches.forEach { color ->
                val selected = color == selectedColor
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(toColor(color))
                        .border(
                            width = if (selected) 3.dp else 1.dp,
                            color = if (selected) LocalColorScheme.current.text.heading
                            else LocalColorScheme.current.border.subtle,
                            shape = CircleShape,
                        )
                        .clickable { onSelect(color) }
                )
            }
        }
    }
}

@Composable
private fun <T> ChoiceRow(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            color = LocalColorScheme.current.text.heading,
            style = LocalTypography.current.labelLMedium,
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isSelected) LocalColorScheme.current.background.brand
                            else LocalColorScheme.current.background.surfaceSunken
                        )
                        .clickable { onSelect(option) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = label(option),
                        color = if (isSelected) LocalColorScheme.current.text.inverse
                        else LocalColorScheme.current.text.paragraph1,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NumericSlider(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    format: (Float) -> String,
    onChange: (Float) -> Unit,
) {
    var local by remember(value) { mutableFloatStateOf(value) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = title,
                color = LocalColorScheme.current.text.heading,
                style = LocalTypography.current.labelLMedium,
            )
            Text(
                text = format(local),
                color = LocalColorScheme.current.text.paragraph1,
                style = LocalTypography.current.labelLMedium,
            )
        }
        Slider(
            value = local,
            onValueChange = { local = it },
            onValueChangeFinished = { onChange(local) },
            valueRange = range,
            steps = steps,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ToggleOption(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = LocalColorScheme.current.text.heading,
            style = LocalTypography.current.labelLMedium,
        )
        Toggle(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun alignLabel(value: OverlayAppearance.TextAlign): String = when (value) {
    OverlayAppearance.TextAlign.Start -> tr("Start")
    OverlayAppearance.TextAlign.Center -> tr("Center")
    OverlayAppearance.TextAlign.End -> tr("End")
}

private fun toColor(value: Long): Color = value.asColor()
