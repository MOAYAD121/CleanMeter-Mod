package app.cleanmeterfork.phone;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Every visual and behavioural choice of the floating panel, persisted in the
 * same preferences file the rest of the app uses.
 *
 * The desktop overlay exposes its appearance through OverlayAppearance (palette,
 * frame, layout, typography, elements, progress, graphs) and its readings
 * through OverlaySettings.Sensors. This class mirrors those choices one to one
 * on the phone and adds the phone-only extras that make sense on a touch
 * screen: orientation, refresh interval, position lock, a custom title, a
 * temperature unit, bit/s network rates and a per-reading on/off switch.
 */
final class OverlayConfig {

    static final String PREFIX = "ov_";

    // ---- Theme presets -------------------------------------------------
    static final String[] PRESETS = {
            "midnight", "neon", "ember", "forest",
            "cyberpunk", "amber", "mono", "daylight",
            "rose", "ocean", "matrix", "frost", "vapor"
    };

    // ---- Option ids ----------------------------------------------------
    static final String[] BACKGROUND_STYLES = {"gradient", "solid", "glass", "none"};
    static final String[] ACCENT_MODES = {"per_metric", "uniform", "threshold"};
    static final String[] LAYOUTS = {"strip", "cards", "grid", "minimal"};
    static final String[] DENSITIES = {"compact", "normal", "comfortable"};
    static final String[] VALUE_WEIGHTS = {"normal", "medium", "bold"};
    static final String[] LABEL_POSITIONS = {"top", "inline"};
    static final String[] PROGRESS_TYPES = {"circular", "bar", "none"};
    static final String[] GRAPH_STYLES = {"line", "area", "bars", "none"};
    static final String[] TILE_SHAPES = {"rounded", "pill", "square", "cut", "circle", "mixed"};
    static final String[] ALIGNMENTS = {"start", "center", "end"};
    static final String[] METRIC_ORDERS = {"default", "alphabetical", "reverse"};
    static final String[] ORIENTATIONS = {"auto", "vertical", "horizontal"};
    static final String[] GRADIENT_DIRECTIONS = {"vertical", "horizontal", "diagonal"};
    static final String[] TEMPERATURE_UNITS = {"c", "f"};
    static final int[] REFRESH_INTERVALS = {250, 500, 1000, 2000};

    // ---- Colour slots --------------------------------------------------
    static final String[] COLOR_KEYS = {
            "accent", "background", "background_accent", "text", "label", "unit",
            "border", "good", "warning", "critical", "fps", "cpu", "gpu",
            "ram", "net", "tile"
    };

    /** The 24 swatches offered by the desktop Customize tab. */
    static final int[] SWATCHES = {
            0xFFFFFFFF, 0xFFE6E6E6, 0xFF9E9E9E, 0xFFCBD5E1,
            0xFF35E0C0, 0xFF2ED3B7, 0xFF37D67A, 0xFF7BE495,
            0xFFFFC857, 0xFFFFB000, 0xFFFF8A3D, 0xFFFF5C5C,
            0xFFFF3D9A, 0xFFB18CFF, 0xFF7A5CFF, 0xFF55A6FF,
            0xFF00E5FF, 0xFF1565C0, 0xFF0E7C66, 0xFF101418,
            0xFF0E1116, 0xFF1A2230, 0xFF8FA0B3, 0xFF000000
    };

    // ---- Readings ------------------------------------------------------
    static final String[] METRICS = {
            "fps", "frametime", "cpu_load", "cpu_clock", "cpu_max", "cpu_temp",
            "cpu_governor", "cpu_cores", "cpu_abi",
            "battery", "battery_temp", "battery_power", "battery_current",
            "battery_voltage", "battery_status", "battery_health",
            "ram", "ram_percent", "storage", "storage_free",
            "down", "up", "rx_total", "tx_total",
            "refresh", "resolution", "uptime", "session", "thermal",
            "network_type", "ip", "device", "android"
    };

    private static final String[] DEFAULT_METRICS = {
            "fps", "frametime", "cpu_load", "cpu_clock", "cpu_temp",
            "ram", "battery", "battery_temp", "down", "up", "refresh"
    };

    private static final int[] DENSITY_SCALES = {85, 100, 115}; // percent

    // =====================================================================
    // Values
    // =====================================================================

