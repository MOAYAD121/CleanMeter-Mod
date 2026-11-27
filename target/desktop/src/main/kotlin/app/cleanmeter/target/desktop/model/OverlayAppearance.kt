package app.cleanmeter.target.desktop.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/**
 * Every visual property of the in-game overlay. All values are persisted with
 * the rest of [OverlaySettings], and every field below is exposed in the
 * "Customize" settings tab, so the user can build their own look.
 *
 * Colors are stored as 0xAARRGGBB longs to keep the model free of Compose
 * types and safely serializable.
 */
@Serializable
@Immutable
data class OverlayAppearance(
    // ---- Palette -------------------------------------------------------
    val accentColor: Long = 0xFF35E0C0,
    val backgroundColor: Long = 0xFF0E1116,
    val backgroundAccentColor: Long = 0xFF1A2230,
    val textColor: Long = 0xFFFFFFFF,
    val labelColor: Long = 0xFF8FA0B3,
    val unitColor: Long = 0xFFD8E2EC,
    val borderColor: Long = 0x33FFFFFF,
    val goodColor: Long = 0xFF37D67A,
    val warningColor: Long = 0xFFFFC857,
    val criticalColor: Long = 0xFFFF5C5C,
    val fpsColor: Long = 0xFF35E0C0,
    val cpuColor: Long = 0xFFB18CFF,
    val gpuColor: Long = 0xFFFFC857,
    val ramColor: Long = 0xFF55A6FF,
    val netColor: Long = 0xFF7BE495,
    val tileFillColor: Long = 0x14FFFFFF,

    // ---- Background & frame -------------------------------------------
    val backgroundStyle: BackgroundStyle = BackgroundStyle.Gradient,
    val accentMode: AccentMode = AccentMode.PerMetric,
    val cornerRadius: Int = 16,
    val borderWidth: Int = 1,
    val tileBackgroundEnabled: Boolean = true,
    val borderEnabled: Boolean = true,
    val dividerEnabled: Boolean = true,
    val shadowEnabled: Boolean = true,

    // ---- Layout & geometry --------------------------------------------
    val layout: OverlayLayout = OverlayLayout.Cards,
    val density: OverlayDensity = OverlayDensity.Normal,
    val globalScale: Float = 1f,
    val overlayPadding: Int = 8,
    val tilePaddingHorizontal: Int = 10,
    val tilePaddingVertical: Int = 8,
    val tileSpacing: Int = 8,
    val minTileWidth: Int = 124,

    // ---- Typography ----------------------------------------------------
    val valueFontSize: Int = 18,
    val labelFontSize: Int = 10,
    val unitFontSize: Int = 10,
    val valueWeight: ValueWeight = ValueWeight.Bold,
    val monospaceNumbers: Boolean = true,
    val uppercaseLabels: Boolean = true,
    val labelPosition: LabelPosition = LabelPosition.Top,
    val decimals: Int = 1,
    val fpsDecimals: Int = 0,

    // ---- Elements ------------------------------------------------------
    val showIcons: Boolean = true,
    val showLabels: Boolean = true,
    val showUnits: Boolean = true,
    val showHeader: Boolean = true,
    val showClock: Boolean = true,
    val showSessionTime: Boolean = false,
    val showUsedTotal: Boolean = true,
    val showProgress: Boolean = true,
    val valueGlow: Boolean = false,

    // ---- Progress & graphs --------------------------------------------
    val progressSize: Int = 24,
    val progressThickness: Int = 3,
    val graphStyle: GraphStyle = GraphStyle.Area,
    val graphWidth: Int = 64,
    val graphHeight: Int = 22,

    // ---- New: shapes & merge ------------------------------------------
    val tileShape: TileShape = TileShape.Rounded,
    val mixedTileShapes: Boolean = false,

    // ---- New: network accuracy ----------------------------------------
    val networkAutoInterface: Boolean = true,
    val networkSmoothing: Float = 0.35f,

    // ---- New: frame capture fallback ----------------------------------
    val showMonitorRefreshRate: Boolean = false,

    // ---- New: modes ---------------------------------------------------
    val miniMode: Boolean = false,
    val showExtraMetrics: Boolean = false,
    val showLowFps: Boolean = false,
    val perTileOpacity: Float = 1f,
    val autoHideWhenIdle: Boolean = false,
    val soundAlerts: Boolean = false,
    val alertFpsThreshold: Int = 30,
    val alertTempThreshold: Int = 85,

    // ---- Added in 1.4.0 -------------------------------------------------
    /** Tint a reading red when it crosses its FPS/temperature alert limit. */
    val highlightBreaches: Boolean = false,
    /** Show average FPS and the 1% low under the FPS value. */
    val showFpsAverage: Boolean = false,
    /** Show the current frame time beside the FPS value. */
    val showFrametimeInline: Boolean = false,
    val clock24h: Boolean = true,
    val showDate: Boolean = false,
    /** Replaces the fixed "CLEAN METER" header text. */
    val headerTitle: String = "CLEAN METER",
    val labelAlign: TextAlign = TextAlign.Start,
    val valueAlign: TextAlign = TextAlign.Start,
    val metricOrder: MetricOrder = MetricOrder.Default,
    /** Drop tiles whose reading is unavailable ("—"). */
    val hideUnknown: Boolean = false,
    /** Network rates in Mbit/s instead of MB/s. */
    val networkBits: Boolean = false,
    /** Total received / sent bytes shown under the network rates. */
    val showTotals: Boolean = false,
    /** Smooth each sparkline point with an EMA. 0 disables it. */
    val graphSmoothing: Float = 0f,
    /** Draw graph bars from zero instead of from the lowest point. */
    val graphBaseline: Boolean = false,
    /** Follow the maximum observed value instead of a fixed ceiling. */
    val graphAutoScale: Boolean = true,
    val showFanSensor: Boolean = false,
    val showCpuClock: Boolean = false,
) {
    @Serializable
    @Immutable
    enum class BackgroundStyle { Solid, Gradient, Glass, None }

    @Serializable
    @Immutable
    enum class AccentMode { PerMetric, Uniform, Threshold }

    @Serializable
    @Immutable
    enum class OverlayLayout { Strip, Cards, Grid, Minimal }

    @Serializable
    @Immutable
    enum class OverlayDensity(val scale: Float) {
        Compact(0.85f),
        Normal(1f),
        Comfortable(1.15f)
    }

    @Serializable
    @Immutable
    enum class ValueWeight { Normal, Medium, Bold }

    @Serializable
    @Immutable
    enum class LabelPosition { Top, Inline }

    @Serializable
    @Immutable
    enum class GraphStyle { Line, Area, Bars, None }

    @Serializable
    @Immutable
    enum class TileShape { Rounded, Pill, Square, CutCorner, Circle, Mixed }

    /** Simple alignment used by labels and values; mirrors Compose TextAlign. */
    @Serializable
    @Immutable
    enum class TextAlign { Start, Center, End }

    @Serializable
    @Immutable
    enum class MetricOrder { Default, Alphabetical, Reverse }

    @Serializable
    @Immutable
    enum class ThemePreset(val label: String) {
        Midnight("Midnight"),
        Neon("Neon"),
        Ember("Ember"),
        Forest("Forest"),
        Cyberpunk("Cyberpunk"),
        Amber("Amber"),
        Mono("Mono"),
        Daylight("Daylight"),
        Rose("Rose"),
        Ocean("Ocean"),
        Matrix("Matrix"),
        Frost("Frost"),
        Vapor("Vapor")
    }

    /**
     * Applies one of the built-in palettes while keeping the user's layout and
     * size choices untouched.
     */
    fun withPreset(preset: ThemePreset): OverlayAppearance = when (preset) {
        ThemePreset.Midnight -> copy(
            accentColor = 0xFF35E0C0,
            backgroundColor = 0xFF0E1116,
            backgroundAccentColor = 0xFF1A2230,
            textColor = 0xFFFFFFFF,
            labelColor = 0xFF8FA0B3,
            unitColor = 0xFFD8E2EC,
            borderColor = 0x33FFFFFF,
            goodColor = 0xFF37D67A,
            warningColor = 0xFFFFC857,
            criticalColor = 0xFFFF5C5C,
            fpsColor = 0xFF35E0C0,
            cpuColor = 0xFFB18CFF,
            gpuColor = 0xFFFFC857,
            ramColor = 0xFF55A6FF,
            netColor = 0xFF7BE495,
            tileFillColor = 0x14FFFFFF,
            backgroundStyle = BackgroundStyle.Gradient,
        )

        ThemePreset.Neon -> copy(
            accentColor = 0xFF00E5FF,
            backgroundColor = 0xF2050110,
            backgroundAccentColor = 0xF2140533,
            textColor = 0xFFFFFFFF,
            labelColor = 0xFF9B8CC4,
            unitColor = 0xFFE6D9FF,
            borderColor = 0x6600E5FF,
            goodColor = 0xFF39FF88,
            warningColor = 0xFFFFE066,
            criticalColor = 0xFFFF3D9A,
            fpsColor = 0xFF00E5FF,
            cpuColor = 0xFFFF3D9A,
            gpuColor = 0xFFFFE066,
            ramColor = 0xFF7A5CFF,
            netColor = 0xFF39FF88,
            tileFillColor = 0x2200E5FF,
            backgroundStyle = BackgroundStyle.Gradient,
        )

        ThemePreset.Ember -> copy(
            accentColor = 0xFFFF8A3D,
            backgroundColor = 0xF2150B06,
            backgroundAccentColor = 0xF22B130A,
            textColor = 0xFFFFF4EA,
            labelColor = 0xFFC09A80,
            unitColor = 0xFFFFD9BF,
            borderColor = 0x55FF8A3D,
            goodColor = 0xFF8BD450,
            warningColor = 0xFFFFB020,
            criticalColor = 0xFFFF453A,
            fpsColor = 0xFFFF8A3D,
            cpuColor = 0xFFFF5E3A,
            gpuColor = 0xFFFFC857,
            ramColor = 0xFFE07A5F,
            netColor = 0xFF9BD46B,
            tileFillColor = 0x1FFFF8A3D,
            backgroundStyle = BackgroundStyle.Gradient,
        )

        ThemePreset.Forest -> copy(
            accentColor = 0xFF6FD08C,
            backgroundColor = 0xF207120C,
            backgroundAccentColor = 0xF2112418,
            textColor = 0xFFF0FFF4,
            labelColor = 0xFF87A593,
            unitColor = 0xFFD2EBDC,
            borderColor = 0x446FD08C,
            goodColor = 0xFF6FD08C,
            warningColor = 0xFFE7C65B,
            criticalColor = 0xFFE05B4B,
            fpsColor = 0xFF6FD08C,
            cpuColor = 0xFF8FB8FF,
            gpuColor = 0xFFE7C65B,
            ramColor = 0xFF56B4A5,
            netColor = 0xFF9ED97A,
            tileFillColor = 0x14FFFFFF,
            backgroundStyle = BackgroundStyle.Gradient,
        )

        ThemePreset.Cyberpunk -> copy(
            accentColor = 0xFFF7FF00,
            backgroundColor = 0xF20B0016,
            backgroundAccentColor = 0xF2260038,
            textColor = 0xFFFFFFFF,
            labelColor = 0xFFB08BD9,
            unitColor = 0xFFF7FF00,
            borderColor = 0x66F7FF00,
            goodColor = 0xFF00FFC8,
            warningColor = 0xFFF7FF00,
            criticalColor = 0xFFFF0055,
            fpsColor = 0xFFF7FF00,
            cpuColor = 0xFFFF00A8,
            gpuColor = 0xFF00FFC8,
            ramColor = 0xFF7B61FF,
            netColor = 0xFF00FFC8,
            tileFillColor = 0x22F7FF00,
            backgroundStyle = BackgroundStyle.Gradient,
        )

        ThemePreset.Amber -> copy(
            accentColor = 0xFFFFB000,
            backgroundColor = 0xF2100C02,
            backgroundAccentColor = 0xF2221803,
            textColor = 0xFFFFF8E1,
            labelColor = 0xFFBFA374,
            unitColor = 0xFFFFD97A,
            borderColor = 0x55FFB000,
            goodColor = 0xFF8BC34A,
            warningColor = 0xFFFFB000,
            criticalColor = 0xFFFF5252,
            fpsColor = 0xFFFFB000,
            cpuColor = 0xFFFF8F00,
            gpuColor = 0xFFFFD54F,
            ramColor = 0xFFBCAAA4,
            netColor = 0xFFAED581,
            tileFillColor = 0x1FFFFFB000,
            backgroundStyle = BackgroundStyle.Gradient,
        )

        ThemePreset.Mono -> copy(
            accentColor = 0xFFE6E6E6,
            backgroundColor = 0xF2121212,
            backgroundAccentColor = 0xF21F1F1F,
            textColor = 0xFFFFFFFF,
            labelColor = 0xFF9E9E9E,
            unitColor = 0xFFD6D6D6,
            borderColor = 0x33FFFFFF,
            goodColor = 0xFFD6D6D6,
            warningColor = 0xFFEDEDED,
            criticalColor = 0xFFFFFFFF,
            fpsColor = 0xFFFFFFFF,
            cpuColor = 0xFFD6D6D6,
            gpuColor = 0xFFBFBFBF,
            ramColor = 0xFFA8A8A8,
            netColor = 0xFFE0E0E0,
            tileFillColor = 0x14FFFFFF,
            backgroundStyle = BackgroundStyle.Solid,
        )

        ThemePreset.Daylight -> copy(
            accentColor = 0xFF0E7C66,
            backgroundColor = 0xF2F4F7FA,
            backgroundAccentColor = 0xF2E3ECF5,
            textColor = 0xFF101418,
            labelColor = 0xFF5B6B7B,
            unitColor = 0xFF2A3644,
            borderColor = 0x33000000,
            goodColor = 0xFF1A8F4C,
            warningColor = 0xFFB77900,
            criticalColor = 0xFFC62828,
            fpsColor = 0xFF0E7C66,
            cpuColor = 0xFF6A3FC4,
            gpuColor = 0xFFB77900,
            ramColor = 0xFF1565C0,
            netColor = 0xFF2E7D32,
            tileFillColor = 0x0D000000,
            backgroundStyle = BackgroundStyle.Gradient,
        )

        ThemePreset.Rose -> copy(
            accentColor = 0xFFFF5B92,
            backgroundColor = 0xF21A0B14,
            backgroundAccentColor = 0xF22A1020,
            textColor = 0xFFFFF4F7,
            labelColor = 0xFFD39BAA,
            unitColor = 0xFFFFD9E3,
            borderColor = 0x66FF5B92,
            goodColor = 0xFF62D68A,
            warningColor = 0xFFFFC857,
            criticalColor = 0xFFFF5C5C,
            fpsColor = 0xFFFF5B92,
            cpuColor = 0xFFFF8FB8,
            gpuColor = 0xFFFFC857,
            ramColor = 0xFFB18CFF,
            netColor = 0xFF62D68A,
            tileFillColor = 0x20FF5B92,
            backgroundStyle = BackgroundStyle.Gradient,
        )

        ThemePreset.Ocean -> copy(
            accentColor = 0xFF38BDF8,
            backgroundColor = 0xF2081723,
            backgroundAccentColor = 0xF20F2A3D,
            textColor = 0xFFF0F9FF,
            labelColor = 0xFF8AA9BF,
            unitColor = 0xFFC7E6F7,
            borderColor = 0x5538BDF8,
            goodColor = 0xFF34D399,
            warningColor = 0xFFFBBF24,
            criticalColor = 0xFFFB7185,
            fpsColor = 0xFF38BDF8,
            cpuColor = 0xFF818CF8,
            gpuColor = 0xFFFBBF24,
            ramColor = 0xFF22D3EE,
            netColor = 0xFF34D399,
            tileFillColor = 0x1438BDF8,
            backgroundStyle = BackgroundStyle.Gradient,
        )

        ThemePreset.Matrix -> copy(
            accentColor = 0xFF39FF14,
            backgroundColor = 0xF2040A04,
            backgroundAccentColor = 0xF20A160A,
            textColor = 0xFFD6FFD0,
            labelColor = 0xFF7FA878,
            unitColor = 0xFFB6FFAE,
            borderColor = 0x5539FF14,
            goodColor = 0xFF39FF14,
            warningColor = 0xFFE8FF4A,
            criticalColor = 0xFFFF5C5C,
            fpsColor = 0xFF39FF14,
            cpuColor = 0xFF9DFF4A,
            gpuColor = 0xFFE8FF4A,
            ramColor = 0xFF4AFFC3,
            netColor = 0xFF39FF14,
            tileFillColor = 0x1A39FF14,
            backgroundStyle = BackgroundStyle.Solid,
        )

        ThemePreset.Frost -> copy(
            accentColor = 0xFF67E8F9,
            backgroundColor = 0xF2EAF6FF,
            backgroundAccentColor = 0xF2D8ECF8,
            textColor = 0xFF083344,
            labelColor = 0xFF5C8394,
            unitColor = 0xFF155E75,
            borderColor = 0x3367E8F9,
            goodColor = 0xFF10B981,
            warningColor = 0xFFD97706,
            criticalColor = 0xFFE11D48,
            fpsColor = 0xFF0891B2,
            cpuColor = 0xFF6366F1,
            gpuColor = 0xFFD97706,
            ramColor = 0xFF0284C7,
            netColor = 0xFF059669,
            tileFillColor = 0x0D67E8F9,
            backgroundStyle = BackgroundStyle.Glass,
        )

        ThemePreset.Vapor -> copy(
            accentColor = 0xFFC084FC,
            backgroundColor = 0xF2140B24,
            backgroundAccentColor = 0xF2261240,
            textColor = 0xFFF5F0FF,
            labelColor = 0xFFB8A3D9,
            unitColor = 0xFFE4D7FF,
            borderColor = 0x66C084FC,
            goodColor = 0xFF67E8F9,
            warningColor = 0xFFF472B6,
            criticalColor = 0xFFFB7185,
            fpsColor = 0xFFC084FC,
            cpuColor = 0xFFF472B6,
            gpuColor = 0xFF67E8F9,
            ramColor = 0xFF818CF8,
            netColor = 0xFF67E8F9,
            tileFillColor = 0x20C084FC,
            backgroundStyle = BackgroundStyle.Gradient,
        )
    }
}
