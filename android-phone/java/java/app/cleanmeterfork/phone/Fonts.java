package app.cleanmeterfork.phone;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;

import java.util.HashMap;
import java.util.Map;

/**
 * The bundled fonts (SIL Open Font License, see assets/fonts/OFL.txt).
 *
 * Every family ships inside the APK, so the app looks the same on every phone
 * instead of borrowing whatever the vendor replaced Roboto with: Noto Sans
 * Arabic, Noto Naskh, Noto Kufi, Amiri and Cairo for the Arabic text, Noto Sans
 * for Latin, and Noto Sans Mono so live digits keep a fixed width and stop
 * jittering while the numbers change.
 *
 * On Android 10+ each screen font is a real fallback chain — Latin first, the
 * chosen Arabic family for Arabic letters, the bundled colour emoji font last —
 * so a glyph the primary font lacks is still drawn instead of a cardboard box.
 *
 * Loading is lazy and every step is guarded: if a phone cannot parse one of the
 * files the app silently falls back to the platform default instead of failing.
 */
final class Fonts {

    static final String PREF_FAMILY = "font";
    static final String DEFAULT_FAMILY = "sans";

    static final String[][] FAMILIES = {
            {"sans", "Noto Sans Arabic", "نوتو سانس"},
            {"naskh", "Noto Naskh", "نسخ"},
            {"kufi", "Noto Kufi", "كوفي"},
            {"amiri", "Amiri", "أميري"},
            {"cairo", "Cairo", "القاهرة"},
    };

    private static final String EMOJI = "fonts/NotoColorEmoji-Regular.ttf";
    private static final String LATIN = "fonts/NotoSans-Variable.ttf";
    private static final String MONO = "fonts/NotoSansMono-Regular.ttf";
    private static final String MONO_BOLD = "fonts/NotoSansMono-Bold.ttf";

    private static final Map<String, Typeface> cache = new HashMap<>();
    private static Typeface monospace;
    private static Typeface monospaceBold;

    private Fonts() {
    }

    static String family(Context context) {
        return context.getSharedPreferences(PerfOverlay.PREFS, Context.MODE_PRIVATE)
                .getString(PREF_FAMILY, DEFAULT_FAMILY);
    }

    static Typeface regular(Context context) {
        return forFamily(context, family(context));
    }

    static Typeface bold(Context context) {
        return Typeface.create(regular(context), Typeface.BOLD);
    }

    /** Latin + the chosen Arabic family + emoji, cached per family. */
    static Typeface forFamily(Context context, String family) {
        String key = "ui:" + family;
        Typeface cached = cache.get(key);
        if (cached == null) {
            cached = loadUi(context, family);
            cache.put(key, cached);
        }
        return cached;
    }

    /** The family on its own, without the fallbacks — used by the picker chips. */
    static Typeface preview(Context context, String family) {
        String key = "raw:" + family;
        Typeface cached = cache.get(key);
        if (cached == null) {
            cached = load(context, assetFor(family));
            cache.put(key, cached);
        }
        return cached;
    }

    static Typeface boldForFamily(Context context, String family) {
        return Typeface.create(forFamily(context, family), Typeface.BOLD);
    }

    static Typeface mono(Context context) {
        if (monospace == null) {
            monospace = load(context, MONO);
        }
        return monospace;
    }

    static Typeface monoBold(Context context) {
        if (monospaceBold == null) {
            monospaceBold = load(context, MONO_BOLD);
        }
        return monospaceBold;
    }

    private static String assetFor(String family) {
        switch (family == null ? "" : family) {
            case "naskh":
                return "fonts/NotoNaskhArabic-Variable.ttf";
            case "kufi":
                return "fonts/NotoKufiArabic-Variable.ttf";
            case "amiri":
                return "fonts/Amiri-Regular.ttf";
            case "cairo":
                return "fonts/Cairo-Variable.ttf";
            default:
                return "fonts/NotoSansArabic-Variable.ttf";
        }
    }

    private static Typeface loadUi(Context context, String family) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Typeface chained = chain(context, assetFor(family));
            if (chained != null) {
                return chained;
            }
        }
        return load(context, assetFor(family));
    }

    private static Typeface load(Context context, String asset) {
        try {
            return Typeface.createFromAsset(context.getAssets(), asset);
        } catch (Throwable ignored) {
            return Typeface.DEFAULT;
        }
    }

    /**
     * Noto Sans carries the Latin text (so its sizes stay close to what Android
     * normally draws), the chosen Arabic family is the fallback for Arabic
     * letters, and the colour emoji font is the last resort for symbols.
     */
    private static Typeface chain(Context context, String arabicAsset) {
        try {
            android.graphics.fonts.Font latin =
                    new android.graphics.fonts.Font.Builder(context.getAssets(), LATIN).build();
            android.graphics.fonts.FontFamily latinFamily =
                    new android.graphics.fonts.FontFamily.Builder(latin).build();

            android.graphics.fonts.Font arabic =
                    new android.graphics.fonts.Font.Builder(context.getAssets(), arabicAsset).build();
            android.graphics.fonts.FontFamily arabicFamily =
                    new android.graphics.fonts.FontFamily.Builder(arabic).build();

            android.graphics.fonts.Font emoji =
                    new android.graphics.fonts.Font.Builder(context.getAssets(), EMOJI).build();
            android.graphics.fonts.FontFamily emojiFamily =
                    new android.graphics.fonts.FontFamily.Builder(emoji).build();

            return new Typeface.CustomFallbackBuilder(latinFamily)
                    .addCustomFallback(arabicFamily)
                    .addCustomFallback(emojiFamily)
                    .build();
        } catch (Throwable ignored) {
            return null;
        }
    }
}