    int accentColor = 0xFF35E0C0;
    int backgroundColor = 0xFF0E1116;
    int backgroundAccentColor = 0xFF1A2230;
    int textColor = 0xFFFFFFFF;
    int labelColor = 0xFF8FA0B3;
    int unitColor = 0xFFD8E2EC;
    int borderColor = 0x33FFFFFF;
    int goodColor = 0xFF37D67A;
    int warningColor = 0xFFFFC857;
    int criticalColor = 0xFFFF5C5C;
    int fpsColor = 0xFF35E0C0;
    int cpuColor = 0xFFB18CFF;
    int gpuColor = 0xFFFFC857; // battery metrics on the phone
    int ramColor = 0xFF55A6FF;
    int netColor = 0xFF7BE495;
    int tileFillColor = 0x14FFFFFF;

    String backgroundStyle = "gradient";
    String accentMode = "per_metric";
    int cornerRadius = 16;
    int borderWidth = 1;
    boolean tileBackground = true;
    boolean border = true;
    boolean divider = true;
    boolean shadow = true;

    // Defaults mirror the desktop overlay so a fresh install looks the same.
    String layout = "cards";
    String density = "normal";
    float globalScale = 1f;
    int overlayPadding = 8;
    int tilePaddingH = 10;
    int tilePaddingV = 8;
    int tileSpacing = 8;
    int minTileWidth = 124;

    int valueFontSize = 18;
    int labelFontSize = 10;
    int unitFontSize = 10;
    String valueWeight = "bold";
    boolean monospace = true;
    boolean uppercaseLabels = true;
    String labelPosition = "top";
    int decimals = 1;
    int fpsDecimals = 0;

    boolean showIcons = true;
    boolean showLabels = true;
    boolean showUnits = true;
    boolean showHeader = true;
    boolean showClock = true;
    boolean showSessionTime = false;
    boolean showUsedTotal = true;
    boolean showProgress = true;
    boolean valueGlow = false;

    String progressType = "circular";
    int progressSize = 24;
    int progressThickness = 3;
    String graphStyle = "area";
    int graphWidth = 64;
    int graphHeight = 22;

    // ---- Phone extras --------------------------------------------------
    String orientation = "auto";
    int opacity = 100;
    int refreshMs = 1000;
    boolean lockPosition = false;
    boolean showClose = true;
    String title = "CLEAN METER";
    boolean showAccentBar = true;
    String gradientDirection = "diagonal";
    boolean showSource = true;
    String temperatureUnit = "c";
    boolean bits = false;

    // ---- Added in 1.4.0 ------------------------------------------------
    String tileShape = "rounded";
    boolean miniMode = false;
    int perTileOpacity = 100;
    boolean clock24h = true;
    boolean showDate = false;
    boolean lowFpsAlert = false;
    boolean highlightBreaches = false;
    boolean hideUnknown = false;
    boolean showFpsAverage = false;
    int alertFpsThreshold = 30;
    int alertTempThreshold = 85;

    // ---- Added in 1.5.0: visual parity with the desktop overlay --------
    boolean mixedTileShapes = false;
    String labelAlign = "start";
    String valueAlign = "start";
    String metricOrder = "default";
    float graphSmoothing = 0f;
    boolean graphBaseline = false;
    boolean graphAutoScale = true;
    boolean showTotals = false;
    boolean frametimeInline = false;

    private final Set<String> enabledMetrics = new LinkedHashSet<>();

    /**
     * Screen density, filled by {@link #load(Context)}. Every dp value the panel
     * draws is converted with it: a 16 dp corner is 42 px on a 420 dpi phone,
     * not 16 px. Without this the whole overlay collapsed to its minimum size
     * on a normal phone (and looked acceptable only on a 160 dpi emulator).
     */
    float screenDensity = 1f;

    OverlayConfig() {
    }

    // =====================================================================
    // Load / save
    // =====================================================================

