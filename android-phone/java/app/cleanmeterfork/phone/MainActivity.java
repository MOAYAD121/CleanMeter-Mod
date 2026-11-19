package app.cleanmeterfork.phone;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.TrafficStats;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.StatFs;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import rikka.shizuku.Shizuku;

/**
 * CleanMeter Phone — a standalone, offline hardware monitor for Android.
 *
 * It deliberately uses only framework widgets and permissions so the APK has
 * no third-party runtime dependencies, no ads, no analytics and no network
 * access of its own. Everything is sampled from public Android APIs and
 * world-readable kernel counters.
 */
public class MainActivity extends Activity {

    private static final int BG = 0xFF070C15;
    private static final int CARD = 0xFF101A2B;
    private static final int BORDER = 0xFF20304A;
    private static final int TEXT = 0xFFE8F0FA;
    private static final int MUTED = 0xFF8FA3BF;
    private static final int TEAL = 0xFF2DD4BF;
    private static final int BLUE = 0xFF60A5FA;
    private static final int PURPLE = 0xFFA78BFA;
    private static final int AMBER = 0xFFFBBF24;
    private static final int GREEN = 0xFF34D399;
    private static final int RED = 0xFFF87171;
    private static final int TRACK = 0xFF1B2740;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, TextView> values = new HashMap<>();
    private final Map<String, ProgressBar> bars = new HashMap<>();

    private ScrollView scroll;
    private LinearLayout content;
    private SharedPreferences preferences;
    private boolean arabic;

    private BatteryManager batteryManager;
    private ConnectivityManager connectivityManager;
    private ActivityManager activityManager;
    private PowerManager powerManager;
    private TextView updatedView;

    private long lastCpuTotal = -1;
    private long lastCpuIdle = -1;
    private double lastCpuPercent = Double.NaN;
    private long lastRx = -1;
    private long lastTx = -1;
    private long lastNetAt = 0;

