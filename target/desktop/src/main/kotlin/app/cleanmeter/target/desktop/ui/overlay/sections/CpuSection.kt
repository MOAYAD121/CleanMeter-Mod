package app.cleanmeter.target.desktop.ui.overlay.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cleanmeter.core.common.hardwaremonitor.FPS
import app.cleanmeter.core.common.hardwaremonitor.HardwareMonitorData
import app.cleanmeter.core.common.hardwaremonitor.getReading
import app.cleanmeter.target.desktop.model.OverlaySettings
import app.cleanmeter.target.desktop.i18n.tr
import app.cleanmeter.target.desktop.ui.components.CustomReadingProgress
import app.cleanmeter.target.desktop.ui.components.Pill
import app.cleanmeter.target.desktop.ui.components.ProgressLabel
import app.cleanmeter.target.desktop.ui.components.ProgressUnit
import app.cleanmeter.target.desktop.i18n.TemperaturePreferences
import app.cleanmeter.target.desktop.i18n.temperatureSymbol
import java.util.*

@Composable
internal fun CpuSection(overlaySettings: OverlaySettings, data: HardwareMonitorData) {
    if (overlaySettings.sensors.cpuTemp.isValid() || overlaySettings.sensors.cpuUsage.isValid()) {
        Pill(
            title = tr("CPU"),
            isHorizontal = overlaySettings.isHorizontal,
        ) {
            if (overlaySettings.sensors.cpuTemp.isValid()) {
                CustomReadingProgress(
                    data = data,
                    customReadingId = overlaySettings.sensors.cpuTemp.customReadingId,
                    progressType = overlaySettings.progressType,
                    progressUnit = temperatureSymbol(),
                    label = { TemperaturePreferences.format(it) },
                    boundaries = overlaySettings.sensors.cpuTemp.boundaries,
                )
            }

            if (overlaySettings.sensors.cpuUsage.isValid()) {
                CustomReadingProgress(
                    data = data,
                    customReadingId = overlaySettings.sensors.cpuUsage.customReadingId,
                    progressType = overlaySettings.progressType,
                    progressUnit = "%",
                    label = { String.format("%02d", it.toInt(), Locale.US) },
                    boundaries = overlaySettings.sensors.cpuUsage.boundaries,
                )
            }

            if (overlaySettings.sensors.cpuConsumption.isValid()) {
                // A missing sensor is not 1 W; keep the dash and hide the unit.
                val watts = data.getReading(overlaySettings.sensors.cpuConsumption.customReadingId)
                    ?.Value?.takeIf { it > 0f }
                Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.widthIn(min = 35.dp).padding(bottom = 2.dp)) {
                    ProgressLabel(watts?.let { String.format(Locale.US, "%.0f", it) } ?: "—")
                    if (watts != null) {
                        ProgressUnit("W")
                    }
                }
            }
        }
    }
}
