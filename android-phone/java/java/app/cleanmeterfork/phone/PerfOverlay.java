package app.cleanmeterfork.phone;

import android.app.ActivityManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.TrafficStats;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.StatFs;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The floating performance panel, rebuilt as a fully customizable overlay.
 *
 * All readings come from public Android APIs, world-readable kernel counters,
 * or — for the two numbers Android hides from normal apps (system CPU load and
 * the foreground app's frame rate) — from Shizuku. A value the device refuses
 * to expose stays on a dash; nothing is estimated or invented.
 *
 * The appearance comes from {@link OverlayConfig}, which mirrors the desktop
 * overlay: eight palettes, sixteen colour slots, four layouts, three densities,
 * typography, elements, progress rings/bars, sparklines and a metric list.
 */
public class PerfOverlay extends Service {

    static final String CHANNEL = "overlay";
    static final int NOTIFICATION_ID = 42;
    static final String PREFS = "cleanmeterfork";
    static final String PREF_ENABLED = "overlay";
    static final String ACTION_RELOAD = "app.cleanmeterfork.phone.RELOAD_OVERLAY";

    private static boolean running;

    private static final int MUTED_FALLBACK = 0xFF8FA3BF;

    /** Compact mode keeps only the readings that fit in a narrow bar. */
    private static final Set<String> MINI_METRICS = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList("fps", "cpu_load", "cpu_temp", "ram", "down", "up")));

    private WindowManager windowManager;
    private WindowManager.LayoutParams params;
    private LinearLayout panel;
    private LinearLayout tileContainer;
    private TextView sourceValue;
    private TextView clockValue;
    private TextView dateValue;
    private TextView sessionValue;

    private OverlayConfig config;
    private boolean arabic;
    /** Mirrors a successful {@link WindowManager#addView} until removeView. */
    private boolean attached;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ShizukuShell.Sampler sampler = new ShizukuShell.Sampler();
    private final Map<String, Tile> tiles = new LinkedHashMap<>();
    private final Map<String, ArrayDeque<Float>> histories = new LinkedHashMap<>();

    private long lastCpuTotal = -1;
    private long lastCpuIdle = -1;
    private double localCpuPercent = Double.NaN;
    private double cpuPercent = Double.NaN;
    private volatile double shizukuCpu = Double.NaN;
    private volatile double shizukuFps = Double.NaN;
    private volatile double shizukuFrameTime = Double.NaN;
    private volatile String foregroundPackage;
    private volatile boolean polling;
    private volatile boolean destroyed;

    private long lastRx = -1;
    private long lastTx = -1;
    private long lastNetAt;
    private double downRate = Double.NaN;
    private double upRate = Double.NaN;
    private long rxTotal = -1;
    private long txTotal = -1;

    private int batteryLevel = -1;
    private double batteryTemp = Double.NaN;
    private double batteryVoltage = Double.NaN;
    private double batteryCurrentMa = Double.NaN;
    private double batteryPower = Double.NaN;
    private String batteryStatus = "";
    private String batteryHealth = "";

    private long ramTotal = -1;
    private long ramAvail = -1;
    private int ramPercent;
    private long storageTotal = -1;
    private long storageFree = -1;
    private int storagePercent;

    private double cpuFreqAvg = Double.NaN;
    private double cpuFreqMax = Double.NaN;
    private double cpuTemp = Double.NaN;
    private String cpuGovernor;
    private int cpuCores = 1;
    private String cpuAbi = "";
    private String deviceModel = "";
    private String androidVersion = "";

    private double refreshHz = Double.NaN;
    private int screenWidth;
    private int screenHeight;

    private String networkType = "";
    private String ipAddress = "";
    private int thermalStatus = -1;

    private final long sessionStart = SystemClock.elapsedRealtime();

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            update();
            handler.postDelayed(this, Math.max(250, config == null ? 1000 : config.refreshMs));
        }
    };

    private final Runnable shizukuTicker = new Runnable() {
        @Override
        public void run() {
            pollShizuku();
            handler.postDelayed(this, Math.max(500,
                    config == null ? 1500 : config.refreshMs));
        }
    };

    static boolean isRunning(Context context) {
        return running && Settings.canDrawOverlays(context);
    }

    static boolean isEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(PREF_ENABLED, false);
    }

    static void start(Context context) {
        Intent intent = new Intent(context, PerfOverlay.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    static void stop(Context context) {
        context.stopService(new Intent(context, PerfOverlay.class));
    }

    /**
     * Rebuilds a running overlay from the preferences without stopping the
     * foreground service. Called by the Customize screen after every change.
     */
    static void reload(Context context) {
        if (!isEnabled(context)) {
            return;
        }
        Intent intent = new Intent(context, PerfOverlay.class).setAction(ACTION_RELOAD);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent);
            } else {
                context.startService(intent);
            }
        } catch (Throwable ignored) {
            // Background-start restrictions: the next manual start reads the
            // same preferences, so nothing is lost.
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        config = OverlayConfig.load(this);
        arabic = OverlayConfig.isArabic(this);
        createChannel();
        startForeground(NOTIFICATION_ID, notification());
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        buildPanel();
        attach(savedX(), savedY());
        running = true;
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(PREF_ENABLED, true).apply();
        handler.post(ticker);
        handler.postDelayed(shizukuTicker, 600L);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_RELOAD.equals(intent.getAction())) {
            applyConfiguration();
            return START_STICKY;
        }
        // Covers a restart after the process was killed, and a re-show request
        // after Android temporarily hid every non-system overlay.
        if (panel != null && !attached) {
            attach(savedX(), savedY());
        } else if (panel != null && params != null) {
            try {
                windowManager.updateViewLayout(panel, params);
            } catch (Throwable ignored) {
            }
        }
        return START_STICKY;
    }

    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        if (panel == null || params == null) {
            return;
        }
        // The "auto" orientation and the column count depend on the screen
        // dimensions, so rebuild instead of only clamping.
        applyConfiguration();
    }

    @Override
    public void onDestroy() {
        destroyed = true;
        handler.removeCallbacks(ticker);
        handler.removeCallbacks(shizukuTicker);
        if (panel != null && attached) {
            try {
                windowManager.removeView(panel);
            } catch (Throwable ignored) {
            }
            attached = false;
        }
        tiles.clear();
        histories.clear();
        running = false;
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(PREF_ENABLED, false).apply();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // ------------------------------------------------------------------
    // Configuration / window
    // ------------------------------------------------------------------

    private void applyConfiguration() {
        if (panel == null) {
            return;
        }
        int x = params != null ? params.x : savedX();
        int y = params != null ? params.y : savedY();
        if (attached) {
            try {
                windowManager.removeView(panel);
            } catch (Throwable ignored) {
            }
            attached = false;
        }
        config = OverlayConfig.load(this);
        arabic = OverlayConfig.isArabic(this);
        buildPanel();
        attach(x, y);
        handler.removeCallbacks(ticker);
        handler.removeCallbacks(shizukuTicker);
        handler.post(ticker);
        handler.postDelayed(shizukuTicker, 400L);
        update();
    }

    private int savedX() {
        return getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt("overlay_x", dp(12));
    }

    private int savedY() {
        return getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt("overlay_y", dp(96));
    }

    private void savePosition(int x, int y) {
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putInt("overlay_x", x)
                .putInt("overlay_y", y)
                .apply();
    }

    private boolean horizontalLayout() {
        if ("vertical".equals(config.orientation)) {
            return false;
        }
        if ("horizontal".equals(config.orientation)) {
            return true;
        }
        // Auto: landscape screens get the two-column form, portrait keeps the
        // familiar single column.
        return screenWidth() > screenHeight();
    }

    private int columns() {
        if ("grid".equals(config.layout)) {
            return horizontalLayout() && screenWidth() >= dp(600) ? 3 : 2;
        }
        return horizontalLayout() ? 2 : 1;
    }

    private void buildPanel() {
        croppedTiles();
        tiles.clear();
        histories.clear();

        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setLayoutDirection(arabic ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        panel.setBackground(surfaceBackground());
        int pad = Math.max(dp(2), config.scaled(config.overlayPadding));
        panel.setPadding(pad, pad, pad, pad);
        panel.setAlpha(Math.max(0.3f, Math.min(1f, config.opacity / 100f)));
        panel.setElevation(config.shadow ? dp(10) : 0);

        buildHeader();

        tileContainer = new LinearLayout(this);
        tileContainer.setOrientation(LinearLayout.VERTICAL);
        panel.addView(tileContainer, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        buildTiles();

        if (config.showSource) {
            sourceValue = label("Shizuku: —", Math.max(7, config.labelFontSize - 2),
                    withAlpha(config.labelColor, 0.85f), false);
            sourceValue.setSingleLine(true);
            sourceValue.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams sourceParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            sourceParams.topMargin = dp(5);
            panel.addView(sourceValue, sourceParams);
        } else {
            sourceValue = null;
        }

        panel.setOnTouchListener(new View.OnTouchListener() {
            private int startX;
            private int startY;
            private float touchX;
            private float touchY;
            private boolean dragging;

            @Override
            public boolean onTouch(View view, MotionEvent event) {
                if (config.lockPosition) {
                    // Consume blank-area touches without moving the panel; the
                    // close button is a child and receives its own events.
                    return true;
                }
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = params.x;
                        startY = params.y;
                        touchX = event.getRawX();
                        touchY = event.getRawY();
                        dragging = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = event.getRawX() - touchX;
                        float dy = event.getRawY() - touchY;
                        if (!dragging && Math.abs(dx) + Math.abs(dy) < dp(4)) {
                            return true;
                        }
                        dragging = true;
                        params.x = startX + Math.round(dx);
                        params.y = startY + Math.round(dy);
                        clamp();
                        try {
                            windowManager.updateViewLayout(panel, params);
                        } catch (Throwable ignored) {
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (dragging) {
                            savePosition(params.x, params.y);
                        }
                        return true;
                    default:
                        return dragging;
                }
            }
        });
    }

    private void croppedTiles() {
        // Nothing to release: views are ordinary framework objects. The method
        // exists to make the rebuild points explicit and to keep the runtime
        // reference from a removed panel from being reused by accident.
        tileContainer = null;
        clockValue = null;
        dateValue = null;
        sessionValue = null;
        sourceValue = null;
    }

    private void buildHeader() {
        boolean needed = config.showHeader || config.showClock
                || config.showSessionTime || config.showClose;
        if (!needed) {
            return;
        }
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        if (config.showHeader) {
            if (config.showAccentBar) {
                View bar = new View(this);
                GradientDrawable barShape = new GradientDrawable();
                barShape.setColor(config.accentColor);
                barShape.setCornerRadius(dp(2));
                bar.setBackground(barShape);
                LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                        Math.max(dp(2), px(3 * config.scale())),
                        px(14 * config.scale()));
                barParams.setMarginEnd(dp(7));
                header.addView(bar, barParams);
            }
            TextView title = label(config.title == null || config.title.isEmpty()
                            ? "CLEAN METER" : config.title,
                    config.labelFontSize, config.labelColor, true);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setLetterSpacing(arabic ? 0.01f : 0.12f);
            header.addView(title, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        } else {
            header.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        }

        if (config.showSessionTime) {
            sessionValue = label("00:00", Math.max(8, config.labelFontSize - 1),
                    config.labelColor, false);
            sessionValue.setTypeface(config.monospace ? Fonts.mono(this) : Fonts.regular(this));
            LinearLayout.LayoutParams sessionParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            sessionParams.setMarginStart(dp(6));
            header.addView(sessionValue, sessionParams);
        }

        if (config.showDate) {
            dateValue = label("--/--", Math.max(8, config.labelFontSize - 1),
                    config.labelColor, false);
            dateValue.setTypeface(config.monospace ? Fonts.mono(this) : Fonts.regular(this));
            LinearLayout.LayoutParams dateParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            dateParams.setMarginStart(dp(6));
            header.addView(dateValue, dateParams);
        }

        if (config.showClock) {
            clockValue = label("--:--:--", Math.max(8, config.labelFontSize - 1),
                    config.unitColor, false);
            clockValue.setTypeface(config.monospace ? Fonts.mono(this) : Fonts.regular(this));
            LinearLayout.LayoutParams clockParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            clockParams.setMarginStart(dp(6));
            header.addView(clockValue, clockParams);
        }

        if (config.showClose) {
            TextView close = label("✕", Math.max(10, config.labelFontSize + 2), config.labelColor, true);
            close.setPadding(dp(8), dp(1), dp(1), dp(1));
            close.setOnClickListener(v -> stopSelf());
            header.addView(close);
        }

        panel.addView(header, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        if (config.divider) {
            View rule = new View(this);
            rule.setBackgroundColor(withAlpha(config.borderColor, 0.5f));
            LinearLayout.LayoutParams ruleParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
            ruleParams.topMargin = dp(5);
            ruleParams.bottomMargin = dp(4);
            panel.addView(rule, ruleParams);
        }
    }

    private void buildTiles() {
        int columns = columns();
        int spacing = config.scaled(config.tileSpacing);
        String layout = config.layout;
        boolean chrome = "cards".equals(layout) || "grid".equals(layout);
        boolean forceInline = "minimal".equals(layout);

        if (config.metricCount() == 0) {
            TextView empty = label(s("No readings — open Customize",
                            "لا توجد قراءات — افتح التخصيص"),
                    Math.max(9, config.labelFontSize), config.labelColor, false);
            empty.setSingleLine(true);
            empty.setEllipsize(TextUtils.TruncateAt.END);
            tileContainer.addView(empty, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
            return;
        }

        List<String> ordered = new ArrayList<>();
        for (String id : OverlayConfig.METRICS) {
            if (config.metricEnabled(id)
                    && (!config.miniMode || MINI_METRICS.contains(id))) {
                ordered.add(id);
            }
        }
        if ("alphabetical".equals(config.metricOrder)) {
            Collections.sort(ordered, new Comparator<String>() {
                @Override
                public int compare(String left, String right) {
                    return OverlayConfig.metricLabel(PerfOverlay.this, left)
                            .compareToIgnoreCase(OverlayConfig.metricLabel(PerfOverlay.this, right));
                }
            });
        } else if ("reverse".equals(config.metricOrder)) {
            Collections.reverse(ordered);
        }

        LinearLayout row = null;
        int inRow = 0;
        int tileIndex = 0;
        for (String id : ordered) {
            Metric seed = seedMetric(id);
            histories.put(id, new ArrayDeque<>());
            Tile tile = new Tile(seed, chrome && !config.miniMode,
                    forceInline || config.miniMode, tileIndex++);
            tiles.put(id, tile);

            if (inRow == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setLayoutDirection(arabic ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
                LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
                if (tileContainer.getChildCount() > 0) {
                    rowParams.topMargin = Math.max(dp(2), spacing);
                }
                tileContainer.addView(row, rowParams);
            }

            LinearLayout.LayoutParams tileParams;
            if (columns <= 1) {
                tileParams = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
            } else {
                tileParams = new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                int half = Math.max(dp(1), spacing / 2);
                tileParams.setMarginStart(inRow == 0 ? 0 : half);
                tileParams.setMarginEnd(inRow == columns - 1 ? 0 : half);
            }
            row.addView(tile.root, tileParams);
            inRow++;
            if (inRow == columns) {
                inRow = 0;
                row = null;
            }
        }
    }

    private Metric seedMetric(String id) {
        Metric m = new Metric();
        m.id = id;
        m.label = displayLabel(id);
        m.value = "—";
        m.unit = "";
        m.color = metricColor(id);
        return m;
    }

    private String displayLabel(String id) {
        String label = OverlayConfig.metricLabel(this, id);
        if (config.uppercaseLabels && !isArabicText(label)) {
            return label.toUpperCase(Locale.US);
        }
        return label;
    }

    private GradientDrawable surfaceBackground() {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        applyTileShape(drawable, config.scaled(config.cornerRadius));
        String style = config.backgroundStyle;
        int first = config.backgroundColor;
        int second = config.backgroundAccentColor;
        if ("gradient".equals(style) || "glass".equals(style)) {
            if ("glass".equals(style)) {
                first = withAlpha(first, alphaOf(first) / 255f * 0.72f);
                second = withAlpha(second, alphaOf(second) / 255f * 0.42f);
            }
            drawable.setColors(new int[]{first, second});
            drawable.setOrientation(gradientOrientation());
        } else if ("solid".equals(style)) {
            drawable.setColor(first);
        } else {
            drawable.setColor(Color.TRANSPARENT);
        }
        if (config.border && config.borderWidth > 0) {
            drawable.setStroke(config.scaled(config.borderWidth), config.borderColor);
        }
        return drawable;
    }

    private GradientDrawable.Orientation gradientOrientation() {
        switch (config.gradientDirection == null ? "" : config.gradientDirection) {
            case "horizontal":
                return GradientDrawable.Orientation.LEFT_RIGHT;
            case "vertical":
                return GradientDrawable.Orientation.TOP_BOTTOM;
            default:
                return GradientDrawable.Orientation.TL_BR;
        }
    }

    /** Applies the selected tile shape to a drawable. */
    private void applyTileShape(GradientDrawable drawable, int radius) {
        applyTileShape(drawable, radius, 0);
    }

    /**
     * Mirrors the six desktop tile shapes. "mixed" cycles through the four
     * corner treatments so a row of tiles reads like the desktop Mixed layout.
     */
    private void applyTileShape(GradientDrawable drawable, int radius, int index) {
        String shape = config.tileShape == null ? "" : config.tileShape;
        if (config.mixedTileShapes) {
            String[] cycle = {"rounded", "pill", "square", "cut"};
            shape = cycle[Math.abs(index) % cycle.length];
        }
        if ("pill".equals(shape)) {
            drawable.setCornerRadius(Math.max(dp(2), radius));
        } else if ("square".equals(shape)) {
            drawable.setCornerRadius(0);
        } else if ("cut".equals(shape)) {
            float r = Math.max(dp(2), radius);
            drawable.setCornerRadii(new float[]{r, r, 0f, 0f, r, r, 0f, 0f});
        } else if ("circle".equals(shape)) {
            // Tiles are wider than they are tall; a generous radius turns them
            // into the desktop's capsule/circle silhouette without clipping text.
            drawable.setCornerRadius(Math.max(dp(2), radius * 6));
        } else {
            drawable.setCornerRadius(radius);
        }
    }

    private GradientDrawable tileBackground(int index) {
        int fill = config.tileFillColor;
        float tileAlpha = Math.max(0.1f, Math.min(1f, config.perTileOpacity / 100f));
        fill = withAlpha(fill, alphaOf(fill) / 255f * tileAlpha);
        int bottom = withAlpha(fill, alphaOf(fill) / 255f * 0.45f);
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{fill, bottom});
        applyTileShape(drawable, Math.max(dp(2),
                Math.round(config.scaled(config.cornerRadius) * 0.65f)), index);
        if (config.border && config.borderWidth > 0) {
            drawable.setStroke(Math.max(1, Math.round(config.scaled(config.borderWidth) * 0.6f)),
                    withAlpha(config.borderColor, alphaOf(config.borderColor) / 255f * 0.55f));
        }
        return drawable;
    }

    private void attach(int x, int y) {
        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        int width = panelWidth();
        params = new WindowManager.LayoutParams(
                width,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.LEFT;
        params.packageName = getPackageName();
        params.x = x;
        params.y = y;
        params.windowAnimations = 0;
        params.setTitle("CleanMeter overlay");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams
                    .LAYOUT_IN_DISPLAY_CUTOUT_MODE_NEVER;
        }
        try {
            windowManager.addView(panel, params);
            attached = true;
            panel.post(this::clamp);
        } catch (Throwable ignored) {
            // A WindowManager rejection must not kill the service; the
            // notification stays up and the panel is retried on the next start.
            attached = false;
        }
    }

    private int panelWidth() {
        int columns = columns();
        int tile = Math.max(dp(96), config.scaled(config.minTileWidth));
        int spacing = config.scaled(config.tileSpacing);
        int padding = config.scaled(config.overlayPadding);
        int width = columns * tile + (columns - 1) * spacing + padding * 2 + dp(4);
        return Math.max(dp(120), Math.min(width, screenWidth() - dp(8)));
    }

    private void clamp() {
        if (panel == null || params == null) {
            return;
        }
        int width = panel.getWidth() > 0 ? panel.getWidth() : panelWidth();
        int height = panel.getHeight();
        if (params.x < -width + dp(48)) {
            params.x = -width + dp(48);
        }
        if (params.x > screenWidth() - dp(48)) {
            params.x = screenWidth() - dp(48);
        }
        if (params.y < -dp(4)) {
            params.y = -dp(4);
        }
        if (height > 0) {
            if (params.y > screenHeight() - dp(44)) {
                params.y = screenHeight() - dp(44);
            }
        } else if (params.y > screenHeight() - dp(44)) {
            params.y = screenHeight() - dp(44);
        }
        try {
            windowManager.updateViewLayout(panel, params);
        } catch (Throwable ignored) {
        }
    }

    private int screenWidth() {
        if (screenWidth <= 0) {
            int[] size = realScreenSize();
            screenWidth = size[0];
            screenHeight = size[1];
        }
        return screenWidth;
    }

    private int screenHeight() {
        if (screenHeight <= 0) {
            int[] size = realScreenSize();
            screenWidth = size[0];
            screenHeight = size[1];
        }
        return screenHeight;
    }

    /**
     * Physical display size in pixels.
     *
     * getResources().getDisplayMetrics() returns the metrics of the app's own
     * window, which can be smaller than the panel (compatibility mode,
     * multi-window, cutout handling). The resolution tile and the drag bounds
     * must use the real display instead.
     */
    private int[] realScreenSize() {
        WindowManager manager = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (manager != null) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    android.graphics.Rect bounds = manager.getMaximumWindowMetrics().getBounds();
                    if (bounds.width() > 0 && bounds.height() > 0) {
                        return new int[]{bounds.width(), bounds.height()};
                    }
                } else {
                    Display display = manager.getDefaultDisplay();
                    if (display != null) {
                        android.graphics.Point size = new android.graphics.Point();
                        display.getRealSize(size);
                        if (size.x > 0 && size.y > 0) {
                            return new int[]{size.x, size.y};
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        android.util.DisplayMetrics metrics = getResources().getDisplayMetrics();
        return new int[]{metrics.widthPixels, metrics.heightPixels};
    }

    // ------------------------------------------------------------------
    // Ticker
    // ------------------------------------------------------------------

    private void update() {
        if (destroyed || config == null) {
            return;
        }
        try {
            readCpu();
            readBattery();
            readMemory();
            readStorage();
            readNetwork();
            readDisplay();
            readSystem();
            readShizukuFallback();

            long now = System.currentTimeMillis();
            if (clockValue != null) {
                clockValue.setText(new SimpleDateFormat(config.clock24h
                        ? "HH:mm:ss" : "hh:mm:ss a", Locale.US).format(new Date(now)));
            }
            if (dateValue != null) {
                dateValue.setText(new SimpleDateFormat("dd/MM", Locale.US).format(new Date(now)));
            }
            if (sessionValue != null) {
                // Monotonic clock: changing the wall clock or a DST switch must
                // not make the session jump forwards or backwards.
                sessionValue.setText(shortDuration(
                        SystemClock.elapsedRealtime() - sessionStart));
            }

            for (Map.Entry<String, Tile> entry : tiles.entrySet()) {
                Tile tile = entry.getValue();
                Metric metric = metric(entry.getKey());
                if (metric != null) {
                    tile.update(metric);
                }
            }
            updateSource();
        } catch (Throwable ignored) {
            // A vendor ROM can deny one counter; never let that kill the panel.
        }
    }

    private void readCpu() {
        long[] stat = Sys.cpuStat();
        if (stat != null) {
            if (lastCpuTotal > 0 && stat[0] > lastCpuTotal) {
                long total = stat[0] - lastCpuTotal;
                long idle = stat[1] - lastCpuIdle;
                if (total > 0) {
                    double percent = 100.0 * (total - idle) / total;
                    localCpuPercent = percent < 0 ? 0 : (percent > 100 ? 100 : percent);
                }
            }
            lastCpuTotal = stat[0];
            lastCpuIdle = stat[1];
        } else {
            // /proc/stat is closed on a stock device. Never keep the last
            // Shizuku reading alive after Shizuku itself stops.
            localCpuPercent = Double.NaN;
        }
        cpuFreqAvg = Sys.cpuFreqAvgMHz();
        cpuFreqMax = Sys.cpuFreqMaxMHz();
        cpuTemp = Sys.cpuTempC();
        cpuGovernor = Sys.cpuGovernor();
        cpuCores = Runtime.getRuntime().availableProcessors();
        String[] abis = Build.SUPPORTED_ABIS;
        cpuAbi = abis != null && abis.length > 0 ? abis[0] : "—";
    }

    private void readBattery() {
        Intent battery = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (battery == null) {
            return;
        }
        int rawLevel = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        batteryLevel = rawLevel >= 0 && scale > 0
                ? Math.round(rawLevel * 100f / scale) : -1;

        int rawTemp = battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
        batteryTemp = rawTemp == Integer.MIN_VALUE ? Double.NaN : rawTemp / 10.0;

        int millivolts = battery.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
        batteryVoltage = millivolts > 0 ? millivolts / 1000.0 : Double.NaN;

        batteryStatus = batteryStatusText(battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1));
        batteryHealth = batteryHealthText(battery.getIntExtra(BatteryManager.EXTRA_HEALTH, -1));

        int currentUa = Integer.MIN_VALUE;
        try {
            BatteryManager manager = (BatteryManager) getSystemService(BATTERY_SERVICE);
            if (manager != null) {
                currentUa = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            }
        } catch (Throwable ignored) {
        }
        batteryCurrentMa = currentUa == Integer.MIN_VALUE || currentUa == 0
                ? Double.NaN : currentUa / 1000.0;
        batteryPower = Double.isNaN(batteryCurrentMa) || Double.isNaN(batteryVoltage)
                ? Double.NaN
                : Math.abs(batteryVoltage * batteryCurrentMa / 1000.0);
    }

    private void readMemory() {
        ActivityManager manager = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        if (manager == null) {
            return;
        }
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        manager.getMemoryInfo(info);
        ramTotal = info.totalMem;
        ramAvail = info.availMem;
        ramPercent = info.totalMem > 0
                ? (int) Math.round((info.totalMem - info.availMem) * 100.0 / info.totalMem) : 0;
    }

    private void readStorage() {
        try {
            StatFs stat = new StatFs(getFilesDir().getAbsolutePath());
            storageTotal = stat.getTotalBytes();
            storageFree = stat.getAvailableBytes();
            long used = storageTotal - storageFree;
            storagePercent = storageTotal > 0
                    ? (int) Math.round(used * 100.0 / storageTotal) : 0;
        } catch (Throwable ignored) {
            storageTotal = -1;
            storageFree = -1;
            storagePercent = 0;
        }
    }

    private void readNetwork() {
        long now = SystemClock.elapsedRealtime();
        long rx = TrafficStats.getTotalRxBytes();
        long tx = TrafficStats.getTotalTxBytes();
        if (lastNetAt > 0 && now > lastNetAt) {
            double seconds = (now - lastNetAt) / 1000.0;
            if (rx >= 0 && lastRx >= 0) {
                downRate = Math.max(0, (rx - lastRx) / seconds);
            }
            if (tx >= 0 && lastTx >= 0) {
                upRate = Math.max(0, (tx - lastTx) / seconds);
            }
        }
        lastRx = rx;
        lastTx = tx;
        rxTotal = rx;
        txTotal = tx;
        lastNetAt = now;

        ConnectivityManager manager =
                (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        if (manager == null) {
            return;
        }
        Network network = manager.getActiveNetwork();
        NetworkCapabilities caps = network == null
                ? null : manager.getNetworkCapabilities(network);
        networkType = networkType(manager, network, caps);
        ipAddress = "—";
        if (network != null) {
            try {
                LinkProperties properties = manager.getLinkProperties(network);
                if (properties != null) {
                    for (LinkAddress address : properties.getLinkAddresses()) {
                        InetAddress inet = address.getAddress();
                        if (inet instanceof Inet4Address && !inet.isLoopbackAddress()
                                && !inet.isLinkLocalAddress() && !inet.isAnyLocalAddress()) {
                            ipAddress = inet.getHostAddress();
                            break;
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private void readDisplay() {
        DisplayManager manager = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        Display display = manager == null ? null : manager.getDisplay(Display.DEFAULT_DISPLAY);
        refreshHz = display == null ? Double.NaN : display.getRefreshRate();
        int[] size = realScreenSize();
        screenWidth = size[0];
        screenHeight = size[1];
    }

    private void readSystem() {
        deviceModel = Build.MODEL == null ? "—" : Build.MODEL;
        androidVersion = Build.VERSION.RELEASE == null ? "—" : Build.VERSION.RELEASE;
        PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
        if (power != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            thermalStatus = power.getCurrentThermalStatus();
        } else {
            thermalStatus = -1;
        }
    }

    private void readShizukuFallback() {
        cpuPercent = !Double.isNaN(localCpuPercent) ? localCpuPercent : shizukuCpu;
    }

    // ------------------------------------------------------------------
    // Shizuku (real CPU load, frame rate and frame time)
    // ------------------------------------------------------------------

    private void pollShizuku() {
        if (polling || destroyed) {
            return;
        }
        if (!ShizukuShell.granted()) {
            shizukuCpu = Double.NaN;
            shizukuFps = Double.NaN;
            shizukuFrameTime = Double.NaN;
            foregroundPackage = null;
            updateSource();
            return;
        }
        polling = true;
        new Thread(() -> {
            ShizukuShell.Reading reading = null;
            try {
                reading = sampler.sample();
            } catch (Throwable ignored) {
            }
            final ShizukuShell.Reading result = reading;
            handler.post(() -> {
                polling = false;
                if (destroyed) {
                    return;
                }
                if (result == null || !result.granted) {
                    shizukuCpu = Double.NaN;
                    shizukuFps = Double.NaN;
                    shizukuFrameTime = Double.NaN;
                    foregroundPackage = null;
                } else {
                    shizukuCpu = result.cpuPercent;
                    // SurfaceFlinger already averaged the timestamps over the
                    // measurement window. FPS and frame time come from those
                    // same frames, so both are used raw and can never drift
                    // apart. A second smoothing pass only hid stutter.
                    shizukuFps = result.fps;
                    shizukuFrameTime = result.frameTimeMs;
                    foregroundPackage = result.packageName;
                }
                updateSource();
                update();
            });
        }, "shizuku-poll").start();
    }

    private void updateSource() {
        if (sourceValue == null) {
            return;
        }
        if (!ShizukuShell.granted()) {
            sourceValue.setText(s("Shizuku off — FPS and CPU need it",
                    "Shizuku متوقف — الإطارات والمعالج يحتاجانه"));
            return;
        }
        String pkg = foregroundPackage;
        if (pkg == null || pkg.isEmpty()) {
            sourceValue.setText(s("Shizuku: waiting for an app",
                    "Shizuku: بانتظار تطبيق"));
            return;
        }
        sourceValue.setText(s("measuring ", "يقيس ") + shortPackage(pkg));
    }

    private String shortPackage(String pkg) {
        int dot = pkg.lastIndexOf('.');
        String tail = dot >= 0 && dot + 1 < pkg.length() ? pkg.substring(dot + 1) : pkg;
        return tail.isEmpty() ? pkg : tail;
    }

    // ------------------------------------------------------------------
    // Metrics
    // ------------------------------------------------------------------

    private static final class Metric {
        String id;
        String label = "";
        String value = "—";
        String unit = "";
        String secondary;
        float progress = Float.NaN;
        int color = 0xFF35E0C0;
        float low = Float.NaN;
        float medium = Float.NaN;
        boolean thresholds;
        float history = Float.NaN;
        float graphMax;
    }

    private Metric metric(String id) {
        switch (id) {
            case "fps":
                return fpsMetric();
            case "frametime":
                return frameTimeMetric();
            case "cpu_load":
                return cpuLoadMetric();
            case "cpu_clock":
                return cpuClockMetric();
            case "cpu_max":
                return simple("cpu_max", formatFreq(cpuFreqMax),
                        config.showUnits ? freqUnit(cpuFreqMax) : "", null);
            case "cpu_temp":
                return temperatureMetric("cpu_temp", cpuTemp, config.cpuColor, 100f, 0.65f, 0.85f);
            case "cpu_governor":
                return simple("cpu_governor", cpuGovernor == null ? "—" : cpuGovernor, "", null);
            case "cpu_cores":
                return simple("cpu_cores", String.valueOf(cpuCores), "", null);
            case "cpu_abi":
                return simple("cpu_abi", cpuAbi == null || cpuAbi.isEmpty() ? "—" : cpuAbi, "", null);
            case "battery":
                return batteryLevelMetric();
            case "battery_temp":
                return temperatureMetric("battery_temp", batteryTemp, config.gpuColor, 60f, 0.55f, 0.75f);
            case "battery_power":
                return powerMetric();
            case "battery_current":
                return currentMetric();
            case "battery_voltage":
                return simple("battery_voltage",
                        Double.isNaN(batteryVoltage) ? "—"
                                : String.format(Locale.US, "%.3f", batteryVoltage),
                        Double.isNaN(batteryVoltage) ? "" : "V", null);
            case "battery_status":
                return simple("battery_status", batteryStatus, "", null);
            case "battery_health":
                return simple("battery_health", batteryHealth, "", null);
            case "ram":
                return ramMetric();
            case "ram_percent":
                return ramPercentMetric();
            case "storage":
                return storageMetric();
            case "storage_free":
                return storageFreeMetric();
            case "down":
                return networkMetric("down", true);
            case "up":
                return networkMetric("up", false);
            case "rx_total":
                return totalNetworkMetric("rx_total", rxTotal);
            case "tx_total":
                return totalNetworkMetric("tx_total", txTotal);
            case "refresh":
                return refreshMetric();
            case "resolution":
                return simple("resolution", screenWidth + " × " + screenHeight, "", null);
            case "uptime":
                return simple("uptime", Sys.uptime(SystemClock.elapsedRealtime()), "", null);
            case "session":
                return simple("session", shortDuration(SystemClock.elapsedRealtime() - sessionStart), "", null);
            case "thermal":
                return simple("thermal", thermalText(thermalStatus), "", null);
            case "network_type":
                return simple("network_type", networkType == null ? "—" : networkType, "", null);
            case "ip":
                return simple("ip", ipAddress == null || ipAddress.isEmpty() ? "—" : ipAddress, "", null);
            case "device":
                return simple("device", deviceModel, "", null);
            case "android":
                return simple("android", androidVersion, "", null);
            default:
                return null;
        }
    }

    private Metric fpsMetric() {
        Metric m = base("fps", config.fpsColor);
        double fps = shizukuFps;
        if (Double.isNaN(fps)) {
            m.value = "—";
        } else if (fps < 0.05) {
            m.value = "0";
        } else if (fps >= 9.5) {
            m.value = String.format(Locale.US, "%." + config.fpsDecimals + "f", fps);
        } else {
            m.value = String.format(Locale.US, "%.1f", fps);
        }
        m.unit = config.showUnits && !Double.isNaN(fps) ? "fps" : "";
        if (config.frametimeInline && !Double.isNaN(shizukuFrameTime)
                && shizukuFrameTime > 0) {
            m.secondary = String.format(Locale.US, "%.1f ms", shizukuFrameTime);
        }
        m.graphMax = graphMaxForFps(fps);
        m.history = Double.isNaN(fps) ? Float.NaN : (float) fps;
        m.progress = Double.isNaN(fps) || Double.isNaN(refreshHz) || refreshHz <= 0
                ? Float.NaN : (float) Math.min(1.0, fps / refreshHz);
        return m;
    }

    private Metric frameTimeMetric() {
        Metric m = base("frametime", config.fpsColor);
        double ft = shizukuFrameTime;
        m.value = Double.isNaN(ft) ? "—"
                : String.format(Locale.US, "%." + config.decimals + "f", ft);
        m.unit = config.showUnits && !Double.isNaN(ft) ? "ms" : "";
        m.progress = Double.isNaN(ft) ? Float.NaN : (float) Math.min(1.0, ft / 33.34);
        m.low = 0.5f;
        m.medium = 0.8f;
        m.thresholds = true;
        m.history = Double.isNaN(ft) ? Float.NaN : (float) ft;
        m.graphMax = 33.34f;
        return m;
    }

    private Metric cpuLoadMetric() {
        Metric m = base("cpu_load", cpuColorFor("cpu_load"));
        m.value = Double.isNaN(cpuPercent) ? "—"
                : String.format(Locale.US, "%." + config.decimals + "f", cpuPercent);
        m.unit = config.showUnits && !Double.isNaN(cpuPercent) ? "%" : "";
        m.progress = Double.isNaN(cpuPercent) ? Float.NaN : (float) (cpuPercent / 100.0);
        m.low = 0.6f;
        m.medium = 0.85f;
        m.thresholds = true;
        m.history = Double.isNaN(cpuPercent) ? Float.NaN : (float) cpuPercent;
        m.graphMax = 100f;
        return m;
    }

    private Metric cpuClockMetric() {
        Metric m = base("cpu_clock", config.cpuColor);
        m.value = formatFreq(cpuFreqAvg);
        m.unit = config.showUnits ? (Double.isNaN(cpuFreqAvg) ? ""
                : cpuFreqAvg >= 1000 ? "GHz" : "MHz") : "";
        m.progress = Double.isNaN(cpuFreqAvg) || Double.isNaN(cpuFreqMax) || cpuFreqMax <= 0
                ? Float.NaN : (float) Math.min(1.0, cpuFreqAvg / cpuFreqMax);
        m.history = Double.isNaN(cpuFreqAvg) ? Float.NaN : (float) cpuFreqAvg;
        m.graphMax = Double.isNaN(cpuFreqMax) ? 0 : (float) cpuFreqMax;
        return m;
    }

    private Metric batteryLevelMetric() {
        Metric m = base("battery", config.gpuColor);
        m.value = batteryLevel < 0 ? "—" : String.valueOf(batteryLevel);
        m.unit = config.showUnits && batteryLevel >= 0 ? "%" : "";
        m.progress = batteryLevel < 0 ? Float.NaN : batteryLevel / 100f;
        m.history = batteryLevel < 0 ? Float.NaN : (float) batteryLevel;
        m.graphMax = 100f;
        return m;
    }

    private Metric temperatureMetric(String id, double celsius, int color,
                                     float graphMax, float low, float medium) {
        Metric m = base(id, color);
        boolean fahrenheit = "f".equals(config.temperatureUnit);
        double value = celsius;
        if (!Double.isNaN(value) && fahrenheit) {
            value = value * 9.0 / 5.0 + 32.0;
        }
        m.value = Double.isNaN(value) ? "—"
                : String.format(Locale.US, "%." + config.decimals + "f", value);
        m.unit = config.showUnits && !Double.isNaN(value) ? (fahrenheit ? "°F" : "°C") : "";
        m.progress = Double.isNaN(celsius) ? Float.NaN
                : (float) Math.min(1.0, Math.max(0, celsius / graphMax));
        m.low = low;
        m.medium = medium;
        m.thresholds = true;
        m.history = Double.isNaN(celsius) ? Float.NaN : (float) celsius;
        m.graphMax = graphMax;
        return m;
    }

    private Metric powerMetric() {
        Metric m = base("battery_power", config.gpuColor);
        m.value = Double.isNaN(batteryPower) ? "—"
                : String.format(Locale.US, "%." + config.decimals + "f", batteryPower);
        m.unit = config.showUnits && !Double.isNaN(batteryPower) ? "W" : "";
        m.history = Double.isNaN(batteryPower) ? Float.NaN : (float) batteryPower;
        return m;
    }

    private Metric currentMetric() {
        Metric m = base("battery_current", config.gpuColor);
        m.value = Double.isNaN(batteryCurrentMa) ? "—"
                : String.format(Locale.US, "%+.0f", batteryCurrentMa);
        m.unit = config.showUnits && !Double.isNaN(batteryCurrentMa) ? "mA" : "";
        m.history = Double.isNaN(batteryCurrentMa) ? Float.NaN
                : (float) Math.abs(batteryCurrentMa);
        return m;
    }

    private Metric ramMetric() {
        Metric m = base("ram", config.ramColor);
        if (ramTotal <= 0) {
            m.value = "—";
            return m;
        }
        double usedGb = (ramTotal - ramAvail) / 1073741824.0;
        double totalGb = ramTotal / 1073741824.0;
        m.value = String.format(Locale.US, "%." + config.decimals + "f", usedGb);
        m.unit = config.showUnits ? "GB" : "";
        m.secondary = config.showUsedTotal
                ? String.format(Locale.US, s("of %." + config.decimals + "f GB", "من %." + config.decimals + "f GB"), totalGb)
                : null;
        m.progress = ramPercent / 100f;
        m.low = 0.7f;
        m.medium = 0.9f;
        m.thresholds = true;
        m.history = (float) ramPercent;
        m.graphMax = 100f;
        return m;
    }

    private Metric ramPercentMetric() {
        Metric m = base("ram_percent", config.ramColor);
        m.value = ramTotal <= 0 ? "—" : String.valueOf(ramPercent);
        m.unit = config.showUnits && ramTotal > 0 ? "%" : "";
        m.progress = ramTotal <= 0 ? Float.NaN : ramPercent / 100f;
        m.low = 0.7f;
        m.medium = 0.9f;
        m.thresholds = true;
        m.history = ramTotal <= 0 ? Float.NaN : (float) ramPercent;
        m.graphMax = 100f;
        return m;
    }

    private Metric storageMetric() {
        Metric m = base("storage", config.ramColor);
        if (storageTotal <= 0) {
            m.value = "—";
            return m;
        }
        long used = storageTotal - storageFree;
        m.value = String.valueOf(storagePercent);
        m.unit = config.showUnits ? "%" : "";
        m.secondary = config.showUsedTotal
                ? Sys.bytes(used) + " / " + Sys.bytes(storageTotal)
                : Sys.bytes(used);
        m.progress = storagePercent / 100f;
        m.low = 0.75f;
        m.medium = 0.9f;
        m.thresholds = true;
        m.history = (float) storagePercent;
        m.graphMax = 100f;
        return m;
    }

    private Metric storageFreeMetric() {
        Metric m = base("storage_free", config.ramColor);
        String[] parts = bytesParts(storageFree);
        m.value = storageFree < 0 ? "—" : parts[0];
        m.unit = config.showUnits && storageFree >= 0 ? parts[1] : "";
        m.history = storageFree < 0 ? Float.NaN : (float) storageFree;
        return m;
    }

    private Metric networkMetric(String id, boolean down) {
        Metric m = base(id, config.netColor);
        double rate = down ? downRate : upRate;
        String[] parts = rateParts(rate);
        m.value = parts[0];
        m.unit = config.showUnits ? parts[1] : "";
        m.history = Double.isNaN(rate) ? Float.NaN : (float) rate;
        if (config.showTotals) {
            long total = down ? rxTotal : txTotal;
            if (total >= 0) {
                String[] totals = bytesParts(total);
                m.secondary = s("Total", "الإجمالي") + ": " + totals[0]
                        + (totals[1].isEmpty() ? "" : " " + totals[1]);
            }
        }
        return m;
    }

    private Metric totalNetworkMetric(String id, long bytes) {
        Metric m = base(id, config.netColor);
        String[] parts = bytesParts(bytes);
        m.value = bytes < 0 ? "—" : parts[0];
        m.unit = config.showUnits && bytes >= 0 ? parts[1] : "";
        return m;
    }

    private Metric refreshMetric() {
        Metric m = base("refresh", config.fpsColor);
        m.value = Double.isNaN(refreshHz) ? "—"
                : String.format(Locale.US, "%.0f", refreshHz);
        m.unit = config.showUnits && !Double.isNaN(refreshHz) ? "Hz" : "";
        m.progress = Double.isNaN(refreshHz) ? Float.NaN
                : (float) Math.min(1.0, refreshHz / 240.0);
        m.history = Double.isNaN(refreshHz) ? Float.NaN : (float) refreshHz;
        m.graphMax = 240f;
        return m;
    }

    private Metric simple(String id, String value, String unit, String secondary) {
        Metric m = base(id, metricColor(id));
        m.value = value == null || value.isEmpty() ? "—" : value;
        m.unit = unit == null ? "" : unit;
        m.secondary = secondary;
        return m;
    }

    private Metric base(String id, int color) {
        Metric m = new Metric();
        m.id = id;
        m.label = displayLabel(id);
        m.color = color;
        return m;
    }

    private int metricColor(String id) {
        if (id.startsWith("cpu_")) {
            return config.cpuColor;
        }
        if (id.startsWith("battery")) {
            return config.gpuColor;
        }
        if (id.startsWith("ram") || id.startsWith("storage")) {
            return config.ramColor;
        }
        if ("down".equals(id) || "up".equals(id) || id.startsWith("rx")
                || id.startsWith("tx") || "network_type".equals(id) || "ip".equals(id)) {
            return config.netColor;
        }
        if ("fps".equals(id) || "frametime".equals(id) || "refresh".equals(id)) {
            return config.fpsColor;
        }
        return config.accentColor;
    }

    private int cpuColorFor(String id) {
        return metricColor(id);
    }

    private int resolveColor(Metric metric) {
        String mode = config.accentMode;
        if ("uniform".equals(mode)) {
            return config.accentColor;
        }
        if ("threshold".equals(mode) && metric.thresholds
                && !Float.isNaN(metric.progress)) {
            if (metric.progress <= metric.low) {
                return config.goodColor;
            }
            if (metric.progress <= metric.medium) {
                return config.warningColor;
            }
            return config.criticalColor;
        }
        return metric.color;
    }

    private static float graphMaxForFps(double fps) {
        if (Double.isNaN(fps) || fps <= 0) {
            return 144f;
        }
        if (fps > 240) {
            return 360f;
        }
        if (fps > 144) {
            return 240f;
        }
        if (fps > 120) {
            return 165f;
        }
        return 144f;
    }

    private String formatFreq(double mhz) {
        if (Double.isNaN(mhz)) {
            return "—";
        }
        if (mhz >= 1000) {
            return String.format(Locale.US, "%.2f", mhz / 1000.0);
        }
        return String.format(Locale.US, "%.0f", mhz);
    }

    private String freqUnit(double mhz) {
        if (Double.isNaN(mhz)) {
            return "";
        }
        return mhz >= 1000 ? "GHz" : "MHz";
    }

    /** Returns the numeric part and the unit of a byte count. */
    private String[] bytesParts(long value) {
        if (value < 0) {
            return new String[]{"—", ""};
        }
        double v = value;
        String[] units = {"B", "KB", "MB", "GB", "TB"};
        int unit = 0;
        while (v >= 1024.0 && unit < units.length - 1) {
            v /= 1024.0;
            unit++;
        }
        String format = unit == 0 ? "%.0f" : (v >= 100 ? "%.0f" : "%.1f");
        return new String[]{String.format(Locale.US, format, v), units[unit]};
    }

    /** Returns the numeric part and unit of a bytes/second rate (or bits/s). */
    private String[] rateParts(double bytesPerSecond) {
        if (Double.isNaN(bytesPerSecond) || bytesPerSecond < 0) {
            return new String[]{"—", ""};
        }
        double value = config.bits ? bytesPerSecond * 8.0 : bytesPerSecond;
        String[] units = config.bits
                ? new String[]{"b/s", "Kb/s", "Mb/s", "Gb/s"}
                : new String[]{"B/s", "KB/s", "MB/s", "GB/s"};
        int unit = 0;
        while (value >= 1024.0 && unit < units.length - 1) {
            value /= 1024.0;
            unit++;
        }
        String format = value >= 100 ? "%.0f" : "%.1f";
        return new String[]{String.format(Locale.US, format, value), units[unit]};
    }

    private String shortDuration(long millis) {
        long seconds = Math.max(0, millis / 1000L);
        long hours = seconds / 3600L;
        long minutes = (seconds % 3600L) / 60L;
        long secs = seconds % 60L;
        if (hours > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs);
        }
        return String.format(Locale.US, "%02d:%02d", minutes, secs);
    }

    private String batteryStatusText(int status) {
        switch (status) {
            case BatteryManager.BATTERY_STATUS_CHARGING:
                return s("Charging", "قيد الشحن");
            case BatteryManager.BATTERY_STATUS_DISCHARGING:
                return s("Discharging", "قيد التفريغ");
            case BatteryManager.BATTERY_STATUS_FULL:
                return s("Full", "مكتملة");
            case BatteryManager.BATTERY_STATUS_NOT_CHARGING:
                return s("Not charging", "لا تشحن");
            default:
                return s("Unknown", "غير معروفة");
        }
    }

    private String batteryHealthText(int health) {
        switch (health) {
            case BatteryManager.BATTERY_HEALTH_GOOD:
                return s("Good", "جيدة");
            case BatteryManager.BATTERY_HEALTH_OVERHEAT:
                return s("Overheat", "حرارة مرتفعة");
            case BatteryManager.BATTERY_HEALTH_DEAD:
                return s("Dead", "تالفة");
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE:
                return s("Over voltage", "جهد مرتفع");
            case BatteryManager.BATTERY_HEALTH_COLD:
                return s("Cold", "باردة");
            case BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE:
                return s("Failure", "عطل");
            default:
                return s("Unknown", "غير معروفة");
        }
    }

    private String networkType(ConnectivityManager manager, Network network,
                               NetworkCapabilities caps) {
        if (caps == null) {
            return s("Offline", "غير متصل");
        }
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            return "Wi-Fi";
        }
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
            return s("Cellular", "شبكة الجوال");
        }
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
            return s("Ethernet", "إيثرنت");
        }
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
            return "VPN";
        }
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) {
            return "Bluetooth";
        }
        return s("Connected", "متصل");
    }

    private String thermalText(int status) {
        if (status < 0) {
            return "—";
        }
        switch (status) {
            case PowerManager.THERMAL_STATUS_NONE:
                return s("Normal", "طبيعية");
            case PowerManager.THERMAL_STATUS_LIGHT:
                return s("Light", "خفيفة");
            case PowerManager.THERMAL_STATUS_MODERATE:
                return s("Moderate", "متوسطة");
            case PowerManager.THERMAL_STATUS_SEVERE:
                return s("Severe", "شديدة");
            case PowerManager.THERMAL_STATUS_CRITICAL:
                return s("Critical", "حرجة");
            case PowerManager.THERMAL_STATUS_EMERGENCY:
                return s("Emergency", "طارئة");
            case PowerManager.THERMAL_STATUS_SHUTDOWN:
                return s("Shutdown", "إيقاف");
            default:
                return s("Unknown", "غير معروفة");
        }
    }

    // ------------------------------------------------------------------
    // Tile view
    // ------------------------------------------------------------------

    private final class Tile {
        final LinearLayout root;
        final TextView label;
        final TextView value;
        final TextView unit;
        final TextView secondary;
        final View dot;
        final RingView ring;
        final BarView bar;
        final SparklineView graph;
        final ArrayDeque<Float> history;
        final String id;
        final int index;

        int accent;

        Tile(Metric metric, boolean chrome, boolean forceInline, int index) {
            id = metric.id;
            this.index = index;
            float scale = config.scale();
            history = histories.get(id);
            accent = resolveColor(metric);

            root = new LinearLayout(PerfOverlay.this);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setAlpha(Math.max(0.15f, Math.min(1f, config.perTileOpacity / 100f)));
            if (chrome) {
                root.setBackground(tileBackground(index));
                root.setPadding(
                        Math.max(dp(2), Math.round(config.scaled(config.tilePaddingH) * 0.75f)),
                        Math.max(dp(2), Math.round(config.scaled(config.tilePaddingV) * 0.75f)),
                        Math.max(dp(2), Math.round(config.scaled(config.tilePaddingH) * 0.75f)),
                        Math.max(dp(2), Math.round(config.scaled(config.tilePaddingV) * 0.75f)));
            } else if ("minimal".equals(config.layout)) {
                root.setPadding(0, Math.max(dp(1), px(2 * scale)),
                        0, Math.max(dp(1), px(2 * scale)));
            } else {
                root.setPadding(0, Math.max(dp(1), px(2 * scale)),
                        0, Math.max(dp(1), px(2 * scale)));
            }

            boolean topLabel = config.showLabels
                    && ("top".equals(config.labelPosition) && !forceInline);
            boolean inlineLabel = config.showLabels && !topLabel;

            LinearLayout labelRow = new LinearLayout(PerfOverlay.this);
            labelRow.setOrientation(LinearLayout.HORIZONTAL);
            labelRow.setGravity(Gravity.CENTER_VERTICAL);

            dot = new View(PerfOverlay.this);
            GradientDrawable dotShape = new GradientDrawable();
            dotShape.setShape(GradientDrawable.OVAL);
            dotShape.setColor(accent);
            dot.setBackground(dotShape);
            if (config.showIcons) {
                LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(
                        Math.max(dp(3), px(5 * scale)),
                        Math.max(dp(3), px(5 * scale)));
                dotParams.setMarginEnd(dp(4));
                labelRow.addView(dot, dotParams);
            }

            label = label(metric.label, config.labelFontSize, config.labelColor, false);
            label.setGravity(horizontalGravity(config.labelAlign));
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setLetterSpacing(isArabicText(metric.label) ? 0f : 0.06f);
            if (topLabel) {
                labelRow.addView(label, new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            } else if (config.showLabels) {
                labelRow.addView(new View(PerfOverlay.this),
                        new LinearLayout.LayoutParams(0, 1, 1f));
            }

            ring = config.showProgress && "circular".equals(config.progressType)
                    ? new RingView() : null;
            if (ring != null) {
                int size = Math.max(dp(12), config.scaled(config.progressSize));
                LinearLayout.LayoutParams ringParams = new LinearLayout.LayoutParams(size, size);
                ringParams.setMarginStart(dp(4));
                labelRow.addView(ring, ringParams);
            }
            if (topLabel || ring != null) {
                root.addView(labelRow, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT));
            }

            LinearLayout valueRow = new LinearLayout(PerfOverlay.this);
            valueRow.setOrientation(LinearLayout.HORIZONTAL);
            valueRow.setGravity(horizontalGravity(config.valueAlign) | Gravity.BOTTOM);

            if (inlineLabel) {
                label.setSingleLine(true);
                label.setMaxWidth(px(96 * scale));
                valueRow.addView(label);
                View gap = new View(PerfOverlay.this);
                LinearLayout.LayoutParams gapParams = new LinearLayout.LayoutParams(
                        Math.max(dp(2), px(6 * scale)), 1);
                valueRow.addView(gap, gapParams);
            }

            value = valueView(Math.max(10, config.valueFontSize), config.textColor);
            valueRow.addView(value, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));

            unit = label("", config.unitFontSize, withAlpha(config.unitColor, 0.85f), false);
            LinearLayout.LayoutParams unitParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            unitParams.setMarginStart(dp(3));
            unitParams.bottomMargin = Math.max(1, px(2 * scale));
            valueRow.addView(unit, unitParams);

            LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            if (topLabel) {
                valueParams.topMargin = Math.max(dp(1), px(2 * scale));
            }
            root.addView(valueRow, valueParams);

            secondary = label("", Math.max(8, config.labelFontSize), config.labelColor, false);
            secondary.setSingleLine(true);
            secondary.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams secondaryParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            secondaryParams.topMargin = Math.max(1, px(1 * scale));
            root.addView(secondary, secondaryParams);

            bar = config.showProgress && "bar".equals(config.progressType)
                    ? new BarView() : null;
            if (bar != null) {
                int height = Math.max(dp(2),
                        config.scaled(config.progressThickness));
                LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, height);
                barParams.topMargin = Math.max(dp(2), px(4 * scale));
                root.addView(bar, barParams);
            }

            graph = !"none".equals(config.graphStyle) ? new SparklineView() : null;
            if (graph != null) {
                int w = Math.max(dp(24), config.scaled(config.graphWidth));
                int h = Math.max(dp(8), config.scaled(config.graphHeight));
                LinearLayout.LayoutParams graphParams = new LinearLayout.LayoutParams(w, h);
                graphParams.topMargin = Math.max(dp(2), px(4 * scale));
                root.addView(graph, graphParams);
            }

            update(metric);
        }

        void update(Metric metric) {
            if (config.hideUnknown && "—".equals(metric.value)) {
                root.setVisibility(View.GONE);
                return;
            }
            root.setVisibility(View.VISIBLE);

            label.setText(metric.label);
            value.setText(metric.value);
            unit.setText(metric.unit);
            unit.setVisibility(config.showUnits && metric.unit != null
                    && !metric.unit.isEmpty() ? View.VISIBLE : View.GONE);

            double reading = numberOf(metric.value);
            int valueColor = config.textColor;
            if (config.lowFpsAlert && "fps".equals(id) && reading > 0
                    && reading < config.alertFpsThreshold) {
                valueColor = config.criticalColor;
            } else if (config.highlightBreaches && reading > config.alertTempThreshold
                    && (id.startsWith("cpu_temp") || id.startsWith("battery_temp"))) {
                valueColor = config.criticalColor;
            }
            value.setTextColor(valueColor);

            StringBuilder extraBuilder = new StringBuilder();
            if (metric.secondary != null && !metric.secondary.isEmpty()) {
                extraBuilder.append(metric.secondary);
            }
            if (config.showFpsAverage && "fps".equals(id) && history.size() >= 3) {
                double sum = 0;
                List<Float> sorted = new ArrayList<>(history);
                Collections.sort(sorted);
                for (float sample : sorted) {
                    if (!Float.isNaN(sample)) sum += sample;
                }
                int low = Math.max(0, (int) ((sorted.size() - 1) * 0.01));
                if (extraBuilder.length() > 0) extraBuilder.append(" · ");
                extraBuilder.append(s("avg", "متوسط") + " "
                        + Math.round(sum / sorted.size()) + " · 1% "
                        + Math.round(sorted.get(low)));
            }
            String extra = extraBuilder.toString();
            boolean showSecondary = (config.showUsedTotal || config.showTotals
                    || config.frametimeInline
                    || (config.showFpsAverage && "fps".equals(id)))
                    && !extra.isEmpty();
            secondary.setText(showSecondary ? extra : "");
            secondary.setVisibility(showSecondary ? View.VISIBLE : View.GONE);

            accent = resolveColor(metric);
            GradientDrawable dotShape = new GradientDrawable();
            dotShape.setShape(GradientDrawable.OVAL);
            dotShape.setColor(accent);
            dot.setBackground(dotShape);

            if (ring != null) {
                ring.set(metric.progress, accent);
            }
            if (bar != null) {
                bar.set(metric.progress, accent);
            }
            if (graph != null) {
                if (!Float.isNaN(metric.history)) {
                    history.addLast(metric.history);
                    int limit = "bars".equals(config.graphStyle) ? 24 : 40;
                    while (history.size() > limit) {
                        history.removeFirst();
                    }
                }
                graph.set(new ArrayList<>(history), accent, config.graphStyle,
                        metric.graphMax, config.graphSmoothing,
                        config.graphBaseline, config.graphAutoScale);
            }
            if (config.valueGlow) {
                value.setShadowLayer(Math.max(4f, px(8 * config.scale())), 0f, 0f,
                        withAlpha(accent, 0.65f));
            } else {
                value.setShadowLayer(0f, 0f, 0f, 0);
            }
        }
    }

    // ------------------------------------------------------------------
    // Custom drawing
    // ------------------------------------------------------------------

    private final class RingView extends View {
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float progress = Float.NaN;
        private int color = 0xFF35E0C0;

        RingView() {
            super(PerfOverlay.this);
            track.setStyle(Paint.Style.STROKE);
            track.setStrokeCap(Paint.Cap.ROUND);
            arc.setStyle(Paint.Style.STROKE);
            arc.setStrokeCap(Paint.Cap.ROUND);
        }

        void set(float progress, int color) {
            this.progress = progress;
            this.color = color;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float stroke = Math.max(dp(1), config.scaled(config.progressThickness));
            float inset = stroke / 2f;
            float size = Math.min(getWidth(), getHeight()) - stroke;
            if (size <= 0) {
                return;
            }
            track.setStrokeWidth(stroke);
            track.setColor(withAlpha(config.borderColor, 0.45f));
            canvas.drawArc(new RectF(inset, inset, inset + size, inset + size),
                    0f, 360f, false, track);
            if (Float.isNaN(progress)) {
                return;
            }
            arc.setStrokeWidth(stroke);
            arc.setColor(color);
            canvas.drawArc(new RectF(inset, inset, inset + size, inset + size),
                    -90f, 360f * Math.max(0f, Math.min(1f, progress)), false, arc);
        }
    }

    private final class BarView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float progress = Float.NaN;
        private int color = 0xFF35E0C0;

        BarView() {
            super(PerfOverlay.this);
        }

        void set(float progress, int color) {
            this.progress = progress;
            this.color = color;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float radius = getHeight() / 2f;
            paint.setColor(withAlpha(config.borderColor, 0.35f));
            canvas.drawRoundRect(new RectF(0, 0, getWidth(), getHeight()),
                    radius, radius, paint);
            if (Float.isNaN(progress)) {
                return;
            }
            paint.setColor(color);
            float width = getWidth() * Math.max(0f, Math.min(1f, progress));
            if (width > 0) {
                canvas.drawRoundRect(new RectF(0, 0, width, getHeight()),
                        radius, radius, paint);
            }
        }
    }

    private final class SparklineView extends View {
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final List<Float> points = new ArrayList<>();
        private int color = 0xFF35E0C0;
        private String style = "area";
        private float maxValue;
        private float smoothing;
        private boolean baseline;
        private boolean autoScale;

        SparklineView() {
            super(PerfOverlay.this);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(Math.max(1f, 1.4f * getResources().getDisplayMetrics().density));
            line.setStrokeCap(Paint.Cap.ROUND);
        }

        void set(List<Float> values, int color, String style, float maxValue,
                 float smoothing, boolean baseline, boolean autoScale) {
            points.clear();
            float alpha = 1f - Math.max(0f, Math.min(0.9f, smoothing));
            float previous = values.isEmpty() ? 0f : values.get(0);
            for (float value : values) {
                previous = previous * (1f - alpha) + value * alpha;
                points.add(previous);
            }
            this.color = color;
            this.style = style;
            this.maxValue = maxValue;
            this.smoothing = smoothing;
            this.baseline = baseline;
            this.autoScale = autoScale;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (points.size() < 2) {
                return;
            }
            int width = getWidth();
            int height = getHeight();
            if (width <= 0 || height <= 0) {
                return;
            }
            float top = autoScale ? maxValue : (maxValue > 0 ? maxValue : 100f);
            if (top <= 0) {
                top = 1f;
                for (float point : points) {
                    top = Math.max(top, point);
                }
            }
            float bottom = 0f;
            if (!baseline) {
                bottom = Float.MAX_VALUE;
                for (float point : points) {
                    bottom = Math.min(bottom, point);
                }
                if (bottom == Float.MAX_VALUE || bottom < 0f) bottom = 0f;
            }
            float span = Math.max(1f, top - bottom);
            float stepX = width / (float) (points.size() - 1);
            float pad = 2f;

            path.reset();
            float firstY = 0;
            for (int i = 0; i < points.size(); i++) {
                float x = i * stepX;
                float y = height - pad - Math.max(0f, Math.min(1f, (points.get(i) - bottom) / span))
                        * (height - pad * 2f);
                if (i == 0) {
                    path.moveTo(x, y);
                    firstY = y;
                } else {
                    path.lineTo(x, y);
                }
            }

            if ("line".equals(style)) {
                line.setColor(color);
                canvas.drawPath(path, line);
            } else if ("bars".equals(style)) {
                float barWidth = width / (float) points.size();
                fill.setColor(withAlpha(color, 0.75f));
                for (int i = 0; i < points.size(); i++) {
                    float x = i * barWidth + barWidth * 0.2f;
                    float y = height - pad - Math.max(0f,
                            Math.min(1f, points.get(i) / top)) * (height - pad * 2f);
                    canvas.drawRoundRect(new RectF(x, y, x + barWidth * 0.6f, height),
                            barWidth * 0.3f, barWidth * 0.3f, fill);
                }
            } else {
                Path area = new Path();
                area.moveTo(0, height);
                area.lineTo(0, firstY);
                for (int i = 1; i < points.size(); i++) {
                    float x = i * stepX;
                    float y = height - pad - Math.max(0f,
                            Math.min(1f, points.get(i) / top)) * (height - pad * 2f);
                    area.lineTo(x, y);
                }
                area.lineTo(width, height);
                area.close();
                fill.setShader(new LinearGradient(0, 0, 0, height,
                        withAlpha(color, 0.42f), withAlpha(color, 0.02f), Shader.TileMode.CLAMP));
                canvas.drawPath(area, fill);
                fill.setShader(null);
                line.setColor(color);
                canvas.drawPath(path, line);
            }
        }
    }

    // ------------------------------------------------------------------
    // Small view helpers
    // ------------------------------------------------------------------

    private TextView valueView(int size, int color) {
        TextView view = new TextView(this);
        view.setText("—");
        view.setTextColor(color);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, size * config.scale());
        Typeface face;
        if (config.monospace) {
            face = "bold".equals(config.valueWeight) || "medium".equals(config.valueWeight)
                    ? Fonts.monoBold(this) : Fonts.mono(this);
        } else {
            face = "normal".equals(config.valueWeight)
                    ? Fonts.regular(this) : Fonts.bold(this);
        }
        view.setTypeface(face);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, size * config.scale());
        view.setTypeface(bold ? Fonts.bold(this) : Fonts.regular(this));
        return view;
    }

    private String s(String english, String arabicText) {
        return arabic ? arabicText : english;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** dp (already multiplied by the user scale) to pixels. */
    private int px(float dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    /** Parses a displayed numeric reading; unavailable values become NaN. */
    private static double numberOf(String text) {
        if (text == null || text.isEmpty()) return Double.NaN;
        StringBuilder cleaned = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c >= '0' && c <= '9') || c == '.' || c == '-') cleaned.append(c);
        }
        try {
            return Double.parseDouble(cleaned.toString());
        } catch (NumberFormatException ignored) {
            return Double.NaN;
        }
    }

    /** Horizontal gravity matching the desktop label/value alignment options. */
    private static int horizontalGravity(String align) {
        if ("center".equals(align)) return Gravity.CENTER_HORIZONTAL;
        if ("end".equals(align)) return Gravity.END;
        return Gravity.START;
    }

    private static int alphaOf(int color) {
        return (color >>> 24) & 0xFF;
    }

    private static int withAlpha(int color, float factor) {
        int alpha = Math.max(0, Math.min(255, Math.round(alphaOf(color) * factor)));
        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    private static boolean isArabicText(String value) {
        if (value == null) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= 0x0600 && c <= 0x06FF) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Notification
    // ------------------------------------------------------------------

    private void createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL, s("Performance overlay", "الطبقة العائمة"),
                NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        manager.createNotificationChannel(channel);
    }

    private Notification notification() {
        Intent open = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pending = PendingIntent.getActivity(this, 0, open,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                        ? PendingIntent.FLAG_IMMUTABLE : 0);

        Intent customize = new Intent(this, OverlayCustomizeActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent customizePending = PendingIntent.getActivity(this, 1, customize,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                        ? PendingIntent.FLAG_IMMUTABLE : 0);

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        return builder
                .setContentTitle(s("Performance overlay is running", "الطبقة العائمة تعمل"))
                .setContentText(s("Tap to open CleanMeter", "اضغط لفتح كلين ميتر"))
                .setSmallIcon(android.R.drawable.ic_menu_info_details)
                .setContentIntent(pending)
                .addAction(android.R.drawable.ic_menu_edit,
                        s("Customize", "تخصيص"), customizePending)
                .setOngoing(true)
                .build();
    }
}
