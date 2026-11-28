package app.cleanmeterfork.phone;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.Locale;

/**
 * The phone counterpart of the desktop "Customize" tab.
 *
 * Every visual property of the floating panel is editable here and applied to
 * the running overlay immediately (the service rebuilds its view on the same
 * preferences), so the user can watch a colour, size, layout or graph change
 * without stopping and starting anything.
 */
public class OverlayCustomizeActivity extends Activity {

    private static final int BG = 0xFF070C15;
    private static final int CARD = 0xFF101A2B;
    private static final int BORDER = 0xFF20304A;
    private static final int TEXT = 0xFFE8F0FA;
    private static final int MUTED = 0xFF8FA3BF;
    private static final int TEAL = 0xFF2DD4BF;
    private static final int CHIP = 0xFF0B1420;
    private static final int CHIP_ON = 0xFF12291F;
    private static final int TRACK = 0xFF1B2740;
    private static final int DANGER = 0xFFF87171;

    private static final int MAX_TITLE = 26;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private SharedPreferences preferences;
    private OverlayConfig config;
    private boolean arabic;

    private ScrollView scroll;
    private LinearLayout content;
    private TextView savedView;
    private Runnable titleCommit;
    private Runnable savedReset;

    private interface IntSetter {
        void set(int value);
    }

    private interface FloatSetter {
        void set(float value);
    }

    private interface BoolSetter {
        void set(boolean value);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        preferences = getSharedPreferences(PerfOverlay.PREFS, Context.MODE_PRIVATE);
        arabic = "ar".equals(preferences.getString("lang",
                "ar".equals(Locale.getDefault().getLanguage()) ? "ar" : "en"));
        config = OverlayConfig.load(this);

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            int left;
            int top;
            int right;
            int bottom;
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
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
    }