    private final ShizukuShell.Sampler cpuSampler = new ShizukuShell.Sampler();
    private volatile double shizukuCpuPercent = Double.NaN;
    private volatile boolean cpuPolling;
    private volatile boolean destroyed;
    private TextView shizukuStatusView;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 1000L);
        }
    };

    private final Runnable shizukuTicker = new Runnable() {
        @Override
        public void run() {
            pollShizukuCpu();
            handler.postDelayed(this, 2000L);
        }
    };

    private final Shizuku.OnRequestPermissionResultListener permissionListener =
            (requestCode, grantResult) -> {
                if (requestCode != ShizukuShell.REQUEST_CODE) {
                    return;
                }
                handler.post(() -> {
                    if (destroyed) {
                        return;
                    }
                    buildUi();
                    scroll.scrollTo(0, 0);
                });
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        preferences = getSharedPreferences("cleanmeterfork", Context.MODE_PRIVATE);
        String saved = preferences.getString("lang", null);
        if (saved == null) {
            saved = "ar".equals(Locale.getDefault().getLanguage()) ? "ar" : "en";
        }
        arabic = "ar".equals(saved);

        batteryManager = (BatteryManager) getSystemService(BATTERY_SERVICE);
        connectivityManager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        activityManager = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        powerManager = (PowerManager) getSystemService(POWER_SERVICE);

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);

        // Android 15 (targetSdk 35) draws every window edge-to-edge, so the
        // content would otherwise slide under the status and navigation bars.
        // Frameworks insets are consumed here instead of relying on
        // fitsSystemWindows so the behaviour is the same on API 23..35.
        // All four sides are padded on purpose: in landscape the three-button
        // navigation bar sits on the short (side) edge, so ignoring the
        // horizontal insets clipped every value behind the bar.
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            int left;
            int top;
            int right;
            int bottom;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                left = bars.left;
                top = bars.top;
                right = bars.right;
                bottom = bars.bottom;
            } else {
                left = insets.getSystemWindowInsetLeft();
                top = insets.getSystemWindowInsetTop();
                right = insets.getSystemWindowInsetRight();
                bottom = insets.getSystemWindowInsetBottom();
            }
            if (v.getPaddingLeft() != left || v.getPaddingTop() != top
                    || v.getPaddingRight() != right || v.getPaddingBottom() != bottom) {
                v.setPadding(left, top, right, bottom);
            }
            return insets;
        });

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(scroll);
        buildUi();
        try {
            Shizuku.addRequestPermissionResultListener(permissionListener);
        } catch (Throwable ignored) {
            // The listener is a convenience; the card still works without it.
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
        handler.removeCallbacks(shizukuTicker);
        handler.post(shizukuTicker);

        // Returning from the "display over other apps" system screen: start the
        // overlay the user asked for instead of making them tap again.
        if (preferences.getBoolean("overlayPending", false) && Settings.canDrawOverlays(this)) {
            preferences.edit().putBoolean("overlayPending", false).apply();
            requestNotificationPermission();
            PerfOverlay.start(this);
            handler.postDelayed(() -> {
                buildUi();
                scroll.scrollTo(0, 0);
            }, 600L);
        }

        // The Customize screen can switch the language; pick that up here so
        // this screen never stays in the old one.
        boolean storedArabic = "ar".equals(preferences.getString("lang", arabic ? "ar" : "en"));
        if (storedArabic != arabic) {
            arabic = storedArabic;
            buildUi();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != 1) {
            return;
        }
        // Android hides every non-system overlay while a permission dialog is on
        // screen (an anti-tapjacking rule). Re-add the panel once the dialog is
        // gone so the user actually sees the overlay they just started.
        handler.postDelayed(() -> {
            if (PerfOverlay.isRunning(this)) {
                PerfOverlay.stop(this);
                handler.postDelayed(() -> {
                    PerfOverlay.start(this);
                    buildUi();
                }, 250L);
            }
        }, 500L);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(ticker);
        handler.removeCallbacks(shizukuTicker);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        handler.removeCallbacks(ticker);
        handler.removeCallbacks(shizukuTicker);
        try {
            Shizuku.removeRequestPermissionResultListener(permissionListener);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    // ------------------------------------------------------------------
    // UI construction
    // ------------------------------------------------------------------

    private void buildUi() {
        content.removeAllViews();
        values.clear();
        bars.clear();
        content.setLayoutDirection(arabic ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        content.setPadding(0, dp(6), 0, dp(22));

        addHeader();
        addOverlayCard();
        addShizukuCard();
        addFontCard();
        addBatteryCard();
        addCpuCard();
        addMemoryCard();
        addStorageCard();
        addNetworkCard();
        addDeviceCard();
        addFooter();

        refresh();
    }

    private void addHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(20), dp(16), dp(20), dp(8));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView brand = text("CleanMeter", 29, TEXT, true);
        top.addView(brand, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView language = pill(arabic ? "English" : "العربية", TEXT, 0xFF16233A);
        language.setOnClickListener(v -> {
            arabic = !arabic;
            preferences.edit().putString("lang", arabic ? "ar" : "en").apply();
            restartOverlayIfRunning();
            buildUi();
            scroll.scrollTo(0, 0);
        });
        top.addView(language, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        header.addView(top);

        TextView tagline = text(
                s("Phone hardware monitor — offline", "مراقبة عتاد الهاتف — دون اتصال"),
                13, MUTED, false);
        LinearLayout.LayoutParams tagParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tagParams.topMargin = dp(3);
        header.addView(tagline, tagParams);

        LinearLayout status = new LinearLayout(this);
        status.setOrientation(LinearLayout.HORIZONTAL);
        status.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusParams.topMargin = dp(12);

        TextView live = pill("●  " + s("LIVE", "مباشر"), GREEN, 0x1F34D399);
        status.addView(live);
        status.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        updatedView = text(s("updated —", "آخر تحديث —"), 11, MUTED, false);
        updatedView.setGravity(Gravity.END);
        status.addView(updatedView);
        header.addView(status, statusParams);

        content.addView(header);
    }

    private void addOverlayCard() {
        LinearLayout card = addCard(s("Floating overlay", "الطبقة العائمة"), TEAL);

        TextView note = text(s(
                "A small always-on-top panel with CPU load, real FPS, clock, screen refresh rate, RAM, battery temperature and network speed. It stays above games and other apps, like the desktop overlay. FPS and system CPU need the optional Shizuku card below; without it those rows stay on a dash.",
                "لوحة صغيرة تبقى فوق كل التطبيقات والألعاب: حمل المعالج، الإطارات الحقيقية، التردد، معدل تحديث الشاشة، الذاكرة، حرارة البطارية، وسرعة الشبكة — مثل طبقة نسخة الويندوز. قياس الإطارات وحمل المعالج يحتاج بطاقة Shizuku الاختيارية أدناه، وبدونها يبقى الصفان على شرطة."),
                12, MUTED, false);
        card.addView(note);

        boolean allowed = Settings.canDrawOverlays(this);
        boolean running = allowed && PerfOverlay.isRunning(this);

        TextView status = text(running ? s("Status: running", "الحالة: تعمل")
                        : allowed ? s("Status: ready", "الحالة: جاهزة")
                        : s("Status: needs permission", "الحالة: تحتاج صلاحية"),
                12, running ? GREEN : (allowed ? BLUE : AMBER), true);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusParams.topMargin = dp(8);
        statusParams.bottomMargin = dp(8);
        card.addView(status, statusParams);

        TextView button = pill(running ? s("Stop overlay", "إيقاف الطبقة")
                        : s("Start overlay", "تشغيل الطبقة"),
                TEXT, running ? 0xFF2A1620 : 0xFF12291F);
        button.setOnClickListener(v -> toggleOverlay());
        card.addView(button, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // The same Customize screen the running notification opens. It edits
        // every property of the panel (palette, layout, typography, readings)
        // and the running overlay rebuilds itself on each change.
        TextView customize = pill(s("Customize overlay", "تخصيص الطبقة"), TEXT, 0xFF16233A);
        customize.setOnClickListener(v -> openCustomize());
        LinearLayout.LayoutParams customizeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        customizeParams.topMargin = dp(8);
        card.addView(customize, customizeParams);

        TextView hint = text(s(
                "If the panel does not appear, allow \"Display over other apps\" for CleanMeter in system settings. Some apps (banking, Settings) hide every overlay while they are in front; the panel returns as soon as you leave them.",
                "لو لم تظهر اللوحة، اسمح بخيار «الظهور فوق التطبيقات الأخرى» لكلين ميتر من إعدادات النظام. بعض التطبيقات (البنوك، الإعدادات) تخفي كل الطبقات أثناء وجودها في المقدمة، وتعود اللوحة فور خروجك منها."),
                11, MUTED, false);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintParams.topMargin = dp(8);
        card.addView(hint, hintParams);
    }

    private void addShizukuCard() {
        LinearLayout card = addCard(s("Shizuku — real FPS & CPU", "Shizuku — إطارات ومعالج حقيقيان"),
                0xFF60A5FA);

        TextView note = text(s(
                "Android hides two numbers from normal apps: the system-wide CPU load and the frame rate of the app in front. When Shizuku is installed and running (started once over ADB or with root), CleanMeter borrows its shell to read both, and the floating panel shows them live. Optional — every other card works without it.",
                "أندرويد يخفي رقمين عن التطبيقات العادية: حمل المعالج في النظام كله، ومعدل إطارات التطبيق الذي في المقدمة. عندما يكون Shizuku مثبتًا ويعمل (تشغيل مرة واحدة عبر ADB أو بصلاحيات Root)، يستعير كلين ميتر صلاحياته ليقرأ الرقمين وتعرضهما الطبقة العائمة مباشرة. اختياري — بقية البطاقات تعمل بدونه."),
                12, MUTED, false);
        card.addView(note);

        shizukuStatusView = text("", 12, MUTED, true);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusParams.topMargin = dp(8);
        statusParams.bottomMargin = dp(8);
        card.addView(shizukuStatusView, statusParams);

        boolean granted = ShizukuShell.granted();
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER_VERTICAL);

        TextView grant = pill(granted ? s("Permission granted ✓", "الصلاحية ممنوحة ✓")
                        : s("Grant permission", "منح الصلاحية"),
                TEXT, granted ? 0xFF12291F : 0xFF16233A);
        grant.setOnClickListener(v -> {
            if (!granted) {
                if (!ShizukuShell.installed(this) || !ShizukuShell.alive()) {
                    openShizuku();
                    return;
                }
                ShizukuShell.request();
            }
        });
        buttons.addView(grant, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView open = pill(s("Open Shizuku", "فتح Shizuku"), TEXT, 0xFF1F2A44);
        open.setOnClickListener(v -> openShizuku());
        LinearLayout.LayoutParams openParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        openParams.setMarginStart(dp(8));
        buttons.addView(open, openParams);
        card.addView(buttons);

        TextView hint = text(s(
                "On a phone without root Shizuku must be started again after every reboot (Shizuku → Start, or the ADB command the app shows). This app picks the readings up by itself as soon as Shizuku runs and the permission is granted — no restart needed.",
                "على هاتف بلا Root يجب تشغيل Shizuku من جديد بعد كل إعادة إقلاع (Shizuku ← Start، أو أمر ADB الذي يعرضه التطبيق). هذا التطبيق يلتقط القراءات تلقائيًا فور عمل Shizuku ومنح الصلاحية — دون إعادة تشغيل."),
                11, MUTED, false);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintParams.topMargin = dp(8);
        card.addView(hint, hintParams);

        refreshShizukuStatus();
    }

    private void openShizuku() {
        try {
            Intent launch = getPackageManager()
                    .getLaunchIntentForPackage(ShizukuShell.MANAGER_PACKAGE);
            if (launch != null) {
                startActivity(launch);
                return;
            }
        } catch (Throwable ignored) {
        }
        // Not installed: point at the official download page instead of failing
        // silently when the user taps the button.
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://shizuku.rikka.app/download/")));
        } catch (Throwable ignored) {
        }
    }

    private void refreshShizukuStatus() {
        if (shizukuStatusView == null) {
            return;
        }
        String value;
        int color;
        if (!ShizukuShell.installed(this)) {
            value = s("Status: Shizuku is not installed", "الحالة: Shizuku غير مثبت");
            color = MUTED;
        } else if (!ShizukuShell.alive()) {
            value = s("Status: installed but not running", "الحالة: مثبت لكنه لا يعمل");
            color = AMBER;
        } else if (!ShizukuShell.supported()) {
            value = s("Status: Shizuku is too old — update it", "الحالة: إصدار Shizuku قديم — حدّثه");
            color = AMBER;
        } else if (!ShizukuShell.granted()) {
            value = s("Status: permission needed", "الحالة: تحتاج صلاحية Shizuku");
            color = AMBER;
        } else if (ShizukuShell.root()) {
            value = s("Status: connected as root", "الحالة: متصل بصلاحيات Root");
            color = GREEN;
        } else {
            value = s("Status: connected over ADB shell", "الحالة: متصل عبر ADB shell");
            color = GREEN;
        }
        shizukuStatusView.setText(value);
        shizukuStatusView.setTextColor(color);
    }

    /**
     * Reads the real system CPU load through Shizuku, off the main thread so a
     * slow binder call can never stall the cards.
     */
    private void pollShizukuCpu() {
        if (cpuPolling || destroyed) {
            return;
        }
        if (!ShizukuShell.granted()) {
            shizukuCpuPercent = Double.NaN;
            return;
        }
        cpuPolling = true;
        new Thread(() -> {
            double percent = Double.NaN;
            try {
                percent = cpuSampler.sampleCpu();
            } catch (Throwable ignored) {
            }
            final double result = percent;
            handler.post(() -> {
                cpuPolling = false;
                if (!destroyed) {
                    shizukuCpuPercent = result;
                }
            });
        }, "shizuku-cpu").start();
    }

    /**
     * The overlay reads the language and the typeface when its views are built,
     * so a change from this screen only reaches a running panel after a restart.
     * Without this, switching to English left an Arabic overlay until the user
     * stopped and started it by hand.
     */
    private void restartOverlayIfRunning() {
        if (!PerfOverlay.isRunning(this)) {
            return;
        }
        PerfOverlay.stop(this);
        handler.postDelayed(() -> PerfOverlay.start(this), 300L);
    }

    private void toggleOverlay() {
        if (PerfOverlay.isRunning(this)) {
            PerfOverlay.stop(this);
            buildUi();
            scroll.scrollTo(0, 0);
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            preferences.edit().putBoolean("overlayPending", true).apply();
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            } catch (Throwable ignored) {
                // Some vendors hide that screen; the hint below the button explains it.
            }
            return;
        }
        requestNotificationPermission();
        PerfOverlay.start(this);
        handler.postDelayed(() -> {
            buildUi();
            scroll.scrollTo(0, 0);
        }, 400L);
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
            } catch (Throwable ignored) {
            }
        }
    }

    private void openCustomize() {
        try {
            startActivity(new Intent(this, OverlayCustomizeActivity.class));
        } catch (Throwable ignored) {
            // The activity is declared in the manifest; if a vendor ROM refuses
            // the launch, the running notification opens the same screen.
        }
    }

    private void addFontCard() {
        LinearLayout card = addCard(s("Typeface", "الخط"), 0xFFA78BFA);

        TextView note = text(s(
                "Five font families ship inside the app, so Arabic and Latin text look the same on every phone. The choice is saved and also used by the floating panel.",
                "خمسة خطوط مضمّنة داخل التطبيق، فيظهر النص العربي والإنجليزي بنفس الشكل على كل هاتف. الاختيار محفوظ ويُستخدم في الطبقة العائمة أيضًا."),
                12, MUTED, false);
        card.addView(note);

        HorizontalScrollView scroller = new HorizontalScrollView(this);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setClipToPadding(false);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        String current = Fonts.family(this);
        for (String[] option : Fonts.FAMILIES) {
            boolean selected = option[0].equals(current);
            TextView chip = pill(option[1], selected ? TEXT : MUTED,
                    selected ? 0xFF1F2A44 : 0x00000000);
            chip.setTypeface(selected ? Typeface.create(Fonts.preview(this, option[0]), Typeface.BOLD)
                    : Fonts.preview(this, option[0]));
            chip.setTextSize(12);
            chip.setOnClickListener(v -> {
                preferences.edit().putString(Fonts.PREF_FAMILY, option[0]).apply();
                restartOverlayIfRunning();
                buildUi();
                scroll.scrollTo(0, 0);
            });
            LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            chipParams.setMarginEnd(dp(8));
            row.addView(chip, chipParams);
        }
        scroller.addView(row);

        LinearLayout.LayoutParams scrollerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scrollerParams.topMargin = dp(10);
        card.addView(scroller, scrollerParams);
    }

    private void addBatteryCard() {
        LinearLayout card = addCard(s("Battery", "البطارية"), GREEN);
        addBar(card, GREEN, "batteryBar");
        addRow(card, s("Level", "مستوى الشحن"), "batteryLevel");
        addRow(card, s("Status", "الحالة"), "batteryStatus");
        addRow(card, s("Temperature", "الحرارة"), "batteryTemp");
        addRow(card, s("Voltage", "الجهد"), "batteryVoltage");
        addRow(card, s("Current", "التيار"), "batteryCurrent");
        addRow(card, s("Power", "القدرة"), "batteryPower");
        addRow(card, s("Health", "الصحة"), "batteryHealth");
        addRow(card, s("Power source", "مصدر الطاقة"), "batteryPlug");
        addRow(card, s("Technology", "التقنية"), "batteryTech");
    }

    private void addCpuCard() {
        LinearLayout card = addCard(s("Processor", "المعالج"), BLUE);
        addLongRow(card, s("Model", "الطراز"), "cpuModel");
        addBar(card, BLUE, "cpuBar");
        addRow(card, s("Usage", "الاستخدام"), "cpuUsage");
        addRow(card, s("Cores", "الأنوية"), "cpuCores");
        addRow(card, s("Average frequency", "التردد المتوسط"), "cpuFreq");
        addRow(card, s("Maximum frequency", "التردد الأقصى"), "cpuMaxFreq");
        addRow(card, s("Governor", "منظّم التردد"), "cpuGovernor");
        addRow(card, s("Temperature", "الحرارة"), "cpuTemp");
        addRow(card, s("Architecture", "المعمارية"), "cpuAbi");
    }

    private void addMemoryCard() {
        LinearLayout card = addCard(s("Memory", "الذاكرة"), PURPLE);
        addBar(card, PURPLE, "memoryBar");
        addRow(card, s("Used", "المستخدم"), "memoryUsed");
        addRow(card, s("Available", "المتاح"), "memoryAvailable");
        addRow(card, s("Total", "الإجمالي"), "memoryTotal");
        addRow(card, s("Usage", "نسبة الاستخدام"), "memoryPercent");
        addRow(card, s("Low memory", "ذاكرة منخفضة"), "memoryLow");
    }

    private void addStorageCard() {
        LinearLayout card = addCard(s("Storage", "التخزين"), AMBER);
        addBar(card, AMBER, "storageBar");
        addRow(card, s("Internal used", "المستخدم داخليًا"), "storageInternalUsed");
        addRow(card, s("Internal free", "المتاح داخليًا"), "storageInternalFree");
        addRow(card, s("Internal usage", "استخدام الداخل"), "storageInternalPercent");
        addRow(card, s("External used", "المستخدم خارجيًا"), "storageExternalUsed");
        addRow(card, s("External free", "المتاح خارجيًا"), "storageExternalFree");
        addRow(card, s("External usage", "استخدام الخارج"), "storageExternalPercent");
    }

    private void addNetworkCard() {
        LinearLayout card = addCard(s("Network", "الشبكة"), TEAL);
        addRow(card, s("Connection", "الاتصال"), "networkType");
        addRow(card, s("Downlink", "سرعة التنزيل"), "networkDown");
        addRow(card, s("Uplink", "سرعة الرفع"), "networkUp");
        addRow(card, s("IP address", "عنوان IP"), "networkIp");
        addRow(card, s("Received", "المستلم"), "networkRx");
        addRow(card, s("Sent", "المرسل"), "networkTx");
        addRow(card, s("Receive rate", "معدل التنزيل"), "networkRxRate");
        addRow(card, s("Send rate", "معدل الرفع"), "networkTxRate");
        addRow(card, s("Metered", "شبكة محدودة"), "networkMetered");
    }

    private void addDeviceCard() {
        LinearLayout card = addCard(s("Device", "الجهاز"), MUTED);
        addRow(card, s("Manufacturer", "الشركة"), "deviceManufacturer");
        addLongRow(card, s("Model", "الطراز"), "deviceModel");
        addRow(card, s("Android", "أندرويد"), "deviceAndroid");
        addRow(card, s("API level", "مستوى الواجهة"), "deviceSdk");
        addRow(card, s("Security patch", "تحديث الأمان"), "devicePatch");
        addRow(card, s("Uptime", "مدة التشغيل"), "deviceUptime");
        addRow(card, s("Screen", "الشاشة"), "deviceScreen");
        addRow(card, s("Density", "الكثافة"), "deviceDensity");
        addRow(card, s("Refresh rate", "معدل التحديث"), "deviceRefresh");
        addRow(card, s("Thermal status", "الحالة الحرارية"), "deviceThermal");
        addRow(card, s("App version", "إصدار التطبيق"), "deviceVersion");
    }

    private void addFooter() {
        TextView footer = text(
                s("Offline • No ads • No telemetry • GPL-3.0",
                        "يعمل دون اتصال • بلا إعلانات • بلا قياسات عن بُعد • رخصة GPL-3.0"),
                11, MUTED, false);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(6);
        params.bottomMargin = dp(8);
        footer.setPadding(dp(24), dp(8), dp(24), dp(8));
        content.addView(footer, params);
    }

    private LinearLayout addCard(String title, int accent) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable background = new GradientDrawable();
        background.setColor(CARD);
        background.setCornerRadius(dp(18));
        background.setStroke(dp(1), BORDER);
        card.setBackground(background);
        card.setPadding(dp(16), dp(14), dp(16), dp(10));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        View dot = new View(this);
        GradientDrawable dotBackground = new GradientDrawable();
        dotBackground.setShape(GradientDrawable.OVAL);
        dotBackground.setColor(accent);
        dot.setBackground(dotBackground);
        titleRow.addView(dot, new LinearLayout.LayoutParams(dp(8), dp(8)));

        TextView heading = text(title, 12, accent, true);
        heading.setLetterSpacing(arabic ? 0.01f : 0.09f);
        LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        headingParams.setMarginStart(dp(9));
        titleRow.addView(heading, headingParams);

        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.bottomMargin = dp(5);
        card.addView(titleRow, titleParams);

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.setMargins(dp(16), 0, dp(16), dp(12));
        content.addView(card, cardParams);
        return card;
    }

    private void addRow(LinearLayout parent, String label, String key) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));

        TextView name = text(label, 14, MUTED, false);
        name.setMaxLines(2);
        row.addView(name, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView value = text("—", 15, TEXT, true);
        value.setGravity(Gravity.END);
        value.setMaxLines(2);
        // Kernel values such as the governor can be long; ellipsize instead of
        // cutting a glyph in half at the card edge.
        value.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        valueParams.setMarginStart(dp(12));
        row.addView(value, valueParams);

        values.put(key, value);
        parent.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void addLongRow(LinearLayout parent, String label, String key) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(0, dp(8), 0, dp(8));

        TextView name = text(label, 13, MUTED, false);
        block.addView(name);

        TextView value = text("—", 15, TEXT, true);
        LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        valueParams.topMargin = dp(1);
        block.addView(value, valueParams);
        values.put(key, value);

        parent.addView(block, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private ProgressBar addBar(LinearLayout parent, int color, String key) {
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(0);
        bar.setProgressTintList(ColorStateList.valueOf(color));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(TRACK));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(8));
        params.topMargin = dp(4);
        params.bottomMargin = dp(6);
        parent.addView(bar, params);
        bars.put(key, bar);
        return bar;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(bold ? Fonts.bold(this) : Fonts.regular(this));
        return view;
    }

    private TextView pill(String value, int color, int background) {
        TextView view = text(value, 12, color, true);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(background);
        shape.setCornerRadius(dp(20));
        shape.setStroke(dp(1), 0x332DD4BF);
        view.setBackground(shape);
        view.setPadding(dp(12), dp(6), dp(12), dp(6));
        view.setGravity(Gravity.CENTER);
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    // ------------------------------------------------------------------
    // Data refresh
    // ------------------------------------------------------------------

    private void refresh() {
        try {
            refreshBattery();
            refreshCpu();
            refreshMemory();
            refreshStorage();
            refreshNetwork();
            refreshDevice();
            refreshShizukuStatus();
            if (updatedView != null) {
                updatedView.setText(s("updated ", "آخر تحديث ")
                        + new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()));
            }
        } catch (Throwable ignored) {
            // A vendor ROM can deny one counter; never let that kill the UI.
        }
    }

    private void refreshBattery() {
        Intent intent = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (intent == null) {
            return;
        }
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int percent = (level >= 0 && scale > 0) ? Math.round(level * 100f / scale) : -1;
        set("batteryLevel", percent >= 0 ? percent + "%" : "—");
        setBar("batteryBar", Math.max(0, percent));

        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        set("batteryStatus", batteryStatus(status));

        int temperature = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
        set("batteryTemp", temperature == Integer.MIN_VALUE ? "—"
                : String.format(Locale.US, "%.1f °C", temperature / 10.0));

        int voltage = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
        set("batteryVoltage", voltage > 0
                ? String.format(Locale.US, "%.3f V", voltage / 1000.0) : "—");

        set("batteryHealth", batteryHealth(intent.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)));
        set("batteryPlug", batteryPlug(intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)));

        String technology = intent.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);
        set("batteryTech", technology == null ? "—" : technology);

        int currentUa = Integer.MIN_VALUE;
        try {
            currentUa = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        } catch (Throwable ignored) {
        }
        if (currentUa != Integer.MIN_VALUE && currentUa != 0) {
            double currentMa = currentUa / 1000.0;
            set("batteryCurrent", String.format(Locale.US, "%+.0f mA", currentMa));
            if (voltage > 0) {
                double watts = Math.abs(voltage / 1000.0 * currentMa / 1000.0);
                set("batteryPower", String.format(Locale.US, "%.2f W", watts));
            } else {
                set("batteryPower", "—");
            }
        } else {
            set("batteryCurrent", "—");
            set("batteryPower", "—");
        }
    }

    private void refreshCpu() {
        String model = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            model = Build.SOC_MODEL;
        }
        if (model == null || model.isEmpty() || "unknown".equalsIgnoreCase(model)) {
            model = Sys.cpuModel();
        }
        if (model == null || model.isEmpty()) {
            model = Build.HARDWARE;
        }
        set("cpuModel", model == null ? "—" : model);

        long[] stat = Sys.cpuStat();
        if (stat != null) {
            if (lastCpuTotal > 0 && stat[0] > lastCpuTotal) {
                long totalDelta = stat[0] - lastCpuTotal;
                long idleDelta = stat[1] - lastCpuIdle;
                lastCpuPercent = 100.0 * (totalDelta - idleDelta) / totalDelta;
                if (lastCpuPercent < 0) {
                    lastCpuPercent = 0;
                } else if (lastCpuPercent > 100) {
                    lastCpuPercent = 100;
                }
            }
            lastCpuTotal = stat[0];
            lastCpuIdle = stat[1];
        }
        if (Double.isNaN(lastCpuPercent)) {
            // /proc/stat is closed to normal apps; Shizuku can open it.
            if (!Double.isNaN(shizukuCpuPercent)) {
                set("cpuUsage", String.format(Locale.US, "%.0f%%", shizukuCpuPercent));
                setBar("cpuBar", (int) Math.round(shizukuCpuPercent));
            } else {
                set("cpuUsage", "—");
                setBar("cpuBar", 0);
            }
        } else {
            set("cpuUsage", String.format(Locale.US, "%.0f%%", lastCpuPercent));
            setBar("cpuBar", (int) Math.round(lastCpuPercent));
        }

        set("cpuCores", String.valueOf(Runtime.getRuntime().availableProcessors()));
        double average = Sys.cpuFreqAvgMHz();
        set("cpuFreq", Double.isNaN(average) ? "—"
                : String.format(Locale.US, "%.0f MHz", average));
        double maximum = Sys.cpuFreqMaxMHz();
        set("cpuMaxFreq", Double.isNaN(maximum) ? "—"
                : String.format(Locale.US, "%.0f MHz", maximum));
        String governor = Sys.cpuGovernor();
        set("cpuGovernor", governor == null ? "—" : governor);
        double temperature = Sys.cpuTempC();
        set("cpuTemp", Double.isNaN(temperature) ? "—"
                : String.format(Locale.US, "%.1f °C", temperature));
        String[] abis = Build.SUPPORTED_ABIS;
        set("cpuAbi", abis != null && abis.length > 0 ? abis[0] : "—");
    }

    private void refreshMemory() {
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        activityManager.getMemoryInfo(info);
        long used = info.totalMem - info.availMem;
        int percent = info.totalMem > 0 ? (int) Math.round(used * 100.0 / info.totalMem) : 0;

        set("memoryUsed", Sys.bytes(used) + " / " + Sys.bytes(info.totalMem));
        set("memoryAvailable", Sys.bytes(info.availMem));
        set("memoryTotal", Sys.bytes(info.totalMem));
        set("memoryPercent", percent + "%");
        set("memoryLow", info.lowMemory ? s("Yes", "نعم") : s("No", "لا"));
        setBar("memoryBar", percent);
    }

    private void refreshStorage() {
        try {
            StatFs internal = new StatFs(Environment.getDataDirectory().getAbsolutePath());
            long total = internal.getTotalBytes();
            long free = internal.getAvailableBytes();
            long used = total - free;
            int percent = total > 0 ? (int) Math.round(used * 100.0 / total) : 0;
            set("storageInternalUsed", Sys.bytes(used) + " / " + Sys.bytes(total));
            set("storageInternalFree", Sys.bytes(free));
            set("storageInternalPercent", percent + "%");
            setBar("storageBar", percent);
        } catch (Throwable ignored) {
            set("storageInternalUsed", "—");
            set("storageInternalFree", "—");
            set("storageInternalPercent", "—");
        }

        if (Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())) {
            try {
                StatFs external = new StatFs(Environment.getExternalStorageDirectory().getAbsolutePath());
                long total = external.getTotalBytes();
                long free = external.getAvailableBytes();
                long used = total - free;
                int percent = total > 0 ? (int) Math.round(used * 100.0 / total) : 0;
                set("storageExternalUsed", Sys.bytes(used) + " / " + Sys.bytes(total));
                set("storageExternalFree", Sys.bytes(free));
                set("storageExternalPercent", percent + "%");
            } catch (Throwable ignored) {
                set("storageExternalUsed", "—");
                set("storageExternalFree", "—");
                set("storageExternalPercent", "—");
            }
        } else {
            set("storageExternalUsed", s("Not mounted", "غير متاح"));
            set("storageExternalFree", "—");
            set("storageExternalPercent", "—");
        }
    }

    private void refreshNetwork() {
        Network network = connectivityManager.getActiveNetwork();
        NetworkCapabilities capabilities = network == null
                ? null : connectivityManager.getNetworkCapabilities(network);

        String type = s("Offline", "غير متصل");
        if (capabilities != null) {
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                type = "Wi-Fi";
            } else if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                type = s("Cellular", "شبكة الجوال");
            } else if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                type = s("Ethernet", "إيثرنت");
            } else if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                type = "VPN";
            } else if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) {
                type = "Bluetooth";
            }
        }
        set("networkType", type);

        if (capabilities != null) {
            set("networkDown", kbps(capabilities.getLinkDownstreamBandwidthKbps()));
            set("networkUp", kbps(capabilities.getLinkUpstreamBandwidthKbps()));
            set("networkMetered", capabilities.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                    ? s("No", "لا") : s("Yes", "نعم"));

            String ip = "—";
            try {
                LinkProperties properties = connectivityManager.getLinkProperties(network);
                if (properties != null) {
                    List<LinkAddress> addresses = properties.getLinkAddresses();
                    for (LinkAddress address : addresses) {
                        InetAddress inet = address.getAddress();
                        if (inet instanceof Inet4Address && !inet.isLoopbackAddress()) {
                            ip = inet.getHostAddress();
                            break;
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
            set("networkIp", ip == null ? "—" : ip);
        } else {
            set("networkDown", "—");
            set("networkUp", "—");
            set("networkMetered", "—");
            set("networkIp", "—");
        }

        long rx = TrafficStats.getTotalRxBytes();
        long tx = TrafficStats.getTotalTxBytes();
        long now = SystemClock.elapsedRealtime();
        double rxRate = Double.NaN;
        double txRate = Double.NaN;
        if (lastNetAt > 0 && now > lastNetAt) {
            if (rx >= 0 && lastRx >= 0) {
                rxRate = (rx - lastRx) * 1000.0 / (now - lastNetAt);
            }
            if (tx >= 0 && lastTx >= 0) {
                txRate = (tx - lastTx) * 1000.0 / (now - lastNetAt);
            }
        }
        lastRx = rx;
        lastTx = tx;
        lastNetAt = now;

        set("networkRx", Sys.bytes(rx));
        set("networkTx", Sys.bytes(tx));
        set("networkRxRate", Sys.rate(rxRate));
        set("networkTxRate", Sys.rate(txRate));
    }

    private void refreshDevice() {
        set("deviceManufacturer", Build.MANUFACTURER == null ? "—" : Build.MANUFACTURER);
        set("deviceModel", Build.MODEL == null ? "—" : Build.MODEL);
        set("deviceAndroid", Build.VERSION.RELEASE == null ? "—" : Build.VERSION.RELEASE);
        set("deviceSdk", String.valueOf(Build.VERSION.SDK_INT));
        set("devicePatch", Build.VERSION.SECURITY_PATCH == null
                || Build.VERSION.SECURITY_PATCH.isEmpty() ? "—" : Build.VERSION.SECURITY_PATCH);
        set("deviceUptime", Sys.uptime(SystemClock.elapsedRealtime()));

        // getDefaultDisplay() caches the DisplayInfo it was built with, so the
        // resolution kept showing the previous orientation after a rotation
        // (the activity is not recreated). Read the live window metrics.
        int screenWidth;
        int screenHeight;
        float refreshRate;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            android.graphics.Rect bounds = getWindowManager().getCurrentWindowMetrics().getBounds();
            screenWidth = bounds.width();
            screenHeight = bounds.height();
            android.view.Display display = getDisplay();
            refreshRate = display == null ? 0f : display.getRefreshRate();
        } else {
            DisplayMetrics metrics = getResources().getDisplayMetrics();
            screenWidth = metrics.widthPixels;
            screenHeight = metrics.heightPixels;
            refreshRate = getWindowManager().getDefaultDisplay().getRefreshRate();
        }
        set("deviceScreen", screenWidth + " × " + screenHeight);
        set("deviceDensity", getResources().getDisplayMetrics().densityDpi + " dpi");
        set("deviceRefresh", String.format(Locale.US, "%.0f Hz", refreshRate));

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            set("deviceThermal", thermalStatus(powerManager.getCurrentThermalStatus()));
        } else {
            set("deviceThermal", "—");
        }

        try {
            String version = getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName;
            set("deviceVersion", version == null ? "—" : version);
        } catch (Throwable ignored) {
            set("deviceVersion", "—");
        }
    }

    // ------------------------------------------------------------------
    // Formatting helpers
    // ------------------------------------------------------------------

    private void set(String key, String value) {
        TextView view = values.get(key);
        if (view != null) {
            view.setText(value);
        }
    }

    private void setBar(String key, int percent) {
        ProgressBar bar = bars.get(key);
        if (bar != null) {
            bar.setProgress(Math.max(0, Math.min(100, percent)));
        }
    }

    private String s(String english, String arabicText) {
        return arabic ? arabicText : english;
    }

    private String batteryStatus(int status) {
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
                return s("Unknown", "غير معروف");
        }
    }

    private String batteryHealth(int health) {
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

    private String batteryPlug(int plugged) {
        switch (plugged) {
            case BatteryManager.BATTERY_PLUGGED_AC:
                return s("AC charger", "شاحن AC");
            case BatteryManager.BATTERY_PLUGGED_USB:
                return s("USB", "USB");
            case BatteryManager.BATTERY_PLUGGED_WIRELESS:
                return s("Wireless", "لاسلكي");
            case 8:
                return s("Dock", "قاعدة");
            default:
                return s("Battery", "البطارية");
        }
    }

    private String thermalStatus(int status) {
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

    private String kbps(int value) {
        if (value <= 0) {
            return "—";
        }
        if (value >= 1000) {
            return String.format(Locale.US, "%.0f Mbps", value / 1000.0);
        }
        return value + " Kbps";
    }
}
