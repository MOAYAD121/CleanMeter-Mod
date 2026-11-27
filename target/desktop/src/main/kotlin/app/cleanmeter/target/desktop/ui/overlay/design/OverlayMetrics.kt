package app.cleanmeter.target.desktop.ui.overlay.design

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.cleanmeter.core.common.hardwaremonitor.FPS
import app.cleanmeter.core.common.hardwaremonitor.Frametime
import app.cleanmeter.core.common.hardwaremonitor.HardwareMonitorData
import app.cleanmeter.core.common.hardwaremonitor.bestNetworkSensor
import app.cleanmeter.core.common.hardwaremonitor.RamTotal
import app.cleanmeter.core.common.hardwaremonitor.RamUsage
import app.cleanmeter.core.common.hardwaremonitor.RamUsagePercent
import app.cleanmeter.core.common.hardwaremonitor.getReading
import app.cleanmeter.target.desktop.i18n.TemperaturePreferences
import app.cleanmeter.target.desktop.i18n.tr
import app.cleanmeter.target.desktop.model.OverlayAppearance
import app.cleanmeter.target.desktop.model.OverlaySettings
import app.cleanmeter.target.desktop.ui.ColorTokens
import java.util.Locale

/** Converts the persisted 0xAARRGGBB value into a Compose color. */
fun Long.asColor(): Color = Color(this)

fun OverlayAppearance.ValueWeight.asFontWeight(): FontWeight = when (this) {
    OverlayAppearance.ValueWeight.Normal -> FontWeight.Normal
    OverlayAppearance.ValueWeight.Medium -> FontWeight.Medium
    OverlayAppearance.ValueWeight.Bold -> FontWeight.Bold
}

/**
 * One fully resolved overlay reading. The UI layer only has to draw it, so the
 * layout can be swapped without touching sensor plumbing.
 */
data class OverlayMetric(
    val id: String,
    val label: String,
    val value: String,
    val unit: String,
    val secondary: String? = null,
    val progress: Float? = null,
    val color: Color,
    val thresholds: Thresholds? = null,
    val historyValue: Float? = null,
    /** Fixed top of the sparkline. Null lets the graph scale itself. */
    val graphMax: Float? = null,
    /** True when this reading crossed the user's alert limit. */
    val breached: Boolean = false,
)

data class Thresholds(
    val low: Float,
    val medium: Float,
)

/**
 * LibreHardwareMonitor exposes names such as "Core (Tctl/Tdie)". Older
 * monitor builds replaced every character outside [a-zA-Z0-9_ .] with "_",
 * so the same sensor arrived as "Core _Tctl_Tdie_" and an exact lookup for
 * "Core (Tctl" failed. Comparing a normalized form matches both spellings.
 */
private fun String.normalizedSensorName(): String =
    lowercase(Locale.US)
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()

private fun HardwareMonitorData.Sensor.matchesName(name: String): Boolean =
    Name.normalizedSensorName().contains(name.normalizedSensorName())

private fun HardwareMonitorData.sensorFor(
    hardwareType: HardwareMonitorData.HardwareType,
    sensorType: HardwareMonitorData.SensorType,
    vararg names: String,
): HardwareMonitorData.Sensor? {
    val hardwareIds = Hardwares
        .filter { it.HardwareType == hardwareType }
        .map { it.Identifier }
        .toSet()

    // Respect the order of the preferred names ("CPU Package" must win over a
    // random CPU core) before falling back to the first plausible sensor.
    names.forEach { name ->
        Sensors.firstOrNull { sensor ->
            sensor.HardwareIdentifier in hardwareIds &&
                sensor.SensorType == sensorType &&
                sensor.matchesName(name)
        }?.let { return it }
    }
    names.forEach { name ->
        Sensors.firstOrNull { sensor ->
            sensor.SensorType == sensorType &&
                sensor.matchesName(name) &&
                (sensor.HardwareIdentifier.contains("cpu", true) ||
                    sensor.HardwareIdentifier.contains("gpu", true))
        }?.let { return it }
    }

    // Last resort for temperatures: no name matched, but the CPU reports one
    // or more valid thermal sensors. Show the hottest one instead of "—".
    if (sensorType == HardwareMonitorData.SensorType.Temperature) {
        Sensors
            .filter {
                it.HardwareIdentifier in hardwareIds &&
                    it.SensorType == sensorType &&
                    it.Value.isFinite() &&
                    it.Value in 1f..150f
            }
            .maxByOrNull { it.Value }
            ?.let { return it }
    }

    return null
}