    @Override
    protected void onPause() {
        // A title edit is committed on a short delay; make sure leaving the
        // screen never drops the last characters.
        if (titleCommit != null) {
            handler.removeCallbacks(titleCommit);
            config.save(this);
            PerfOverlay.reload(this);
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    // ------------------------------------------------------------------
    // Screen
    // ------------------------------------------------------------------

    private void buildUi() {
        content.removeAllViews();
        content.setLayoutDirection(arabic ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        content.setPadding(0, dp(2), 0, dp(26));

        addTopBar();
        addThemes();
        addColors();
        addFrame();
        addLayout();
        addTypography();
        addElements();
        addProgress();
        addReadings();
        addData();
        addReset();
    }

    private void refresh() {
        int y = scroll.getScrollY();
        buildUi();
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    private void addTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setPadding(dp(20), dp(12), dp(20), dp(4));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView back = text(arabic ? "→" : "←", 24, TEXT, true);
        back.setPadding(dp(2), 0, dp(14), dp(2));
        back.setOnClickListener(v -> finish());
        row.addView(back);

        TextView title = text(s("Customize overlay", "تخصيص الطبقة"), 22, TEXT, true);
        row.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView language = pill(arabic ? "English" : "العربية", TEXT, 0xFF16233A);
        language.setOnClickListener(v -> {
            arabic = !arabic;
            preferences.edit().putString("lang", arabic ? "ar" : "en").apply();
            PerfOverlay.reload(this);
            refresh();
        });
        row.addView(language);
        bar.addView(row);

        savedView = text(s("Changes apply to the overlay live",
                "التغييرات تُطبّق على الطبقة مباشرة"), 11, MUTED, false);
        LinearLayout.LayoutParams noteParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteParams.topMargin = dp(2);
        bar.addView(savedView, noteParams);

        content.addView(bar);
    }

    private void flashSaved() {
        if (savedView == null) {
            return;
        }
        savedView.setText(s("Applied ✓", "تم التطبيق ✓"));
        savedView.setTextColor(TEAL);
        if (savedReset != null) {
            handler.removeCallbacks(savedReset);
        }
        savedReset = () -> {
            savedView.setText(s("Changes apply to the overlay live",
                    "التغييرات تُطبّق على الطبقة مباشرة"));
            savedView.setTextColor(MUTED);
        };
        handler.postDelayed(savedReset, 1400L);
    }

    /** Saves, pushes the new look to a running overlay, and flashes a hint. */
    private void commit() {
        config.save(this);
        PerfOverlay.reload(this);
        flashSaved();
    }

    private void commitAndRebuild() {
        commit();
        refresh();
    }

    // ------------------------------------------------------------------
    // Themes
    // ------------------------------------------------------------------

    private void addThemes() {
        LinearLayout card = addCard(s("Themes", "السمات"));

        TextView hint = text(s("Thirteen palettes, the same ones as the desktop app. A preset only changes colours; your layout and sizes stay.",
                "ثلاثة عشر لونًا، نفس لوحات نسخة الكمبيوتر. السمة تغيّر الألوان فقط، وتخطيطك وأحجامك تبقى كما هي."),
                11, MUTED, false);
        card.addView(hint);

        String active = null;
        for (String preset : OverlayConfig.PRESETS) {
            if (config.matchesPreset(preset)) {
                active = preset;
                break;
            }
        }

        LinearLayout row = null;
        for (int i = 0; i < OverlayConfig.PRESETS.length; i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rowParams.topMargin = dp(8);
                card.addView(row, rowParams);
            }
            String id = OverlayConfig.PRESETS[i];
            boolean selected = id.equals(active);
            View chip = presetChip(id, selected);
            LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            chipParams.setMarginEnd(i % 2 == 0 ? dp(5) : 0);
            chipParams.setMarginStart(i % 2 == 0 ? 0 : dp(5));
            row.addView(chip, chipParams);
        }

        LinearLayout.LayoutParams optionsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        optionsParams.topMargin = dp(14);
        card.addView(choiceBlock(s("Accent mode", "نمط اللون المميز"),
                OverlayConfig.ACCENT_MODES, config.accentMode, null,
                value -> {
                    config.accentMode = value;
                    commitAndRebuild();
                }), optionsParams);
    }

    private View presetChip(String id, boolean selected) {
        OverlayConfig preview = new OverlayConfig();
        preview.preset(id);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable background = new GradientDrawable();
        background.setColor(selected ? CHIP_ON : CHIP);
        background.setCornerRadius(dp(12));
        background.setStroke(dp(selected ? 2 : 1), selected ? TEAL : BORDER);
        box.setBackground(background);
        box.setPadding(dp(11), dp(9), dp(11), dp(9));
        box.setOnClickListener(v -> {
            config.preset(id);
            commitAndRebuild();
        });

        LinearLayout dots = new LinearLayout(this);
        dots.setOrientation(LinearLayout.HORIZONTAL);
        int[] colors = {preview.accentColor, preview.fpsColor, preview.cpuColor,
                preview.ramColor, preview.netColor};
        for (int color : colors) {
            View dot = new View(this);
            GradientDrawable shape = new GradientDrawable();
            shape.setShape(GradientDrawable.OVAL);
            shape.setColor(color);
            shape.setStroke(dp(1), 0x33FFFFFF);
            dot.setBackground(shape);
            LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(10), dp(10));
            dotParams.setMarginEnd(dp(3));
            dots.addView(dot, dotParams);
        }
        box.addView(dots);

        TextView name = text(presetLabel(id), 12, selected ? TEXT : MUTED, selected);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nameParams.topMargin = dp(5);
        nameParams.setMarginStart(dp(2));
        box.addView(name, nameParams);
        return box;
    }

    private String presetLabel(String id) {
        switch (id) {
            case "neon": return s("Neon", "نيون");
            case "ember": return s("Ember", "جمر");
            case "forest": return s("Forest", "غابة");
            case "cyberpunk": return s("Cyberpunk", "سايبربانك");
            case "amber": return s("Amber", "كهرمان");
            case "mono": return s("Mono", "أحادي");
            case "daylight": return s("Daylight", "نهار");
            case "rose": return s("Rose", "وردي");
            case "ocean": return s("Ocean", "محيطي");
            case "matrix": return s("Matrix", "ماتريكس");
            case "frost": return s("Frost", "صقيعي");
            case "vapor": return s("Vapor", "ضبابي");
            default: return s("Midnight", "منتصف الليل");
        }
    }

    // ------------------------------------------------------------------
    // Colours
    // ------------------------------------------------------------------

    private void addColors() {
        LinearLayout card = addCard(s("Colors", "الألوان"));
        TextView hint = text(s("Sixteen slots, exactly like the desktop overlay. Tap a swatch to apply it.",
                "ستة عشر لونًا، تمامًا مثل طبقة الكمبيوتر. اضغط أي لون لتطبيقه فورًا."),
                11, MUTED, false);
        card.addView(hint);

        for (String key : OverlayConfig.COLOR_KEYS) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.topMargin = dp(12);
            card.addView(colorRow(key), params);
        }
    }