    static OverlayConfig load(Context context) {
        SharedPreferences p = context.getSharedPreferences(PerfOverlay.PREFS, Context.MODE_PRIVATE);
        OverlayConfig c = new OverlayConfig();
        c.screenDensity = context.getResources().getDisplayMetrics().density;

        c.accentColor = p.getInt(PREFIX + "c_accent", c.accentColor);
        c.backgroundColor = p.getInt(PREFIX + "c_background", c.backgroundColor);
        c.backgroundAccentColor = p.getInt(PREFIX + "c_background_accent", c.backgroundAccentColor);
        c.textColor = p.getInt(PREFIX + "c_text", c.textColor);
        c.labelColor = p.getInt(PREFIX + "c_label", c.labelColor);
        c.unitColor = p.getInt(PREFIX + "c_unit", c.unitColor);
        c.borderColor = p.getInt(PREFIX + "c_border", c.borderColor);
        c.goodColor = p.getInt(PREFIX + "c_good", c.goodColor);
        c.warningColor = p.getInt(PREFIX + "c_warning", c.warningColor);
        c.criticalColor = p.getInt(PREFIX + "c_critical", c.criticalColor);
        c.fpsColor = p.getInt(PREFIX + "c_fps", c.fpsColor);
        c.cpuColor = p.getInt(PREFIX + "c_cpu", c.cpuColor);
        c.gpuColor = p.getInt(PREFIX + "c_gpu", c.gpuColor);
        c.ramColor = p.getInt(PREFIX + "c_ram", c.ramColor);
        c.netColor = p.getInt(PREFIX + "c_net", c.netColor);
        c.tileFillColor = p.getInt(PREFIX + "c_tile", c.tileFillColor);

        c.backgroundStyle = p.getString(PREFIX + "background_style", c.backgroundStyle);
        c.accentMode = p.getString(PREFIX + "accent_mode", c.accentMode);
        c.cornerRadius = p.getInt(PREFIX + "corner_radius", c.cornerRadius);
        c.borderWidth = p.getInt(PREFIX + "border_width", c.borderWidth);
        c.tileBackground = p.getBoolean(PREFIX + "tile_background", c.tileBackground);
        c.border = p.getBoolean(PREFIX + "border", c.border);
        c.divider = p.getBoolean(PREFIX + "divider", c.divider);
        c.shadow = p.getBoolean(PREFIX + "shadow", c.shadow);

        c.layout = p.getString(PREFIX + "layout", c.layout);
        c.density = p.getString(PREFIX + "density", c.density);
        c.globalScale = p.getFloat(PREFIX + "global_scale", c.globalScale);
        c.overlayPadding = p.getInt(PREFIX + "overlay_padding", c.overlayPadding);
        c.tilePaddingH = p.getInt(PREFIX + "tile_padding_h", c.tilePaddingH);
        c.tilePaddingV = p.getInt(PREFIX + "tile_padding_v", c.tilePaddingV);
        c.tileSpacing = p.getInt(PREFIX + "tile_spacing", c.tileSpacing);
        c.minTileWidth = p.getInt(PREFIX + "min_tile_width", c.minTileWidth);

        c.valueFontSize = p.getInt(PREFIX + "value_font_size", c.valueFontSize);
        c.labelFontSize = p.getInt(PREFIX + "label_font_size", c.labelFontSize);
        c.unitFontSize = p.getInt(PREFIX + "unit_font_size", c.unitFontSize);
        c.valueWeight = p.getString(PREFIX + "value_weight", c.valueWeight);
        c.monospace = p.getBoolean(PREFIX + "monospace", c.monospace);
        c.uppercaseLabels = p.getBoolean(PREFIX + "uppercase_labels", c.uppercaseLabels);
        c.labelPosition = p.getString(PREFIX + "label_position", c.labelPosition);
        c.decimals = p.getInt(PREFIX + "decimals", c.decimals);
        c.fpsDecimals = p.getInt(PREFIX + "fps_decimals", c.fpsDecimals);

        c.showIcons = p.getBoolean(PREFIX + "show_icons", c.showIcons);
        c.showLabels = p.getBoolean(PREFIX + "show_labels", c.showLabels);
        c.showUnits = p.getBoolean(PREFIX + "show_units", c.showUnits);
        c.showHeader = p.getBoolean(PREFIX + "show_header", c.showHeader);
        c.showClock = p.getBoolean(PREFIX + "show_clock", c.showClock);
        c.showSessionTime = p.getBoolean(PREFIX + "show_session", c.showSessionTime);
        c.showUsedTotal = p.getBoolean(PREFIX + "show_used_total", c.showUsedTotal);
        c.showProgress = p.getBoolean(PREFIX + "show_progress", c.showProgress);
        c.valueGlow = p.getBoolean(PREFIX + "value_glow", c.valueGlow);

        c.progressType = p.getString(PREFIX + "progress_type", c.progressType);
        c.progressSize = p.getInt(PREFIX + "progress_size", c.progressSize);
        c.progressThickness = p.getInt(PREFIX + "progress_thickness", c.progressThickness);
        c.graphStyle = p.getString(PREFIX + "graph_style", c.graphStyle);
        c.graphWidth = p.getInt(PREFIX + "graph_width", c.graphWidth);
        c.graphHeight = p.getInt(PREFIX + "graph_height", c.graphHeight);

        c.orientation = p.getString(PREFIX + "orientation", c.orientation);
        c.opacity = p.getInt(PREFIX + "opacity", c.opacity);
        c.refreshMs = p.getInt(PREFIX + "refresh_ms", c.refreshMs);
        c.lockPosition = p.getBoolean(PREFIX + "lock_position", c.lockPosition);
        c.showClose = p.getBoolean(PREFIX + "show_close", c.showClose);
        c.title = p.getString(PREFIX + "title", c.title);
        c.showAccentBar = p.getBoolean(PREFIX + "accent_bar", c.showAccentBar);
        c.gradientDirection = p.getString(PREFIX + "gradient_direction", c.gradientDirection);
        c.showSource = p.getBoolean(PREFIX + "show_source", c.showSource);
        c.temperatureUnit = p.getString(PREFIX + "temperature_unit", c.temperatureUnit);
        c.bits = p.getBoolean(PREFIX + "bits", c.bits);

        c.tileShape = p.getString(PREFIX + "tile_shape", c.tileShape);
        c.miniMode = p.getBoolean(PREFIX + "mini_mode", c.miniMode);
        c.perTileOpacity = p.getInt(PREFIX + "per_tile_opacity", c.perTileOpacity);
        c.clock24h = p.getBoolean(PREFIX + "clock24h", c.clock24h);
        c.showDate = p.getBoolean(PREFIX + "show_date", c.showDate);
        c.lowFpsAlert = p.getBoolean(PREFIX + "low_fps_alert", c.lowFpsAlert);
        c.highlightBreaches = p.getBoolean(PREFIX + "highlight_breaches", c.highlightBreaches);
        c.hideUnknown = p.getBoolean(PREFIX + "hide_unknown", c.hideUnknown);
        c.showFpsAverage = p.getBoolean(PREFIX + "show_fps_average", c.showFpsAverage);
        c.alertFpsThreshold = p.getInt(PREFIX + "alert_fps_threshold", c.alertFpsThreshold);
        c.alertTempThreshold = p.getInt(PREFIX + "alert_temp_threshold", c.alertTempThreshold);

        c.mixedTileShapes = p.getBoolean(PREFIX + "mixed_tile_shapes", c.mixedTileShapes);
        c.labelAlign = p.getString(PREFIX + "label_align", c.labelAlign);
        c.valueAlign = p.getString(PREFIX + "value_align", c.valueAlign);
        c.metricOrder = p.getString(PREFIX + "metric_order", c.metricOrder);
        c.graphSmoothing = p.getFloat(PREFIX + "graph_smoothing", c.graphSmoothing);
        c.graphBaseline = p.getBoolean(PREFIX + "graph_baseline", c.graphBaseline);
        c.graphAutoScale = p.getBoolean(PREFIX + "graph_auto_scale", c.graphAutoScale);
        c.showTotals = p.getBoolean(PREFIX + "show_totals", c.showTotals);
        c.frametimeInline = p.getBoolean(PREFIX + "frametime_inline", c.frametimeInline);

        for (String id : METRICS) {
            if (p.getBoolean(PREFIX + "metric_" + id, isDefaultMetric(id))) {
                c.enabledMetrics.add(id);
            }
        }
        return c;
    }