/**
 * Picks the GPU that is actually working. On laptops the integrated GPU is
 * often enumerated first, which made the overlay report 0 % load and a cool
 * temperature while the discrete GPU was rendering the game.
 */
private fun HardwareMonitorData.primaryGpuId(): String? {
    val gpuHardwares = Hardwares.filter {
        it.HardwareType == HardwareMonitorData.HardwareType.GpuNvidia ||
            it.HardwareType == HardwareMonitorData.HardwareType.GpuAmd ||
            it.HardwareType == HardwareMonitorData.HardwareType.GpuIntel
    }
    if (gpuHardwares.isEmpty()) return null

    fun loadOf(hardwareId: String): Float = Sensors
        .filter {
            it.HardwareIdentifier == hardwareId &&
                it.SensorType == HardwareMonitorData.SensorType.Load &&
                (it.Name.contains("GPU Core", true) || it.Name.equals("GPU", true))
        }
        .maxOfOrNull { it.Value } ?: 0f

    fun tempOf(hardwareId: String): Float = Sensors
        .filter {
            it.HardwareIdentifier == hardwareId &&
                it.SensorType == HardwareMonitorData.SensorType.Temperature
        }
        .maxOfOrNull { it.Value } ?: 0f

    return gpuHardwares.maxWithOrNull(
        compareBy({ loadOf(it.Identifier) }, { tempOf(it.Identifier) })
    )?.Identifier ?: gpuHardwares.first().Identifier
}

private fun HardwareMonitorData.gpuSensor(
    sensorType: HardwareMonitorData.SensorType,
    vararg names: String,
): HardwareMonitorData.Sensor? {
    val gpuIds = Hardwares
        .filter {
            it.HardwareType == HardwareMonitorData.HardwareType.GpuNvidia ||
                it.HardwareType == HardwareMonitorData.HardwareType.GpuAmd ||
                it.HardwareType == HardwareMonitorData.HardwareType.GpuIntel
        }
        .map { it.Identifier }
        .toSet()

    val primary = primaryGpuId()
    names.forEach { name ->
        Sensors.firstOrNull {
            it.HardwareIdentifier == primary && it.SensorType == sensorType &&
                it.matchesName(name)
        }?.let { return it }
    }
    names.forEach { name ->
        Sensors.firstOrNull {
            it.HardwareIdentifier in gpuIds && it.SensorType == sensorType &&
                it.matchesName(name)
        }?.let { return it }
    }
    return null
}

private fun HardwareMonitorData.networkSensor(namePart: String): HardwareMonitorData.Sensor? {
    val nicIds = Hardwares
        .filter { it.HardwareType == HardwareMonitorData.HardwareType.Network }
        .map { it.Identifier }
        .toSet()
    // Several adapters expose a "Download" sensor (Wi-Fi, Ethernet, virtual
    // switches). The busiest one is the interface the user is actually using.
    return Sensors
        .filter {
            it.HardwareIdentifier in nicIds &&
                it.SensorType == HardwareMonitorData.SensorType.Throughput &&
                it.Name.contains(namePart, ignoreCase = true)
        }
        .maxByOrNull { it.Value }
}

/** Formats a byte-per-second rate into a compact human readable pair. */
fun formatRate(bytesPerSecond: Float, bits: Boolean = false): Pair<String, String> {
    val value = bytesPerSecond.coerceAtLeast(0f) * if (bits) 8f else 1f
    val suffix = if (bits) "bit/s" else "B/s"
    return when {
        value >= 1024f * 1024f * 1024f ->
            String.format(Locale.US, "%.1f", value / (1024f * 1024f * 1024f)) to "G$suffix"
        value >= 1024f * 1024f ->
            String.format(Locale.US, "%.1f", value / (1024f * 1024f)) to "M$suffix"
        value >= 1024f -> String.format(Locale.US, "%.0f", value / 1024f) to "K$suffix"
        else -> String.format(Locale.US, "%.0f", value) to suffix
    }
}

