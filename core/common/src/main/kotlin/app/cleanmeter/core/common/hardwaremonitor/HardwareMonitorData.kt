package app.cleanmeter.core.common.hardwaremonitor

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
data class HardwareMonitorData(
    val LastPollTime: Long,
    val Hardwares: List<Hardware>,
    val Sensors: List<Sensor>,
    val PresentMonApps: List<String>,
) {
    @Serializable
    data class Hardware(
        val Name: String,
        val Identifier: String,
        val HardwareType: HardwareType
    )

    @Serializable
    data class Sensor(
        val Name: String,
        val Identifier: String,
        val HardwareIdentifier: String,
        val SensorType: SensorType,
        val Value: Float
    )

    enum class HardwareType(val value: Int) {
        Motherboard(0),
        SuperIO(1),
        Cpu(2),
        Memory(3),
        GpuNvidia(4),
        GpuAmd(5),
        GpuIntel(6),
        Storage(7),
        Network(8),
        Cooler(9),
        EmbeddedController(10),
        Psu(11),
        Battery(12),
        PowerMonitor(13),
        Unknown(14);

        companion object {
            fun fromValue(value: Int): HardwareType = entries.firstOrNull { it.value == value } ?: Unknown
        }
    }

    enum class SensorType(val value: Int) {
        Voltage(0),
        Current(1),
        Power(2),
        Clock(3),
        Temperature(4),
        Load(5),
        Frequency(6),
        Fan(7),
        Flow(8),
        Control(9),
        Level(10),
        Factor(11),
        Data(12),
        Throughput(13),
        TimeSpan(14),
        Timing(15),
        Energy(16),
        Noise(17),
        Conductivity(18),
        Humidity(19),
        Unknown(20)
        ;

        companion object {
            fun fromValue(value: Int): SensorType = entries.firstOrNull { it.value == value } ?: Unknown
        }
    }
}

fun HardwareMonitorData.gpuReadings() = readings("GPU")
fun HardwareMonitorData.cpuReadings() = readings("CPU")
fun HardwareMonitorData.networkReadings() = readings("/nic/")
fun HardwareMonitorData.readings(namePart: String): List<HardwareMonitorData.Sensor> {
    return Sensors.filter { it.Identifier.contains(namePart, true) || it.Name.contains(namePart, true) }
        .sortedBy { it.SensorType }
}
fun HardwareMonitorData.getReading(identifier: String) = Sensors.firstOrNull { it.Identifier == identifier }
fun HardwareMonitorData.getReading(identifier: String, namePart: String) = Sensors.firstOrNull { it.Identifier == identifier && it.Name.contains(namePart, true) }

/**
 * Picks the busiest network interface from the LibreHardwareMonitor throughput
 * sensors. Matching "DL"/"UP" in the sensor name never worked: the library
 * reports "Download Speed"/"Upload Speed" as SensorType.Throughput. The
 * identifier suffixes (/0 download, /1 upload) cover builds that translate
 * those names.
 */
fun HardwareMonitorData.bestNetworkSensor(upload: Boolean): HardwareMonitorData.Sensor? {
    val direction = if (upload) "upload" else "download"
    val shortDirection = if (upload) "up" else "down"
    return Sensors.filter { sensor ->
        val name = sensor.Name.lowercase()
        val identifier = sensor.Identifier.lowercase()
        sensor.SensorType == HardwareMonitorData.SensorType.Throughput && (
            name.contains(direction) ||
                name.contains(shortDirection) ||
                name.contains("rate") ||
                identifier.contains(shortDirection) ||
                identifier.endsWith(if (upload) "/1" else "/0")
            )
    }.maxByOrNull { it.Value }
}