    void save(Context context) {
        SharedPreferences.Editor e = context.getSharedPreferences(
                PerfOverlay.PREFS, Context.MODE_PRIVATE).edit();

        e.putInt(PREFIX + "c_accent", accentColor);
        e.putInt(PREFIX + "c_background", backgroundColor);
        e.putInt(PREFIX + "c_background_accent", backgroundAccentColor);
        e.putInt(PREFIX + "c_text", textColor);
        e.putInt(PREFIX + "c_label", labelColor);
        e.putInt(PREFIX + "c_unit", unitColor);
        e.putInt(PREFIX + "c_border", borderColor);
        e.putInt(PREFIX + "c_good", goodColor);
        e.putInt(PREFIX + "c_warning", warningColor);
        e.putInt(PREFIX + "c_critical", criticalColor);
        e.putInt(PREFIX + "c_fps", fpsColor);
        e.putInt(PREFIX + "c_cpu", cpuColor);
        e.putInt(PREFIX + "c_gpu", gpuColor);
        e.putInt(PREFIX + "c_ram", ramColor);
        e.putInt(PREFIX + "c_net", netColor);
        e.putInt(PREFIX + "c_tile", tileFillColor);

        e.putString(PREFIX + "background_style", backgroundStyle);
        e.putString(PREFIX + "accent_mode", accentMode);
        e.putInt(PREFIX + "corner_radius", cornerRadius);
        e.putInt(PREFIX + "border_width", borderWidth);
        e.putBoolean(PREFIX + "tile_background", tileBackground);
        e.putBoolean(PREFIX + "border", border);
        e.putBoolean(PREFIX + "divider", divider);
        e.putBoolean(PREFIX + "shadow", shadow);

        e.putString(PREFIX + "layout", layout);
        e.putString(PREFIX + "density", density);
        e.putFloat(PREFIX + "global_scale", globalScale);
        e.putInt(PREFIX + "overlay_padding", overlayPadding);
        e.putInt(PREFIX + "tile_padding_h", tilePaddingH);
        e.putInt(PREFIX + "tile_padding_v", tilePaddingV);
        e.putInt(PREFIX + "tile_spacing", tileSpacing);
        e.putInt(PREFIX + "min_tile_width", minTileWidth);

        e.putInt(PREFIX + "value_font_size", valueFontSize);
        e.putInt(PREFIX + "label_font_size", labelFontSize);
        e.putInt(PREFIX + "unit_font_size", unitFontSize);
        e.putString(PREFIX + "value_weight", valueWeight);
        e.putBoolean(PREFIX + "monospace", monospace);
        e.putBoolean(PREFIX + "uppercase_labels", uppercaseLabels);
        e.putString(PREFIX + "label_position", labelPosition);
        e.putInt(PREFIX + "decimals", decimals);
        e.putInt(PREFIX + "fps_decimals", fpsDecimals);

        e.putBoolean(PREFIX + "show_icons", showIcons);
        e.putBoolean(PREFIX + "show_labels", showLabels);
        e.putBoolean(PREFIX + "show_units", showUnits);
        e.putBoolean(PREFIX + "show_header", showHeader);
        e.putBoolean(PREFIX + "show_clock", showClock);
        e.putBoolean(PREFIX + "show_session", showSessionTime);
        e.putBoolean(PREFIX + "show_used_total", showUsedTotal);
        e.putBoolean(PREFIX + "show_progress", showProgress);
        e.putBoolean(PREFIX + "value_glow", valueGlow);

        e.putString(PREFIX + "progress_type", progressType);
        e.putInt(PREFIX + "progress_size", progressSize);
        e.putInt(PREFIX + "progress_thickness", progressThickness);
        e.putString(PREFIX + "graph_style", graphStyle);
        e.putInt(PREFIX + "graph_width", graphWidth);
        e.putInt(PREFIX + "graph_height", graphHeight);

        e.putString(PREFIX + "orientation", orientation);
        e.putInt(PREFIX + "opacity", opacity);
        e.putInt(PREFIX + "refresh_ms", refreshMs);
        e.putBoolean(PREFIX + "lock_position", lockPosition);
        e.putBoolean(PREFIX + "show_close", showClose);
        e.putString(PREFIX + "title", title);
        e.putBoolean(PREFIX + "accent_bar", showAccentBar);
        e.putString(PREFIX + "gradient_direction", gradientDirection);
        e.putBoolean(PREFIX + "show_source", showSource);
        e.putString(PREFIX + "temperature_unit", temperatureUnit);
        e.putBoolean(PREFIX + "bits", bits);

        e.putString(PREFIX + "tile_shape", tileShape);
        e.putBoolean(PREFIX + "mini_mode", miniMode);
        e.putInt(PREFIX + "per_tile_opacity", perTileOpacity);
        e.putBoolean(PREFIX + "clock24h", clock24h);
        e.putBoolean(PREFIX + "show_date", showDate);
        e.putBoolean(PREFIX + "low_fps_alert", lowFpsAlert);
        e.putBoolean(PREFIX + "highlight_breaches", highlightBreaches);
        e.putBoolean(PREFIX + "hide_unknown", hideUnknown);
        e.putBoolean(PREFIX + "show_fps_average", showFpsAverage);
        e.putInt(PREFIX + "alert_fps_threshold", alertFpsThreshold);
        e.putInt(PREFIX + "alert_temp_threshold", alertTempThreshold);

        e.putBoolean(PREFIX + "mixed_tile_shapes", mixedTileShapes);
        e.putString(PREFIX + "label_align", labelAlign);
        e.putString(PREFIX + "value_align", valueAlign);
        e.putString(PREFIX + "metric_order", metricOrder);
        e.putFloat(PREFIX + "graph_smoothing", graphSmoothing);
        e.putBoolean(PREFIX + "graph_baseline", graphBaseline);
        e.putBoolean(PREFIX + "graph_auto_scale", graphAutoScale);
        e.putBoolean(PREFIX + "show_totals", showTotals);
        e.putBoolean(PREFIX + "frametime_inline", frametimeInline);

        for (String id : METRICS) {
            e.putBoolean(PREFIX + "metric_" + id, enabledMetrics.contains(id));
        }
        e.apply();
    }