/** Total-transfer sensors are reported in bytes; keep the same unit choice. */
private fun formatTotal(bytes: Float?, bits: Boolean): String? {
    val value = bytes?.takeIf { it > 0f } ?: return null
    val scaled = value * if (bits) 8f else 1f
    val suffix = if (bits) "bit" else "B"
    return when {
        scaled >= 1024f * 1024f * 1024f ->
            String.format(Locale.US, "%.2f", scaled / (1024f * 1024f * 1024f)) + " G$suffix"
        scaled >= 1024f * 1024f ->
            String.format(Locale.US, "%.1f", scaled / (1024f * 1024f)) + " M$suffix"
        else -> String.format(Locale.US, "%.0f", scaled / 1024f) + " K$suffix"
    }
}

/** Average and 1% low FPS from the values observed so far in this session. */
private fun fpsSummary(history: List<Float>, current: Int): String? {
    val samples = history.filter { it > 0f }
    if (samples.size < 3) return null
    val average = samples.sum() / samples.size
    val sorted = samples.sorted()
    val lowIndex = ((sorted.size - 1) * 0.01f).toInt()
    return "avg ${average.toInt()} · 1% low ${sorted[lowIndex].toInt()}"
}

private fun formatTemperature(celsius: Float, decimals: Int): String =
    TemperaturePreferences.format(celsius, decimals.coerceIn(0, 2))

/**
 * The sparkline ceiling for the FPS graph.
 *
 * A fixed 144 clipped every graph on a 165, 240 or 360 Hz panel; the steps
 * below follow the measured rate so the line always uses the full height and
 * still has headroom for a jump.
 */
private fun fpsGraphMax(fps: Int): Float = when {
    fps > 4000 -> 8000f
    fps > 2000 -> 4000f
    fps > 1000 -> 2000f
    fps > 500 -> 1000f
    fps > 240 -> 360f
    fps > 144 -> 240f
    fps > 120 -> 165f
    else -> 144f
}