    private View colorRow(String key) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);

        TextView title = text(colorTitle(key), 12, TEXT, true);
        block.addView(title);

        HorizontalScrollView scroller = new HorizontalScrollView(this);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setClipToPadding(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        int current = color(key);
        for (int swatch : OverlayConfig.SWATCHES) {
            boolean selected = swatch == current;
            View view = new View(this);
            GradientDrawable shape = new GradientDrawable();
            shape.setShape(GradientDrawable.OVAL);
            shape.setColor(swatch);
            shape.setStroke(dp(selected ? 3 : 1), selected ? 0xFFFFFFFF : 0x33FFFFFF);
            view.setBackground(shape);
            view.setOnClickListener(v -> {
                setColor(key, swatch);
                commitAndRebuild();
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(26), dp(26));
            params.setMarginEnd(dp(7));
            params.topMargin = dp(7);
            row.addView(view, params);
        }
        scroller.addView(row);
        block.addView(scroller);
        return block;
    }

    private String colorTitle(String key) {
        switch (key) {
            case "accent": return s("Accent", "اللون المميز");
            case "background": return s("Background", "الخلفية");
            case "background_accent": return s("Background shade", "درجة الخلفية");
            case "text": return s("Text", "النص");
            case "label": return s("Labels", "التسميات");
            case "unit": return s("Units", "الوحدات");
            case "border": return s("Border", "الحدود");
            case "good": return s("Good", "جيد");
            case "warning": return s("Warning", "تحذير");
            case "critical": return s("Critical", "حرج");
            case "fps": return s("FPS color", "لون الإطارات");
            case "cpu": return s("CPU color", "لون المعالج");
            case "gpu": return s("Battery color", "لون البطارية");
            case "ram": return s("RAM color", "لون الذاكرة");
            case "net": return s("Network color", "لون الشبكة");
            default: return s("Tile fill", "تعبئة البطاقة");
        }
    }

    private int color(String key) {
        switch (key) {
            case "accent": return config.accentColor;
            case "background": return config.backgroundColor;
            case "background_accent": return config.backgroundAccentColor;
            case "text": return config.textColor;
            case "label": return config.labelColor;
            case "unit": return config.unitColor;
            case "border": return config.borderColor;
            case "good": return config.goodColor;
            case "warning": return config.warningColor;
            case "critical": return config.criticalColor;
            case "fps": return config.fpsColor;
            case "cpu": return config.cpuColor;
            case "gpu": return config.gpuColor;
            case "ram": return config.ramColor;
            case "net": return config.netColor;
            default: return config.tileFillColor;
        }
    }

    private void setColor(String key, int value) {
        switch (key) {
            case "accent": config.accentColor = value; break;
            case "background": config.backgroundColor = value; break;
            case "background_accent": config.backgroundAccentColor = value; break;
            case "text": config.textColor = value; break;
            case "label": config.labelColor = value; break;
            case "unit": config.unitColor = value; break;
            case "border": config.borderColor = value; break;
            case "good": config.goodColor = value; break;
            case "warning": config.warningColor = value; break;
            case "critical": config.criticalColor = value; break;
            case "fps": config.fpsColor = value; break;
            case "cpu": config.cpuColor = value; break;
            case "gpu": config.gpuColor = value; break;
            case "ram": config.ramColor = value; break;
            case "net": config.netColor = value; break;
            default: config.tileFillColor = value; break;
        }
    }

    // ------------------------------------------------------------------
    // Background & frame
    // ------------------------------------------------------------------

    private void addFrame() {
        LinearLayout card = addCard(s("Background & frame", "الخلفية والإطار"));

        card.addView(choiceBlock(s("Background style", "نمط الخلفية"),
                OverlayConfig.BACKGROUND_STYLES, config.backgroundStyle, null,
                value -> {
                    config.backgroundStyle = value;
                    commitAndRebuild();
                }));

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(12);
        card.addView(choiceBlock(s("Gradient direction", "اتجاه التدرج"),
                OverlayConfig.GRADIENT_DIRECTIONS, config.gradientDirection, null,
                value -> {
                    config.gradientDirection = value;
                    commitAndRebuild();
                }), params);

        addSlider(card, s("Corner radius", "انحناء الزوايا"), 0, 40,
                config.cornerRadius, " px", value -> config.cornerRadius = value);
        addSlider(card, s("Border width", "سماكة الحدود"), 0, 4,
                config.borderWidth, " px", value -> config.borderWidth = value);
        addSlider(card, s("Panel opacity", "شفافية اللوحة"), 30, 100,
                config.opacity, "%", value -> config.opacity = value);

        card.addView(choiceBlock(s("Tile shape", "شكل البطاقة"),
                OverlayConfig.TILE_SHAPES, config.tileShape,
                new String[]{s("Rounded", "مستديرة"), s("Pill", "حبّة"),
                        s("Square", "مربعة"), s("Cut corner", "زاوية مقطوعة"),
                        s("Circle", "دائرية"), s("Mixed", "مختلطة")},
                value -> {
                    config.tileShape = value;
                    commitAndRebuild();
                }));
        addSwitch(card, s("Cycle tile shapes (Mixed)", "تناوب أشكال البطاقات (مختلطة)"),
                config.mixedTileShapes, value -> {
                    config.mixedTileShapes = value;
                    commitAndRebuild();
                });
        addSlider(card, s("Tile opacity", "شفافية البطاقة"), 15, 100,
                config.perTileOpacity, "%", value -> config.perTileOpacity = value);

        addSwitch(card, s("Show tile background", "إظهار خلفية البطاقات"),
                config.tileBackground, value -> config.tileBackground = value);
        addSwitch(card, s("Show border", "إظهار الحدود"),
                config.border, value -> config.border = value);
        addSwitch(card, s("Show dividers", "إظهار الفواصل"),
                config.divider, value -> config.divider = value);
        addSwitch(card, s("Show shadow", "إظهار الظل"),
                config.shadow, value -> config.shadow = value);
    }

    // ------------------------------------------------------------------
    // Layout
    // ------------------------------------------------------------------

    private void addLayout() {
        LinearLayout card = addCard(s("Layout & size", "التخطيط والحجم"));

        card.addView(choiceBlock(s("Layout", "التخطيط"),
                OverlayConfig.LAYOUTS, config.layout, null,
                value -> {
                    config.layout = value;
                    commitAndRebuild();
                }));

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(12);
        card.addView(choiceBlock(s("Density", "الكثافة"),
                OverlayConfig.DENSITIES, config.density, null,
                value -> {
                    config.density = value;
                    commitAndRebuild();
                }), params);

        LinearLayout.LayoutParams orientationParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        orientationParams.topMargin = dp(12);
        card.addView(choiceBlock(s("Orientation", "الاتجاه"),
                OverlayConfig.ORIENTATIONS, config.orientation, null,
                value -> {
                    config.orientation = value;
                    commitAndRebuild();
                }), orientationParams);

        card.addView(choiceBlock(s("Reading order", "ترتيب القراءات"),
                OverlayConfig.METRIC_ORDERS, config.metricOrder, null,
                value -> {
                    config.metricOrder = value;
                    commitAndRebuild();
                }));

        LinearLayout.LayoutParams alignParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alignParams.topMargin = dp(12);
        card.addView(choiceBlock(s("Label alignment", "محاذاة التسمية"),
                OverlayConfig.ALIGNMENTS, config.labelAlign, null,
                value -> {
                    config.labelAlign = value;
                    commitAndRebuild();
                }), alignParams);

        LinearLayout.LayoutParams valueAlignParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        valueAlignParams.topMargin = dp(12);
        card.addView(choiceBlock(s("Value alignment", "محاذاة القيمة"),
                OverlayConfig.ALIGNMENTS, config.valueAlign, null,
                value -> {
                    config.valueAlign = value;
                    commitAndRebuild();
                }), valueAlignParams);

        addSlider(card, s("Scale", "المقياس"), 60, 180,
                Math.round(config.globalScale * 100f), "x",
                value -> config.globalScale = value / 100f);
        addSlider(card, s("Panel width", "عرض اللوحة"), 96, 260,
                config.minTileWidth, " px", value -> config.minTileWidth = value);
        addSlider(card, s("Tile spacing", "التباعد"), 0, 24,
                config.tileSpacing, " px", value -> config.tileSpacing = value);
        addSlider(card, s("Overlay padding", "حشوة اللوحة"), 0, 32,
                config.overlayPadding, " px", value -> config.overlayPadding = value);

        addSwitch(card, s("Lock position", "قفل الموضع"),
                config.lockPosition, value -> config.lockPosition = value);
    }

    // ------------------------------------------------------------------
    // Typography
    // ------------------------------------------------------------------

    private void addTypography() {
        LinearLayout card = addCard(s("Typography", "الخطوط"));

        addSlider(card, s("Value size", "حجم القيمة"), 12, 36,
                config.valueFontSize, " sp", value -> config.valueFontSize = value);
        addSlider(card, s("Label size", "حجم التسمية"), 7, 18,
                config.labelFontSize, " sp", value -> config.labelFontSize = value);
        addSlider(card, s("Unit size", "حجم الوحدة"), 7, 18,
                config.unitFontSize, " sp", value -> config.unitFontSize = value);
        addSlider(card, s("Decimals", "الكسور العشرية"), 0, 2,
                config.decimals, "", value -> config.decimals = value);
        addSlider(card, s("FPS decimals", "كسور الإطارات"), 0, 2,
                config.fpsDecimals, "", value -> config.fpsDecimals = value);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(12);
        card.addView(choiceBlock(s("Value weight", "سماكة القيمة"),
                OverlayConfig.VALUE_WEIGHTS, config.valueWeight, null,
                value -> {
                    config.valueWeight = value;
                    commitAndRebuild();
                }), params);

        LinearLayout.LayoutParams positionParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        positionParams.topMargin = dp(12);
        card.addView(choiceBlock(s("Label position", "موضع التسمية"),
                OverlayConfig.LABEL_POSITIONS, config.labelPosition, null,
                value -> {
                    config.labelPosition = value;
                    commitAndRebuild();
                }), positionParams);

        addSwitch(card, s("Monospace numbers", "أرقام ثابتة العرض"),
                config.monospace, value -> config.monospace = value);
        addSwitch(card, s("Uppercase labels", "تسميات بأحرف كبيرة"),
                config.uppercaseLabels, value -> config.uppercaseLabels = value);

        LinearLayout.LayoutParams fontParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fontParams.topMargin = dp(14);
        card.addView(fontBlock(), fontParams);
    }

    private View fontBlock() {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.addView(text(s("Typeface", "نوع الخط"), 12, TEXT, true));

        HorizontalScrollView scroller = new HorizontalScrollView(this);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setClipToPadding(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        String current = Fonts.family(this);
        for (String[] option : Fonts.FAMILIES) {
            boolean selected = option[0].equals(current);
            TextView chip = pill(option[1], selected ? TEXT : MUTED,
                    selected ? CHIP_ON : CHIP);
            chip.setTypeface(selected ? Typeface.create(Fonts.preview(this, option[0]), Typeface.BOLD)
                    : Fonts.preview(this, option[0]));
            chip.setTextSize(12);
            chip.setOnClickListener(v -> {
                preferences.edit().putString(Fonts.PREF_FAMILY, option[0]).apply();
                commitAndRebuild();
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.setMarginEnd(dp(8));
            params.topMargin = dp(7);
            row.addView(chip, params);
        }
        scroller.addView(row);
        block.addView(scroller);
        return block;
    }

    // ------------------------------------------------------------------
    // Elements
    // ------------------------------------------------------------------

    private void addElements() {
        LinearLayout card = addCard(s("Elements", "العناصر"));

        addSwitch(card, s("Show icons", "إظهار الأيقونات"),
                config.showIcons, value -> config.showIcons = value);
        addSwitch(card, s("Show labels", "إظهار التسميات"),
                config.showLabels, value -> config.showLabels = value);
        addSwitch(card, s("Show units", "إظهار الوحدات"),
                config.showUnits, value -> config.showUnits = value);
        addSwitch(card, s("Show header", "إظهار الترويسة"),
                config.showHeader, value -> config.showHeader = value);
        addSwitch(card, s("Show accent bar", "إظهار شريط اللون"),
                config.showAccentBar, value -> config.showAccentBar = value);
        addSwitch(card, s("Show clock", "إظهار الساعة"),
                config.showClock, value -> config.showClock = value);
        addSwitch(card, s("Show session time", "إظهار مدة الجلسة"),
                config.showSessionTime, value -> config.showSessionTime = value);
        addSwitch(card, s("Show used / total", "إظهار المستخدم / الإجمالي"),
                config.showUsedTotal, value -> config.showUsedTotal = value);
        addSwitch(card, s("Show network totals", "إظهار إجمالي الشبكة"),
                config.showTotals, value -> config.showTotals = value);
        addSwitch(card, s("Frame time beside FPS", "زمن الإطار بجانب الإطارات"),
                config.frametimeInline, value -> config.frametimeInline = value);
        addSwitch(card, s("Show progress", "إظهار المؤشر"),
                config.showProgress, value -> config.showProgress = value);
        addSwitch(card, s("Value glow", "توهج القيمة"),
                config.valueGlow, value -> config.valueGlow = value);
        addSwitch(card, s("Show close button", "إظهار زر الإغلاق"),
                config.showClose, value -> config.showClose = value);
        addSwitch(card, s("Show source line", "إظهار سطر المصدر"),
                config.showSource, value -> config.showSource = value);

        addSwitch(card, s("Mini mode (compact bar)", "الوضع المصغّر (شريط مدمج)"),
                config.miniMode, value -> {
                    config.miniMode = value;
                    commitAndRebuild();
                });
        addSwitch(card, s("24-hour clock", "ساعة 24 ساعة"),
                config.clock24h, value -> config.clock24h = value);
        addSwitch(card, s("Show date", "إظهار التاريخ"),
                config.showDate, value -> {
                    config.showDate = value;
                    commitAndRebuild();
                });
        addSwitch(card, s("Low FPS warning color", "تلوين تحذيري عند انخفاض الإطارات"),
                config.lowFpsAlert, value -> config.lowFpsAlert = value);
        addSwitch(card, s("Highlight readings over limits", "تلوين القراءات التي تتجاوز الحدود"),
                config.highlightBreaches, value -> config.highlightBreaches = value);
        addSwitch(card, s("Hide unavailable readings", "إخفاء القراءات غير المتاحة"),
                config.hideUnknown, value -> config.hideUnknown = value);
        addSwitch(card, s("Average FPS and 1% low", "متوسط الإطارات وأقل 1%"),
                config.showFpsAverage, value -> config.showFpsAverage = value);
        addSlider(card, s("FPS alert limit", "حد تنبيه الإطارات"), 10, 120,
                config.alertFpsThreshold, " fps", value -> config.alertFpsThreshold = value);
        addSlider(card, s("Temperature alert limit", "حد تنبيه الحرارة"), 50, 110,
                config.alertTempThreshold, " °", value -> config.alertTempThreshold = value);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(14);
        card.addView(titleEditor(), params);
    }

    private View titleEditor() {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);

        block.addView(text(s("Header title", "عنوان الترويسة"), 12, TEXT, true));

        EditText edit = new EditText(this);
        edit.setText(config.title);
        edit.setTextColor(TEXT);
        edit.setTextSize(14);
        edit.setSingleLine(true);
        edit.setTypeface(Fonts.regular(this));
        edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(MAX_TITLE)});
        edit.setImeOptions(EditorInfo.IME_ACTION_DONE);
        GradientDrawable background = new GradientDrawable();
        background.setColor(CHIP);
        background.setCornerRadius(dp(12));
        background.setStroke(dp(1), BORDER);
        edit.setBackground(background);
        edit.setPadding(dp(12), dp(8), dp(12), dp(8));
        LinearLayout.LayoutParams editParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        editParams.topMargin = dp(7);

        Runnable apply = () -> {
            String value = edit.getText().toString().trim();
            if (value.isEmpty()) {
                value = "CLEAN METER";
            }
            config.title = value.toUpperCase(Locale.US);
            config.save(this);
            PerfOverlay.reload(this);
            flashSaved();
        };
        titleCommit = apply;
        edit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                handler.removeCallbacks(titleCommit);
                handler.postDelayed(titleCommit, 450L);
            }
        });
        edit.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) {
                handler.removeCallbacks(titleCommit);
                apply.run();
            }
        });
        edit.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                handler.removeCallbacks(titleCommit);
                apply.run();
                return true;
            }
            return false;
        });
        block.addView(edit, editParams);
        return block;
    }

    // ------------------------------------------------------------------
    // Progress & graphs
    // ------------------------------------------------------------------

    private void addProgress() {
        LinearLayout card = addCard(s("Progress & graphs", "المؤشرات والرسوم"));

        card.addView(choiceBlock(s("Progress style", "نمط المؤشر"),
                OverlayConfig.PROGRESS_TYPES, config.progressType, null,
                value -> {
                    config.progressType = value;
                    commitAndRebuild();
                }));

        addSlider(card, s("Progress size", "حجم المؤشر"), 14, 48,
                config.progressSize, " px", value -> config.progressSize = value);
        addSlider(card, s("Progress thickness", "سماكة المؤشر"), 1, 8,
                config.progressThickness, " px", value -> config.progressThickness = value);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(12);
        card.addView(choiceBlock(s("Graph style", "نمط الرسم"),
                OverlayConfig.GRAPH_STYLES, config.graphStyle, null,
                value -> {
                    config.graphStyle = value;
                    commitAndRebuild();
                }), params);

        addSlider(card, s("Graph width", "عرض الرسم"), 32, 160,
                config.graphWidth, " px", value -> config.graphWidth = value);
        addSlider(card, s("Graph height", "ارتفاع الرسم"), 8, 60,
                config.graphHeight, " px", value -> config.graphHeight = value);
        addSlider(card, s("Graph smoothing", "تنعيم الرسم"), 0, 90,
                Math.round(config.graphSmoothing * 100f), "%",
                value -> config.graphSmoothing = value / 100f);
        addSwitch(card, s("Graph baseline at zero", "خط الأساس عند الصفر"),
                config.graphBaseline, value -> config.graphBaseline = value);
        addSwitch(card, s("Auto-scale graph", "تحجيم الرسم تلقائيًا"),
                config.graphAutoScale, value -> config.graphAutoScale = value);
    }

    // ------------------------------------------------------------------
    // Readings
    // ------------------------------------------------------------------

    private void addReadings() {
        LinearLayout card = addCard(s("Readings", "القراءات"));

        TextView hint = text(s("Choose every row of the panel. Hidden rows are not measured, and unavailable values show a dash — never a guess.",
                "اختر كل صف في اللوحة. الصفوف المخفية لا تُقاس، والقيم غير المتاحة تظهر كشرطة — ولا تُخمَّن أبدًا."),
                11, MUTED, false);
        card.addView(hint);

        addMetricGroup(card, s("Frame rate", "معدل الإطارات"),
                new String[]{"fps", "frametime", "refresh", "resolution"});
        addMetricGroup(card, s("Processor", "المعالج"),
                new String[]{"cpu_load", "cpu_clock", "cpu_max", "cpu_temp",
                        "cpu_governor", "cpu_cores", "cpu_abi"});
        addMetricGroup(card, s("Battery", "البطارية"),
                new String[]{"battery", "battery_temp", "battery_power", "battery_current",
                        "battery_voltage", "battery_status", "battery_health"});
        addMetricGroup(card, s("Memory & storage", "الذاكرة والتخزين"),
                new String[]{"ram", "ram_percent", "storage", "storage_free"});
        addMetricGroup(card, s("Network", "الشبكة"),
                new String[]{"down", "up", "rx_total", "tx_total", "network_type", "ip"});
        addMetricGroup(card, s("System", "النظام"),
                new String[]{"uptime", "session", "thermal", "device", "android"});
    }

    private void addMetricGroup(LinearLayout card, String title, String[] ids) {
        TextView header = text(title, 11, TEAL, true);
        header.setLetterSpacing(arabic ? 0.01f : 0.08f);
        LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        headerParams.topMargin = dp(14);
        headerParams.bottomMargin = dp(2);
        card.addView(header, headerParams);

        for (String id : ids) {
            addSwitch(card, OverlayConfig.metricLabel(this, id),
                    config.metricEnabled(id), value -> config.setMetricEnabled(id, value));
        }
    }

    // ------------------------------------------------------------------
    // Data & extras
    // ------------------------------------------------------------------

    private void addData() {
        LinearLayout card = addCard(s("Data & extras", "البيانات والإضافات"));

        String[] refreshIds = new String[OverlayConfig.REFRESH_INTERVALS.length];
        for (int i = 0; i < OverlayConfig.REFRESH_INTERVALS.length; i++) {
            refreshIds[i] = String.valueOf(OverlayConfig.REFRESH_INTERVALS[i]);
        }
        card.addView(choiceBlock(s("Refresh interval", "معدل التحديث"),
                refreshIds, String.valueOf(config.refreshMs), refreshLabels(),
                value -> {
                    config.refreshMs = Integer.parseInt(value);
                    commitAndRebuild();
                }));

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(12);
        card.addView(choiceBlock(s("Temperature unit", "وحدة الحرارة"),
                OverlayConfig.TEMPERATURE_UNITS, config.temperatureUnit,
                new String[]{"°C", "°F"}, value -> {
                    config.temperatureUnit = value;
                    commitAndRebuild();
                }), params);

        addSwitch(card, s("Network rates in bits", "سرعات الشبكة بالبت"),
                config.bits, value -> config.bits = value);

        TextView note = text(s("Refresh 250 ms gives the smoothest graphs but uses more battery; 1 s is the default and matches the desktop panel.",
                "تحديث 250 مللي ثانية يعطي أنعم الرسوم لكنه يستهلك بطارية أكثر؛ ثانية واحدة هي الافتراضي وتطابق لوحة الكمبيوتر."),
                11, MUTED, false);
        LinearLayout.LayoutParams noteParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteParams.topMargin = dp(12);
        card.addView(note, noteParams);
    }

    private String[] refreshLabels() {
        return new String[]{"250 ms", "0.5 s", "1 s", "2 s"};
    }

    // ------------------------------------------------------------------
    // Reset
    // ------------------------------------------------------------------

    private void addReset() {
        TextView reset = pill(s("Reset appearance & readings", "إعادة ضبط المظهر والقراءات"),
                TEXT, 0xFF2A1620);
        reset.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(s("Reset the overlay?", "إعادة ضبط الطبقة؟"))
                .setMessage(s("Every colour, size, layout and reading switch returns to its default. The position is kept.",
                        "كل الألوان والأحجام والتخطيط ومفاتيح القراءات تعود إلى الافتراضي. الموضع يبقى كما هو."))
                .setNegativeButton(s("Cancel", "إلغاء"), null)
                .setPositiveButton(s("Reset", "إعادة ضبط"), (dialog, which) -> {
                    OverlayConfig.reset(this);
                    config = OverlayConfig.load(this);
                    PerfOverlay.reload(this);
                    refresh();
                })
                .show());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(dp(16), dp(10), dp(16), dp(8));
        content.addView(reset, params);

        TextView footer = text(s("CleanMeter Phone 1.5.0 — every value on this screen is applied in real time.",
                "كلين ميتر للهاتف 1.5.0 — كل قيمة في هذه الشاشة تُطبّق مباشرة."),
                10, MUTED, false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(dp(24), dp(4), dp(24), dp(10));
        content.addView(footer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    // ------------------------------------------------------------------
    // Controls
    // ------------------------------------------------------------------

    private View choiceBlock(String title, String[] options, String current,
                             String[] labels, ValueSetter setter) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.addView(text(title, 12, TEXT, true));

        HorizontalScrollView scroller = new HorizontalScrollView(this);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setClipToPadding(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        for (int i = 0; i < options.length; i++) {
            String id = options[i];
            boolean selected = id.equals(current);
            String label = labels != null && i < labels.length ? labels[i] : optionLabel(id);
            TextView chip = pill(label, selected ? TEXT : MUTED, selected ? CHIP_ON : CHIP);
            chip.setTypeface(selected ? Fonts.bold(this) : Fonts.regular(this));
            chip.setOnClickListener(v -> setter.set(id));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.setMarginEnd(dp(7));
            params.topMargin = dp(7);
            row.addView(chip, params);
        }
        scroller.addView(row);
        block.addView(scroller);
        return block;
    }

    private interface ValueSetter {
        void set(String value);
    }

    private void addSwitch(LinearLayout parent, String label, boolean value, BoolSetter setter) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(5), 0, dp(5));

        TextView name = text(label, 13, TEXT, false);
        row.addView(name, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch toggle = new Switch(this);
        toggle.setChecked(value);
        try {
            toggle.setThumbTintList(ColorStateList.valueOf(TEAL));
            toggle.setTrackTintList(ColorStateList.valueOf(0xFF2A3A54));
        } catch (Throwable ignored) {
            // Tints are cosmetic; the stock switch still works.
        }
        toggle.setOnCheckedChangeListener((button, checked) -> {
            setter.set(checked);
            commit();
        });
        row.addView(toggle, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        parent.addView(row);
    }

    private void addSlider(LinearLayout parent, String title, int min, int max, int value,
                           String suffix, IntSetter setter) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(0, dp(9), 0, 0);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = text(title, 12, TEXT, true);
        header.addView(name, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView readout = text(format(value, suffix), 12, MUTED, false);
        header.addView(readout);
        block.addView(header);

        SeekBar bar = new SeekBar(this);
        bar.setMax(Math.max(1, max - min));
        bar.setProgress(Math.max(0, Math.min(max - min, value - min)));
        try {
            bar.setProgressTintList(ColorStateList.valueOf(TEAL));
            bar.setThumbTintList(ColorStateList.valueOf(TEAL));
            bar.setProgressBackgroundTintList(ColorStateList.valueOf(TRACK));
        } catch (Throwable ignored) {
        }
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int actual = min + progress;
                readout.setText(format(actual, suffix));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                setter.set(min + seekBar.getProgress());
                commit();
            }
        });
        block.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(34)));
        parent.addView(block);
    }

    private String format(int value, String suffix) {
        if ("x".equals(suffix)) {
            return String.format(Locale.US, "%.2f×", value / 100f);
        }
        return value + suffix;
    }

    private String optionLabel(String id) {
        switch (id == null ? "" : id) {
            case "gradient": return s("Gradient", "تدرّج");
            case "solid": return s("Solid", "لون واحد");
            case "glass": return s("Glass", "زجاجي");
            case "none": return s("None", "بلا");
            case "per_metric": return s("Per metric", "لكل قراءة");
            case "uniform": return s("Uniform", "موحّد");
            case "threshold": return s("Threshold", "حسب الحدود");
            case "strip": return s("Strip", "صفوف");
            case "cards": return s("Cards", "بطاقات");
            case "grid": return s("Grid", "شبكة");
            case "minimal": return s("Minimal", "مصغّر");
            case "compact": return s("Compact", "مضغوط");
            case "normal": return s("Normal", "عادي");
            case "comfortable": return s("Comfortable", "واسع");
            case "medium": return s("Medium", "متوسط");
            case "bold": return s("Bold", "عريض");
            case "top": return s("Top", "أعلى");
            case "inline": return s("Inline", "بجانب القيمة");
            case "circular": return s("Ring", "حلقة");
            case "bar": return s("Bar", "شريط");
            case "line": return s("Line", "خط");
            case "area": return s("Area", "مساحة");
            case "bars": return s("Bars", "أعمدة");
            case "start": return s("Start", "البداية");
            case "center": return s("Center", "الوسط");
            case "end": return s("End", "النهاية");
            case "default": return s("Default", "الافتراضي");
            case "alphabetical": return s("Alphabetical", "أبجدي");
            case "reverse": return s("Reverse", "معكوس");
            case "auto": return s("Auto", "تلقائي");
            case "vertical": return s("Vertical", "عمودي");
            case "horizontal": return s("Horizontal", "أفقي");
            case "diagonal": return s("Diagonal", "قطري");
            case "c": return "°C";
            case "f": return "°F";
            default: return id;
        }
    }

    // ------------------------------------------------------------------
    // Small building blocks
    // ------------------------------------------------------------------

    private LinearLayout addCard(String title) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable background = new GradientDrawable();
        background.setColor(CARD);
        background.setCornerRadius(dp(18));
        background.setStroke(dp(1), BORDER);
        card.setBackground(background);
        card.setPadding(dp(16), dp(14), dp(16), dp(12));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        View dot = new View(this);
        GradientDrawable dotBackground = new GradientDrawable();
        dotBackground.setShape(GradientDrawable.OVAL);
        dotBackground.setColor(TEAL);
        dot.setBackground(dotBackground);
        titleRow.addView(dot, new LinearLayout.LayoutParams(dp(8), dp(8)));

        TextView heading = text(title, 12, TEAL, true);
        heading.setLetterSpacing(arabic ? 0.01f : 0.09f);
        LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        headingParams.setMarginStart(dp(9));
        titleRow.addView(heading, headingParams);

        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.bottomMargin = dp(4);
        card.addView(titleRow, titleParams);

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.setMargins(dp(16), 0, dp(16), dp(12));
        content.addView(card, cardParams);
        return card;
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
        TextView view = text(value, 12, color, false);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(background);
        shape.setCornerRadius(dp(20));
        shape.setStroke(dp(1), BORDER);
        view.setBackground(shape);
        view.setPadding(dp(12), dp(6), dp(12), dp(6));
        view.setGravity(Gravity.CENTER);
        return view;
    }

    private String s(String english, String arabicText) {
        return arabic ? arabicText : english;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