    /** Removes every customization key and keeps the running options at defaults. */
    static void reset(Context context) {
        SharedPreferences p = context.getSharedPreferences(PerfOverlay.PREFS, Context.MODE_PRIVATE);
        SharedPreferences.Editor e = p.edit();
        for (String key : p.getAll().keySet()) {
            if (key.startsWith(PREFIX)) {
                e.remove(key);
            }
        }
        // Position is not part of the appearance reset; overlay_x/overlay_y
        // stay untouched, exactly as the confirmation dialog promises.
        e.apply();
    }

    // =====================================================================
    // Presets
    // =====================================================================

    void preset(String id) {
        switch (id == null ? "" : id) {
            case "neon":
                set(0xFF00E5FF, 0xF2050110, 0xF2140533, 0xFFFFFFFF, 0xFF9B8CC4,
                        0xFFE6D9FF, 0x6600E5FF, 0xFF39FF88, 0xFFFFE066, 0xFFFF3D9A,
                        0xFF00E5FF, 0xFFFF3D9A, 0xFFFFE066, 0xFF7A5CFF, 0xFF39FF88,
                        0x2200E5FF);
                backgroundStyle = "gradient";
                break;
            case "ember":
                set(0xFFFF8A3D, 0xF2150B06, 0xF22B130A, 0xFFFFF4EA, 0xFFC09A80,
                        0xFFFFD9BF, 0x55FF8A3D, 0xFF8BD450, 0xFFFFB020, 0xFFFF453A,
                        0xFFFF8A3D, 0xFFFF5E3A, 0xFFFFC857, 0xFFE07A5F, 0xFF9BD46B,
                        0x1FFF8A3D);
                backgroundStyle = "gradient";
                break;
            case "forest":
                set(0xFF6FD08C, 0xF207120C, 0xF2112418, 0xFFF0FFF4, 0xFF87A593,
                        0xFFD2EBDC, 0x446FD08C, 0xFF6FD08C, 0xFFE7C65B, 0xFFE05B4B,
                        0xFF6FD08C, 0xFF8FB8FF, 0xFFE7C65B, 0xFF56B4A5, 0xFF9ED97A,
                        0x14FFFFFF);
                backgroundStyle = "gradient";
                break;
            case "cyberpunk":
                set(0xFFF7FF00, 0xF20B0016, 0xF2260038, 0xFFFFFFFF, 0xFFB08BD9,
                        0xFFF7FF00, 0x66F7FF00, 0xFF00FFC8, 0xFFF7FF00, 0xFFFF0055,
                        0xFFF7FF00, 0xFFFF00A8, 0xFF00FFC8, 0xFF7B61FF, 0xFF00FFC8,
                        0x22F7FF00);
                backgroundStyle = "gradient";
                break;
            case "amber":
                set(0xFFFFB000, 0xF2100C02, 0xF2221803, 0xFFFFF8E1, 0xFFBFA374,
                        0xFFFFD97A, 0x55FFB000, 0xFF8BC34A, 0xFFFFB000, 0xFFFF5252,
                        0xFFFFB000, 0xFFFF8F00, 0xFFFFD54F, 0xFFBCAAA4, 0xFFAED581,
                        0x1FFFFB00);
                backgroundStyle = "gradient";
                break;
            case "mono":
                set(0xFFE6E6E6, 0xF2121212, 0xF21F1F1F, 0xFFFFFFFF, 0xFF9E9E9E,
                        0xFFD6D6D6, 0x33FFFFFF, 0xFFD6D6D6, 0xFFEDEDED, 0xFFFFFFFF,
                        0xFFFFFFFF, 0xFFD6D6D6, 0xFFBFBFBF, 0xFFA8A8A8, 0xFFE0E0E0,
                        0x14FFFFFF);
                backgroundStyle = "solid";
                break;
            case "daylight":
                set(0xFF0E7C66, 0xF2F4F7FA, 0xF2E3ECF5, 0xFF101418, 0xFF5B6B7B,
                        0xFF2A3644, 0x33000000, 0xFF1A8F4C, 0xFFB77900, 0xFFC62828,
                        0xFF0E7C66, 0xFF6A3FC4, 0xFFB77900, 0xFF1565C0, 0xFF2E7D32,
                        0x0D000000);
                backgroundStyle = "gradient";
                break;
            case "rose":
                set(0xFFFF5B92, 0xF21A0B14, 0xF22A1020, 0xFFFFF4F7, 0xFFD39BAA,
                        0xFFFFD9E3, 0x66FF5B92, 0xFF62D68A, 0xFFFFC857, 0xFFFF5C5C,
                        0xFFFF5B92, 0xFFFF8FB8, 0xFFFFC857, 0xFFB18CFF, 0xFF62D68A,
                        0x20FF5B92);
                backgroundStyle = "gradient";
                break;
            case "ocean":
                set(0xFF38BDF8, 0xF2081723, 0xF20F2A3D, 0xFFF0F9FF, 0xFF8AA9BF,
                        0xFFC7E6F7, 0x5538BDF8, 0xFF34D399, 0xFFFBBF24, 0xFFFB7185,
                        0xFF38BDF8, 0xFF818CF8, 0xFFFBBF24, 0xFF22D3EE, 0xFF34D399,
                        0x1438BDF8);
                backgroundStyle = "gradient";
                break;
            case "matrix":
                set(0xFF39FF14, 0xF2040A04, 0xF20A160A, 0xFFD6FFD0, 0xFF7FA878,
                        0xFFB6FFAE, 0x5539FF14, 0xFF39FF14, 0xFFE8FF4A, 0xFFFF5C5C,
                        0xFF39FF14, 0xFF9DFF4A, 0xFFE8FF4A, 0xFF4AFFC3, 0xFF39FF14,
                        0x1A39FF14);
                backgroundStyle = "solid";
                break;
            case "frost":
                set(0xFF67E8F9, 0xF2EAF6FF, 0xF2D8ECF8, 0xFF083344, 0xFF5C8394,
                        0xFF155E75, 0x3367E8F9, 0xFF10B981, 0xFFD97706, 0xFFE11D48,
                        0xFF0891B2, 0xFF6366F1, 0xFFD97706, 0xFF0284C7, 0xFF059669,
                        0x0D67E8F9);
                backgroundStyle = "glass";
                break;
            case "vapor":
                set(0xFFC084FC, 0xF2140B24, 0xF2261240, 0xFFF5F0FF, 0xFFB8A3D9,
                        0xFFE4D7FF, 0x66C084FC, 0xFF67E8F9, 0xFFF472B6, 0xFFFB7185,
                        0xFFC084FC, 0xFFF472B6, 0xFF67E8F9, 0xFF818CF8, 0xFF67E8F9,
                        0x20C084FC);
                backgroundStyle = "gradient";
                break;
            case "midnight":
            default:
                set(0xFF35E0C0, 0xFF0E1116, 0xFF1A2230, 0xFFFFFFFF, 0xFF8FA0B3,
                        0xFFD8E2EC, 0x33FFFFFF, 0xFF37D67A, 0xFFFFC857, 0xFFFF5C5C,
                        0xFF35E0C0, 0xFFB18CFF, 0xFFFFC857, 0xFF55A6FF, 0xFF7BE495,
                        0x14FFFFFF);
                backgroundStyle = "gradient";
                break;
        }
    }