@Composable
fun buildMetrics(
    data: HardwareMonitorData,
    settings: OverlaySettings,
    appearance: OverlayAppearance,
    fpsHistory: List<Float> = emptyList(),
): List<OverlayMetric> {
    val metrics = mutableListOf<OverlayMetric>()
    val decimals = appearance.decimals.coerceIn(0, 2)

    // ---- FPS / frametime -------------------------------------------------
    if (settings.sensors.framerate.isEnabled) {
        val fps = data.FPS
        val extras = buildList {
            fpsSummary(fpsHistory, fps)?.takeIf { appearance.showFpsAverage }?.let { add(it) }
            if (appearance.showFrametimeInline && data.Frametime > 0f) {
                add(String.format(Locale.US, "%.1f ms", data.Frametime))
            }
        }.joinToString(" · ").ifBlank { null }
        metrics += OverlayMetric(
            id = "fps",
            label = tr("FPS"),
            value = if (fps > 0) "$fps" else "—",
            unit = "fps",
            secondary = extras,
            color = appearance.fpsColor.asColor(),
            historyValue = if (fps > 0) fps.toFloat() else null,
            graphMax = fpsGraphMax(fps),
            breached = appearance.highlightBreaches && fps > 0 && fps < appearance.alertFpsThreshold,
        )
    }

    if (settings.sensors.frametime.isEnabled) {
        val frameTime = data.Frametime
        metrics += OverlayMetric(
            id = "frametime",
            label = tr("Frame time"),
            value = if (frameTime > 0f) String.format(Locale.US, "%.${decimals}f", frameTime) else "—",
            unit = "ms",
            progress = if (frameTime > 0f) (frameTime / 33.34f).coerceIn(0f, 1f) else null,
            color = appearance.fpsColor.asColor(),
            thresholds = Thresholds(0.5f, 0.8f),
            historyValue = if (frameTime > 0f) frameTime else null,
            graphMax = 33.34f,
        )
    }

    // ---- CPU -------------------------------------------------------------
    val cpuTempSensor = settings.sensors.cpuTemp.customReadingId
        .takeIf { it.isNotBlank() }
        ?.let { data.getReading(it) }
        ?: data.sensorFor(
            HardwareMonitorData.HardwareType.Cpu,
            HardwareMonitorData.SensorType.Temperature,
            "CPU Package", "Core (Tctl", "Core Average", "Core Max", "CPU Core"
        )

    if (settings.sensors.cpuTemp.isEnabled) {
        // A zero reading means the monitor could not read the sensor (for
        // example when it runs without elevation); show "—" instead of 0 °C.
        val celsius = cpuTempSensor?.Value?.takeIf { it > 0f }
        metrics += OverlayMetric(
            id = "cpu_temp_${cpuTempSensor?.Identifier ?: "none"}",
            label = tr("CPU temp"),
            value = celsius?.let { formatTemperature(it, decimals) } ?: "—",
            unit = if (celsius != null) TemperaturePreferences.unit.symbol else "",
            progress = celsius?.let { (it / 100f).coerceIn(0f, 1f) },
            color = appearance.cpuColor.asColor(),
            thresholds = settings.sensors.cpuTemp.boundaries.toThresholds(),
            historyValue = celsius,
            graphMax = 100f,
            breached = appearance.highlightBreaches && celsius != null &&
                celsius > appearance.alertTempThreshold,
        )
    }

    if (appearance.showCpuClock) {
        val clockSensor = data.sensorFor(
            HardwareMonitorData.HardwareType.Cpu,
            HardwareMonitorData.SensorType.Clock,
            "CPU Core", "Core", "CPU"
        )
        val ghz = clockSensor?.Value?.takeIf { it > 0f }?.let {
            if (it > 1000f) it / 1000f else it / 100f
        }
        metrics += OverlayMetric(
            id = "cpu_clock",
            label = tr("CPU clock"),
            value = ghz?.let { String.format(Locale.US, "%.2f", it) } ?: "—",
            unit = if (ghz != null) "GHz" else "",
            color = appearance.cpuColor.asColor(),
            historyValue = ghz,
        )
    }

    val cpuUsageSensor = settings.sensors.cpuUsage.customReadingId
        .takeIf { it.isNotBlank() }
        ?.let { data.getReading(it) }
        ?: data.sensorFor(
            HardwareMonitorData.HardwareType.Cpu,
            HardwareMonitorData.SensorType.Load,
            "CPU Total", "CPU Core"
        )

    if (settings.sensors.cpuUsage.isEnabled) {
        val load = cpuUsageSensor?.Value?.coerceIn(0f, 100f)
        metrics += OverlayMetric(
            id = "cpu_usage_${cpuUsageSensor?.Identifier ?: "none"}",
            label = tr("CPU load"),
            value = load?.let { String.format(Locale.US, "%.${decimals}f", it) } ?: "—",
            unit = if (load != null) "%" else "",
            progress = load?.let { it / 100f },
            color = appearance.cpuColor.asColor(),
            thresholds = settings.sensors.cpuUsage.boundaries.toThresholds(),
            historyValue = load,
            graphMax = 100f,
        )
    }

    val cpuPowerSensor = settings.sensors.cpuConsumption.customReadingId
        .takeIf { it.isNotBlank() }
        ?.let { data.getReading(it) }
        ?: data.sensorFor(
            HardwareMonitorData.HardwareType.Cpu,
            HardwareMonitorData.SensorType.Power,
            "Package", "CPU Package", "Cores"
        )

    if (settings.sensors.cpuConsumption.isEnabled) {
        // 0 W is what the monitor reports when the power sensor is
        // unavailable (it needs elevation), so surface it as unknown.
        val power = cpuPowerSensor?.Value?.takeIf { it > 0f }
        metrics += OverlayMetric(
            id = "cpu_power_${cpuPowerSensor?.Identifier ?: "none"}",
            label = tr("CPU power"),
            value = power?.let { String.format(Locale.US, "%.${decimals}f", it) } ?: "—",
            unit = if (power != null) "W" else "",
            color = appearance.cpuColor.asColor(),
            historyValue = power,
        )
    }

    // ---- GPU -------------------------------------------------------------
    val gpuTempSensor = settings.sensors.gpuTemp.customReadingId
        .takeIf { it.isNotBlank() }
        ?.let { data.getReading(it) }
        ?: data.gpuSensor(HardwareMonitorData.SensorType.Temperature, "GPU Core", "GPU Hot Spot", "GPU")

    if (settings.sensors.gpuTemp.isEnabled) {
        val celsius = gpuTempSensor?.Value?.takeIf { it > 0f }
        metrics += OverlayMetric(
            id = "gpu_temp_${gpuTempSensor?.Identifier ?: "none"}",
            label = tr("GPU temp"),
            value = celsius?.let { formatTemperature(it, decimals) } ?: "—",
            unit = if (celsius != null) TemperaturePreferences.unit.symbol else "",
            progress = celsius?.let { (it / 100f).coerceIn(0f, 1f) },
            color = appearance.gpuColor.asColor(),
            thresholds = settings.sensors.gpuTemp.boundaries.toThresholds(),
            historyValue = celsius,
            graphMax = 100f,
            breached = appearance.highlightBreaches && celsius != null &&
                celsius > appearance.alertTempThreshold,
        )
    }

    val gpuUsageSensor = settings.sensors.gpuUsage.customReadingId
        .takeIf { it.isNotBlank() }
        ?.let { data.getReading(it) }
        ?: data.gpuSensor(HardwareMonitorData.SensorType.Load, "GPU Core", "GPU")

    if (settings.sensors.gpuUsage.isEnabled) {
        val load = gpuUsageSensor?.Value?.coerceIn(0f, 100f)
        metrics += OverlayMetric(
            id = "gpu_usage_${gpuUsageSensor?.Identifier ?: "none"}",
            label = tr("GPU load"),
            value = load?.let { String.format(Locale.US, "%.${decimals}f", it) } ?: "—",
            unit = if (load != null) "%" else "",
            progress = load?.let { it / 100f },
            color = appearance.gpuColor.asColor(),
            thresholds = settings.sensors.gpuUsage.boundaries.toThresholds(),
            historyValue = load,
            graphMax = 100f,
        )
    }

    // ---- VRAM ------------------------------------------------------------
    val vramLoadSensor = settings.sensors.vramUsage.customReadingId
        .takeIf { it.isNotBlank() }
        ?.let { data.getReading(it) }
        ?: data.gpuSensor(HardwareMonitorData.SensorType.Load, "GPU Memory", "Memory")

    val vramUsedSensor = settings.sensors.totalVramUsed.customReadingId
        .takeIf { it.isNotBlank() }
        ?.let { data.getReading(it) }
        ?: data.gpuSensor(HardwareMonitorData.SensorType.Data, "GPU Memory Used", "D3D Dedicated Memory Used")

    val vramPercent = when {
        vramLoadSensor != null -> vramLoadSensor.Value.coerceIn(0f, 100f)
        else -> null
    }
    val vramUsedGb = vramUsedSensor?.Value?.div(1024f * 1024f * 1024f)

    if (settings.sensors.vramUsage.isEnabled) {
        val used = vramUsedGb
        val percent = vramPercent
        metrics += OverlayMetric(
            id = "vram_${vramLoadSensor?.Identifier ?: vramUsedSensor?.Identifier ?: "none"}",
            label = tr("VRAM"),
            value = used?.let { String.format(Locale.US, "%.${decimals}f", it) } ?: "—",
            unit = if (used != null) "GB" else "",
            secondary = percent?.takeIf { it > 0f }?.let { String.format(Locale.US, "%.0f%%", it) },
            progress = percent?.let { (it / 100f).coerceIn(0f, 1f) },
            color = appearance.gpuColor.asColor(),
            thresholds = settings.sensors.vramUsage.boundaries.toThresholds(),
            historyValue = percent,
            graphMax = 100f,
        )
    }

    val gpuPowerSensor = settings.sensors.gpuConsumption.customReadingId
        .takeIf { it.isNotBlank() }
        ?.let { data.getReading(it) }
        ?: data.gpuSensor(HardwareMonitorData.SensorType.Power, "GPU Package", "GPU Power", "GPU")

    if (settings.sensors.gpuConsumption.isEnabled) {
        val power = gpuPowerSensor?.Value?.takeIf { it > 0f }
        metrics += OverlayMetric(
            id = "gpu_power_${gpuPowerSensor?.Identifier ?: "none"}",
            label = tr("GPU power"),
            value = power?.let { String.format(Locale.US, "%.${decimals}f", it) } ?: "—",
            unit = if (power != null) "W" else "",
            color = appearance.gpuColor.asColor(),
            historyValue = power,
        )
    }

    if (appearance.showFanSensor) {
        val fanSensor = data.gpuSensor(HardwareMonitorData.SensorType.Fan, "GPU Fan", "Fan")
            ?: data.sensorFor(HardwareMonitorData.HardwareType.Cpu, HardwareMonitorData.SensorType.Fan, "Fan")
        val rpm = fanSensor?.Value?.takeIf { it > 0f }
        metrics += OverlayMetric(
            id = "fan",
            label = tr("Fan"),
            value = rpm?.let { String.format(Locale.US, "%.0f", it) } ?: "—",
            unit = if (rpm != null) "RPM" else "",
            color = appearance.gpuColor.asColor(),
            historyValue = rpm,
        )
    }

    // ---- RAM -------------------------------------------------------------
    if (settings.sensors.ramUsage.isEnabled) {
        val used = data.RamUsage
        val total = data.RamTotal
        metrics += OverlayMetric(
            id = "ram",
            label = tr("RAM"),
            value = String.format(Locale.US, "%.${decimals}f", used),
            unit = "GB",
            secondary = if (appearance.showUsedTotal && total > 0f) {
                String.format(Locale.US, "/ %.${decimals}f GB", total)
            } else null,
            progress = data.RamUsagePercent,
            color = appearance.ramColor.asColor(),
            thresholds = settings.sensors.ramUsage.boundaries.toThresholds(),
            historyValue = data.RamUsagePercent,
            graphMax = 100f,
        )
    }

    // ---- Network ---------------------------------------------------------
    val downSensor = if (appearance.networkAutoInterface) {
        data.bestNetworkSensor(upload = false)
    } else {
        settings.sensors.downRate.customReadingId
            .takeIf { it.isNotBlank() }
            ?.let { data.getReading(it) }
            ?: data.networkSensor("Download")
    }

    fun totalTransfer(direction: String): Float? = data.Sensors
        .filter {
            it.SensorType == HardwareMonitorData.SensorType.Data &&
                it.Name.contains("total", true) &&
                it.Name.contains(direction, true)
        }
        .maxByOrNull { it.Value }?.Value

    if (settings.sensors.downRate.isEnabled) {
        val rate = downSensor?.Value
        val formatted = rate?.let { formatRate(it, appearance.networkBits) }
        metrics += OverlayMetric(
            id = "net_down_${downSensor?.Identifier ?: "none"}",
            label = "↓ ${tr("Download")}",
            value = formatted?.first ?: "—",
            unit = formatted?.second ?: "",
            secondary = if (appearance.showTotals) {
                formatTotal(totalTransfer("download"), appearance.networkBits)?.let {
                    tr("Total") + ": " + it
                }
            } else null,
            color = appearance.netColor.asColor(),
            historyValue = rate,
        )
    }

    val upSensor = if (appearance.networkAutoInterface) {
        data.bestNetworkSensor(upload = true)
    } else {
        settings.sensors.upRate.customReadingId
            .takeIf { it.isNotBlank() }
            ?.let { data.getReading(it) }
            ?: data.networkSensor("Upload")
    }

    if (settings.sensors.upRate.isEnabled) {
        val rate = upSensor?.Value
        val formatted = rate?.let { formatRate(it, appearance.networkBits) }
        metrics += OverlayMetric(
            id = "net_up_${upSensor?.Identifier ?: "none"}",
            label = "↑ ${tr("Upload")}",
            value = formatted?.first ?: "—",
            unit = formatted?.second ?: "",
            secondary = if (appearance.showTotals) {
                formatTotal(totalTransfer("upload"), appearance.networkBits)?.let {
                    tr("Total") + ": " + it
                }
            } else null,
            color = appearance.netColor.asColor(),
            historyValue = rate,
        )
    }

    return metrics
}

private fun OverlaySettings.Sensor.GraphSensor.Boundaries.toThresholds() = Thresholds(
    low = low / 100f,
    medium = medium / 100f,
)

/** Final accent color for a tile, honouring the selected accent mode. */
fun OverlayMetric.resolvedColor(appearance: OverlayAppearance): Color = when (appearance.accentMode) {
    OverlayAppearance.AccentMode.Uniform -> appearance.accentColor.asColor()
    OverlayAppearance.AccentMode.PerMetric -> color
    OverlayAppearance.AccentMode.Threshold -> {
        if (progress == null || thresholds == null) {
            color
        } else if (progress <= thresholds.low) {
            appearance.goodColor.asColor()
        } else if (progress <= thresholds.medium) {
            appearance.warningColor.asColor()
        } else {
            appearance.criticalColor.asColor()
        }
    }
}

/** Neutral fallback used if the monitor has no reading yet. */
val FallbackMetricColor: Color get() = ColorTokens.OffWhite