val HardwareMonitorData.FPS: Int
    get() {
        // The monitor reports the average over the last second, which is what
        // RTSS and PresentMon's own statistics show. Fall back to the last
        // frame time for older monitor builds that do not send it.
        //
        // The ceiling only rejects nonsense: a game with vsync off can present
        // thousands of frames per second (The Messenger measured ~2020 fps on
        // the test machine), and capping that at 480 would show a wrong number.
        val average = getReading("/presentmon/fps")?.Value ?: 0f
        if (average.isFinite() && average > 0f) {
            return average.roundToInt().coerceIn(0, 9999)
        }

        val frameTime = Frametime
        if (frameTime <= 0f) return 0
        return (1000f / frameTime).roundToInt().coerceIn(0, 9999)
    }

val HardwareMonitorData.Frametime: Float
    get() {
        val value = getReading("/presentmon/frametime")?.Value ?: 0f
        if (!value.isFinite() || value <= 0f) return 0f
        return value.coerceAtMost(1000f)
    }

private const val BYTES_PER_GIB = 1073741824f

/**
 * Reads one of the physical memory sensors.
 *
 * LibreHardwareMonitor exposes "Memory Used" and "Memory Available" both for
 * the physical RAM hardware (/ram) and for the page file ("Virtual Memory",
 * /vram). Matching by name alone therefore picked the page file first and the
 * RAM reading was wrong by gigabytes. The hardware type disambiguates them.
 */
private fun HardwareMonitorData.physicalRamReading(name: String): Float? {
    // LibreHardwareMonitor lists "Virtual Memory" (/vram), "Total Memory"
    // (/ram) and every DIMM as HardwareType.Memory. Only /ram carries the
    // physical used/available counters; the DIMMs carry size/speed and /vram
    // is the page file. Matching by hardware type alone still picked /vram.
    val ramIds = Hardwares
        .filter {
            it.HardwareType == HardwareMonitorData.HardwareType.Memory &&
                (it.Identifier == "/ram" || it.Name.equals("Total Memory", true))
        }
        .map { it.Identifier }
        .toSet()
    val physical = Sensors.firstOrNull {
        it.Name == name && it.HardwareIdentifier in ramIds
    }
    if (physical != null) {
        return physical.Value
    }
    // A monitor that does not name its RAM hardware exactly: use any memory
    // hardware except the page file and the individual DIMMs.
    val fallback = Sensors.firstOrNull {
        it.Name == name &&
            it.HardwareIdentifier != "/vram" &&
            !it.HardwareIdentifier.startsWith("/vram/") &&
            !it.HardwareIdentifier.startsWith("/memory/") &&
            Hardwares.any { hardware ->
                hardware.Identifier == it.HardwareIdentifier &&
                    hardware.HardwareType == HardwareMonitorData.HardwareType.Memory
            }
    }
    if (fallback != null) {
        return fallback.Value
    }
    // Last resort for an old monitor that sent no hardware list at all.
    if (Hardwares.isNotEmpty()) {
        return null
    }
    return Sensors.firstOrNull { it.Name == name }?.Value
}

val HardwareMonitorData.RamUsedBytes: Float
    get() = physicalRamReading("Memory Used")?.coerceAtLeast(0f) ?: 0f

val HardwareMonitorData.RamAvailableBytes: Float
    get() = physicalRamReading("Memory Available")?.coerceAtLeast(0f) ?: 0f

val HardwareMonitorData.RamTotalBytes: Float
    get() = RamUsedBytes + RamAvailableBytes

/**
 * Used RAM in GiB. The monitor reports this sensor in bytes; the old overlay
 * printed the raw byte count followed by "GB".
 */
val HardwareMonitorData.RamUsage: Float
    get() = RamUsedBytes / BYTES_PER_GIB

val HardwareMonitorData.RamTotal: Float
    get() = RamTotalBytes / BYTES_PER_GIB

val HardwareMonitorData.RamUsagePercent: Float
    get() {
        val total = RamTotalBytes
        if (total <= 0f) return 0f
        return (RamUsedBytes / total).coerceIn(0f, 1f)
    }