    private void set(int accent, int background, int backgroundAccent, int text,
                     int label, int unit, int border, int good, int warning, int critical,
                     int fps, int cpu, int gpu, int ram, int net, int tile) {
        accentColor = accent;
        backgroundColor = background;
        backgroundAccentColor = backgroundAccent;
        textColor = text;
        labelColor = label;
        unitColor = unit;
        borderColor = border;
        goodColor = good;
        warningColor = warning;
        criticalColor = critical;
        fpsColor = fps;
        cpuColor = cpu;
        gpuColor = gpu;
        ramColor = ram;
        netColor = net;
        tileFillColor = tile;
    }

    /** True when the palette still matches the given preset. */
    boolean matchesPreset(String id) {
        OverlayConfig p = new OverlayConfig();
        p.preset(id);
        return accentColor == p.accentColor
                && backgroundColor == p.backgroundColor
                && fpsColor == p.fpsColor
                && cpuColor == p.cpuColor
                && gpuColor == p.gpuColor
                && ramColor == p.ramColor;
    }

    // =====================================================================
    // Derived values
    // =====================================================================

    float scale() {
        return globalScale * densityScale();
    }

    float densityScale() {
        int index = indexOf(DENSITIES, density);
        return DENSITY_SCALES[index < 0 ? 1 : index] / 100f;
    }

    /** Converts a dp value into scaled pixels for this screen. */
    int scaled(int value) {
        if (value <= 0) {
            return 0;
        }
        return Math.max(1, Math.round(value * scale() * screenDensity));
    }

    boolean isDark() {
        int bg = backgroundColor;
        double luminance = (0.299 * ((bg >> 16) & 0xFF)
                + 0.587 * ((bg >> 8) & 0xFF)
                + 0.114 * (bg & 0xFF));
        // The preset can carry a translucent dark background; compare against
        // the accent shade too so Daylight is never mistaken for a dark theme.
        double accentLuminance = (0.299 * ((backgroundAccentColor >> 16) & 0xFF)
                + 0.587 * ((backgroundAccentColor >> 8) & 0xFF)
                + 0.114 * (backgroundAccentColor & 0xFF));
        return luminance + accentLuminance < 300;
    }

    // ---- Metrics -------------------------------------------------------

    boolean metricEnabled(String id) {
        return enabledMetrics.contains(id);
    }

    void setMetricEnabled(String id, boolean enabled) {
        if (enabled) {
            enabledMetrics.add(id);
        } else {
            enabledMetrics.remove(id);
        }
    }

    int metricCount() {
        return enabledMetrics.size();
    }

    static boolean isDefaultMetric(String id) {
        for (String value : DEFAULT_METRICS) {
            if (value.equals(id)) {
                return true;
            }
        }
        return false;
    }

    static String metricLabel(Context context, String id) {
        boolean ar = isArabic(context);
        switch (id) {
            case "fps": return ar ? "الإطارات" : "FPS";
            case "frametime": return ar ? "زمن الإطار" : "Frame time";
            case "cpu_load": return ar ? "حمل المعالج" : "CPU load";
            case "cpu_clock": return ar ? "تردد المعالج" : "CPU clock";
            case "cpu_max": return ar ? "أقصى تردد" : "CPU max";
            case "cpu_temp": return ar ? "حرارة المعالج" : "CPU temp";
            case "cpu_governor": return ar ? "منظّم التردد" : "Governor";
            case "cpu_cores": return ar ? "الأنوية" : "Cores";
            case "cpu_abi": return ar ? "المعمارية" : "Architecture";
            case "battery": return ar ? "البطارية" : "Battery";
            case "battery_temp": return ar ? "حرارة البطارية" : "Battery temp";
            case "battery_power": return ar ? "قدرة البطارية" : "Battery power";
            case "battery_current": return ar ? "التيار" : "Current";
            case "battery_voltage": return ar ? "الجهد" : "Voltage";
            case "battery_status": return ar ? "حالة الشحن" : "Charging";
            case "battery_health": return ar ? "صحة البطارية" : "Battery health";
            case "ram": return ar ? "الذاكرة" : "RAM";
            case "ram_percent": return ar ? "استخدام الذاكرة" : "RAM usage";
            case "storage": return ar ? "التخزين" : "Storage";
            case "storage_free": return ar ? "مساحة متاحة" : "Free space";
            case "down": return ar ? "↓ التنزيل" : "↓ Download";
            case "up": return ar ? "↑ الرفع" : "↑ Upload";
            case "rx_total": return ar ? "المستلم" : "Received";
            case "tx_total": return ar ? "المرسل" : "Sent";
            case "refresh": return ar ? "الشاشة" : "Screen";
            case "resolution": return ar ? "الدقة" : "Resolution";
            case "uptime": return ar ? "مدة التشغيل" : "Uptime";
            case "session": return ar ? "الجلسة" : "Session";
            case "thermal": return ar ? "الحالة الحرارية" : "Thermal";
            case "network_type": return ar ? "الشبكة" : "Network";
            case "ip": return ar ? "العنوان IP" : "IP address";
            case "device": return ar ? "الجهاز" : "Device";
            case "android": return ar ? "أندرويد" : "Android";
            default: return id;
        }
    }

    static boolean isArabic(Context context) {
        String lang = context.getSharedPreferences(PerfOverlay.PREFS, Context.MODE_PRIVATE)
                .getString("lang", "en");
        return "ar".equals(lang);
    }

    static int indexOf(String[] values, String value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(value)) {
                return i;
            }
        }
        return -1;
    }
}
