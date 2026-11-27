package app.cleanmeter.target.desktop.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cleanmeter.core.os.PreferencesRepository
import java.util.Locale

/**
 * Runtime localization for the desktop UI.
 *
 * English strings are used as stable keys, so a missing translation always
 * falls back to English instead of showing an empty label. The language is
 * persisted per Windows user (not machine-wide) and can be switched without
 * restarting the application.
 */
enum class AppLanguage(val code: String, val nativeName: String) {
    English("en", "English"),
    Arabic("ar", "العربية");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: English
    }
}

object Localization {

    private const val LANGUAGE_PREFERENCE_KEY = "APP_LANGUAGE"

    var language: AppLanguage by mutableStateOf(initialLanguage())
        private set

    /**
     * Uses the saved choice when there is one. On a first run, follow the
     * Windows display language so an Arabic system opens in Arabic without
     * requiring the user to hunt through the settings tab.
     */
    private fun initialLanguage(): AppLanguage {
        val saved = PreferencesRepository.getPreferenceString(LANGUAGE_PREFERENCE_KEY)
        if (!saved.isNullOrBlank()) return AppLanguage.fromCode(saved)
        return if (Locale.getDefault().language.equals("ar", ignoreCase = true)) {
            AppLanguage.Arabic
        } else {
            AppLanguage.English
        }
    }

    val isRtl: Boolean get() = language == AppLanguage.Arabic

    fun selectLanguage(value: AppLanguage) {
        language = value
        PreferencesRepository.setPreference(LANGUAGE_PREFERENCE_KEY, value.code)
    }

    fun translate(english: String): String =
        if (language == AppLanguage.Arabic) ArabicStrings[english] ?: english else english

    private val ArabicStrings = mapOf(
        // Shell / tray
        "Quit" to "خروج",
        "Open settings" to "فتح الإعدادات",
        "Clean Meter" to "Clean Meter",
        "Minimize window" to "تصغير النافذة",
        "Maximize window" to "تكبير النافذة",
        "Restore window" to "استعادة حجم النافذة",
        "Closing will minimize to the Tray" to "الإغلاق سيصغّر التطبيق إلى شريط النظام",
        "Close window to tray" to "إغلاق النافذة إلى شريط النظام",
        "Close" to "إغلاق",
        "Monitoring component not found" to "مكوّن المراقبة غير موجود",
        "Reinstall CleanMeter Fork to restore hardware monitoring." to "أعد تثبيت CleanMeter Fork لاستعادة مراقبة العتاد.",
        "Hot key for showing/hiding the overlay" to "اختصار إظهار/إخفاء الطبقة",

        // Tabs
        "Stats" to "الإحصائيات",
        "Style" to "المظهر",
        "Settings" to "الإعدادات",
        "Navigation" to "التنقل",
        "Live sensors and real-time readings" to "المستشعرات والقراءات المباشرة",
        "Position, opacity and graph style" to "الموضع والشفافية ونمط الرسم",
        "Themes, colors, layout and typography" to "السمات والألوان والتخطيط والخطوط",
        "Startup, language and appearance" to "التشغيل واللغة والمظهر",
        "Setup, FAQ and known limits" to "التهيئة والأسئلة الشائعة والحدود",
        "Monitoring active" to "المراقبة تعمل",
        "Monitoring offline" to "المراقبة متوقفة",

        // Admin consent
        "Administrative Privileges" to "صلاحيات المسؤول",
        "Thank you for choosing CleanMeter!\n\n" +
            "To function properly, CleanMeter requires administrative permissions and access to your local network. " +
            "This is necessary for our processes to communicate with each other using sockets, for the CPU temperature " +
            "and power sensors, and for the overlay to stay above games and other apps.\n\n" +
            "Windows will show one UAC prompt. If you’re okay with this, please grant the permissions below." to
            "شكرًا لاختيارك CleanMeter!\n\n" +
            "لكي يعمل التطبيق بشكل صحيح، يحتاج إلى صلاحيات المسؤول والوصول إلى الشبكة المحلية، " +
            "لأن مكوّناته تتواصل فيما بينها عبر مقابس محلية آمنة، وليقرأ حرارة المعالج واستهلاكه، " +
            "ولتبقى الطبقة العائمة فوق الألعاب وبقية التطبيقات.\n\n" +
            "سيظهر مربّع موافقة ويندوز (UAC) مرة واحدة. إذا كنت موافقًا، فامنح الأذونات أدناه.",
        "Close app" to "إغلاق التطبيق",
        "Allow" to "السماح",

        // App settings
        "GENERAL" to "عام",
        "Clear app preferences" to "مسح تفضيلات التطبيق",
        "APPEARANCE" to "المظهر",
        "Light" to "فاتح",
        "Dark" to "داكن",
        "Language" to "اللغة",
        "Temperature unit" to "وحدة الحرارة",
        "Celsius (°C)" to "مئوية (°C)",
        "Fahrenheit (°F)" to "فهرنهايت (°F)",
        "RECORDING" to "التسجيل",
        "Polling Rate:" to "معدل التحديث:",
        "The interval in milliseconds the app will update data. Be mindful, this can impact performance!" to
            "الفاصل الزمني بالمللي ثانية بين تحديثات البيانات. قد يؤثر تقليله على الأداء.",
        "Start with Windows" to "بدء التشغيل مع Windows",
        "Start Minimized" to "بدء التشغيل مصغّرًا",
        "Dark Theme" to "السمة الداكنة",

        // Help
        "HOW TO SETUP" to "طريقة الإعداد",
        "Run it" to "شغّل التطبيق",
        "Setup the sensors" to "اضبط المستشعرات",
        "Enjoy" to "استمتع",
        "CURRENT LIMITATIONS" to "القيود الحالية",
        "Doesn't work with exclusive fullscreen" to "لا يعمل مع وضع ملء الشاشة الحصري",
        "FREQUENTLY ASKED QUESTIONS" to "الأسئلة الشائعة",
        "The sensors look wrong" to "المستشعرات تعرض قيمًا خاطئة",
        "Try setting up each sensor via the Stats tab" to "جرّب ضبط كل مستشعر من تبويب الإحصائيات",
        "Sensors show 0 or are missing" to "المستشعرات تعرض صفرًا أو مفقودة",
        "Install the " to "ثبّت ",
        " driver, then run CleanMeter as administrator. CPU temperature and power need it on most systems." to
            " ثم شغّل CleanMeter كمسؤول. تحتاج حرارة المعالج واستهلاكه إلى ذلك في معظم الأنظمة.",
        "Neither sensors dropdown or the overlay are showing up" to "لا تظهر قائمة المستشعرات ولا الطبقة الشفافة",
        "You need to have " to "يلزم تثبيت ",
        ".NET Core Framework" to ".NET Core Framework",
        " installed" to " أولًا",
        "Having problems like crashes or still nothing showing up?" to "هل تواجه أعطالًا أو لا يظهر شيء بعد؟",
        "Launch the app with " to "شغّل التطبيق بالخيار ",
        "--verbose (eg: cleanmeterfork.exe --verbose)" to "--verbose (مثال: cleanmeterfork.exe --verbose)",
        " params and ping us on our " to " وأخبرنا عبر ",
        "Discord Server" to "سيرفر ديسكورد",
        " or " to " أو ",
        "GitHub Issues" to "مشكلات GitHub",
        "Still has questions?" to "ما زالت لديك أسئلة؟",
        "Join our " to "انضم إلى ",
        "HOTKEYS" to "الاختصارات",
        "Toggle the overlay" to "إظهار/إخفاء الطبقة",
        "Toggle data recording" to "بدء/إيقاف تسجيل البيانات",
        "Application Logs" to "سجلات التطبيق",
        "Save logs to text" to "حفظ السجلات في ملف نصي",

        // Footer
        "Built by " to "بُني بواسطة ",
        " & designed by " to " وتصميم ",
        "Check the latest build" to "تحقق من أحدث إصدار",
        "Like the work? Support us!" to "أعجبك العمل؟ ادعمنا!",
        "Join the discord server!" to "انضم إلى سيرفر ديسكورد!",

        // Section headings
        "FPS" to "الإطارات",
        "CPU" to "المعالج",
        "GPU" to "الرسوميات",
        "RAM" to "الذاكرة",
        "VRAM" to "ذاكرة الرسوميات",
        "NET" to "الشبكة",

        // Stats tab
        "May your frames be high, and temps be low." to "لتكن إطاراتك عالية وحرارتك منخفضة.",
        "Frame count" to "عدد الإطارات",
        "Frame time graph" to "رسم زمن الإطار",
        "CPU temperature" to "حرارة المعالج",
        "CPU usage" to "استخدام المعالج",
        "CPU consumption" to "استهلاك المعالج",
        "GPU temperature" to "حرارة كرت الشاشة",
        "GPU usage" to "استخدام كرت الشاشة",
        "VRAM usage" to "استخدام ذاكرة الفيديو",
        "Total VRAM used" to "إجمالي ذاكرة الفيديو المستخدمة",
        "GPU consumption" to "استهلاك كرت الشاشة",
        "RAM usage" to "استخدام الذاكرة",
        "Receive speed" to "سرعة الاستقبال",
        "Send speed" to "سرعة الإرسال",
        "Network graph" to "رسم الشبكة",
        "NETWORK" to "الشبكة",
        "Sensor:" to "المستشعر:",
        "Monitored app:" to "التطبيق المراقب:",
        "Apps are auto updated every 10 seconds." to "تُحدَّث قائمة التطبيقات تلقائيًا كل 10 ثوانٍ.",
        "Choose a sensor" to "اختر مستشعرًا",
        "Low" to "منخفض",
        "Medium" to "متوسط",
        "High" to "مرتفع",
        "Colors are visible only when the graph is enabled in the style settings" to
            "تظهر الألوان فقط عند تفعيل الرسم البياني من إعدادات المظهر",

        // Style tab
        "GRAPH" to "الرسم البياني",
        "Ring graph" to "رسم دائري",
        "Bar graph" to "رسم شريطي",
        "OPACITY" to "الشفافية",
        "ORIENTATION" to "الاتجاه",
        "Horizontal" to "أفقي",
        "Vertical" to "عمودي",
        "POSITION" to "الموضع",
        "Top left" to "أعلى اليسار",
        "Top middle" to "أعلى الوسط",
        "Top right" to "أعلى اليمين",
        "Bottom left" to "أسفل اليسار",
        "Bottom middle" to "أسفل الوسط",
        "Bottom right" to "أسفل اليمين",
        "Use custom position" to "استخدام موضع مخصص",
        "Unlock to move around the overlay, lock it again to fix it's position." to
            "افتح القفل لتحريك الطبقة، ثم أغلقه لتثبيت موضعها.",
        "Locked" to "مقفل",
        "Unlocked" to "مفتوح",
        "MONITOR" to "الشاشة",

        // Customize tab
        "Customize" to "تخصيص",
        "Help" to "المساعدة",
        "THEMES" to "السمات",
        "COLORS" to "الألوان",
        "BACKGROUND & FRAME" to "الخلفية والإطار",
        "LAYOUT & SIZE" to "التخطيط والحجم",
        "TYPOGRAPHY" to "الخطوط",
        "ELEMENTS" to "العناصر",
        "PROGRESS & GRAPHS" to "المؤشرات والرسوم",
        "Midnight" to "منتصف الليل",
        "Neon" to "نيون",
        "Ember" to "جمر",
        "Forest" to "غابة",
        "Cyberpunk" to "سايبربانك",
        "Amber" to "كهرماني",
        "Mono" to "رمادي",
        "Daylight" to "نهاري",
        "Rose" to "وردي",
        "Ocean" to "محيطي",
        "Matrix" to "ماتريكس",
        "Frost" to "صقيعي",
        "Vapor" to "ضبابي",
        "Accent mode" to "نمط اللون المميز",
        "Per metric" to "لكل مؤشر",
        "Uniform" to "موحّد",
        "Threshold" to "حسب القيمة",
        "Accent" to "اللون المميز",
        "Background" to "الخلفية",
        "Background shade" to "درجة الخلفية",
        "Text" to "النص",
        "Labels" to "العناوين",
        "Units" to "الوحدات",
        "Good" to "جيد",
        "Warning" to "تحذير",
        "Critical" to "حرج",
        "Border" to "الإطار",
        "FPS color" to "لون الإطارات",
        "CPU color" to "لون المعالج",
        "GPU color" to "لون الرسوميات",
        "RAM color" to "لون الذاكرة",
        "Network color" to "لون الشبكة",
        "Tile fill" to "تعبئة البطاقة",
        "Background style" to "نمط الخلفية",
        "Solid" to "صلب",
        "Gradient" to "متدرج",
        "Glass" to "زجاجي",
        "None" to "بلا",
        "Corner radius" to "استدارة الزوايا",
        "Border width" to "سماكة الإطار",
        "Show tile background" to "إظهار خلفية البطاقة",
        "Show border" to "إظهار الإطار",
        "Show dividers" to "إظهار الفواصل",
        "Show shadow" to "إظهار الظل",
        "Layout" to "التخطيط",
        "Strip" to "شريط",
        "Cards" to "بطاقات",
        "Grid" to "شبكة",
        "Minimal" to "مبسّط",
        "Density" to "الكثافة",
        "Compact" to "مضغوط",
        "Normal" to "عادي",
        "Comfortable" to "مريح",
        "Scale" to "المقياس",
        "Tile spacing" to "تباعد البطاقات",
        "Overlay padding" to "هامش الطبقة",
        "Min tile width" to "أدنى عرض للبطاقة",
        "Value size" to "حجم القيمة",
        "Label size" to "حجم العنوان",
        "Unit size" to "حجم الوحدة",
        "Value weight" to "سماكة القيمة",
        "Medium" to "متوسط",
        "Bold" to "عريض",
        "Label position" to "موضع العنوان",
        "Top" to "أعلى",
        "Inline" to "بجانب القيمة",
        "Monospace numbers" to "أرقام ثابتة العرض",
        "Uppercase labels" to "عناوين بأحرف كبيرة",
        "Decimals" to "الكسور العشرية",
        "FPS decimals" to "كسور الإطارات",
        "Show icons" to "إظهار الأيقونات",
        "Show labels" to "إظهار العناوين",
        "Show units" to "إظهار الوحدات",
        "Show header" to "إظهار الترويسة",
        "Show clock" to "إظهار الساعة",
        "Show session time" to "إظهار مدة الجلسة",
        "Show used / total" to "إظهار المستخدم / الإجمالي",
        "Show progress" to "إظهار المؤشر",
        "Value glow" to "توهج القيمة",
        "Progress style" to "نمط المؤشر",
        "Ring" to "حلقة",
        "Bar" to "شريط",
        "Progress size" to "حجم المؤشر",
        "Progress thickness" to "سماكة المؤشر",
        "Graph style" to "نمط الرسم",
        "Line" to "خط",
        "Area" to "مساحة",
        "Bars" to "أعمدة",
        "Graph width" to "عرض الرسم",
        "Graph height" to "ارتفاع الرسم",
        "Reset appearance" to "إعادة ضبط المظهر",

        // New overlay metric labels
        "Frame time" to "زمن الإطار",
        "CPU temp" to "حرارة المعالج",
        "CPU load" to "حمل المعالج",
        "CPU power" to "طاقة المعالج",
        "GPU temp" to "حرارة الرسوميات",
        "GPU load" to "حمل الرسوميات",
        "GPU power" to "طاقة الرسوميات",
        "Download" to "تنزيل",
        "Upload" to "رفع",

        // 1.3.0: shapes, network accuracy and capture fallback
        "SHAPES & MERGE" to "الأشكال والدمج",
        "Tile shape" to "شكل البطاقة",
        "Rounded" to "مستديرة",
        "Pill" to "حبّة",
        "Square" to "مربعة",
        "Cut corner" to "زاوية مقطوعة",
        "Circle" to "دائرية",
        "Mixed (merge)" to "مختلطة (دمج)",
        "Merge (cycle) shapes per tile" to "تناوب الأشكال بين البطاقات",
        "Mini mode (compact bar)" to "الوضع المصغّر (شريط مدمج)",
        "Tile opacity" to "شفافية البطاقة",
        "NETWORK (ACCURACY)" to "الشبكة (الدقة)",
        "Auto-select highest-throughput interface" to "اختيار المنفذ الأعلى تلقائيًا",
        "Smoothing" to "التنعيم",
        "Show monitor refresh rate when FPS unavailable" to "عرض معدل تحديث الشاشة عند غياب الإطارات",
        "VIDEO & DESKTOP CAPTURE" to "التقاط الفيديو وسطح المكتب",
        "To measure video or desktop frames, pick chrome.exe, msedge.exe or dwm.exe from Monitored app in the Stats tab." to
            "لقياس إطارات الفيديو أو سطح المكتب، اختر chrome.exe أو msedge.exe أو dwm.exe من «التطبيق المراقب» في تبويب الإحصائيات.",

        // 1.4.0: alerts, extra readings and graph controls
        "ALERTS & BEHAVIOR" to "التنبيهات والسلوك",
        "Auto-hide overlay when idle" to "إخفاء الطبقة تلقائيًا عند الخمول",
        "Sound alerts" to "تنبيهات صوتية",
        "Highlight readings over limits" to "تلوين القراءات التي تتجاوز الحدود",
        "Low FPS badge in header" to "شارة انخفاض الإطارات في الترويسة",
        "FPS alert limit" to "حد تنبيه الإطارات",
        "Temperature alert limit" to "حد تنبيه الحرارة",
        "Average FPS and 1% low" to "متوسط الإطارات وأقل 1%",
        "Frame time beside FPS" to "زمن الإطار بجانب الإطارات",
        "CPU clock reading" to "قراءة تردد المعالج",
        "GPU/CPU fan reading" to "قراءة سرعة المروحة",
        "Network speed in bits" to "سرعة الشبكة بالبت",
        "Show transferred totals" to "إظهار إجمالي المنقول",
        "Metric order" to "ترتيب المؤشرات",
        "Default" to "افتراضي",
        "Alphabetical" to "أبجدي",
        "Reversed" to "معكوس",
        "Hide unavailable readings" to "إخفاء القراءات غير المتاحة",
        "Label alignment" to "محاذاة العناوين",
        "Value alignment" to "محاذاة القيم",
        "Start" to "البداية",
        "Center" to "الوسط",
        "End" to "النهاية",
        "Header title" to "عنوان الترويسة",
        "24-hour clock" to "ساعة 24 ساعة",
        "Show date" to "إظهار التاريخ",
        "Graph smoothing" to "تنعيم الرسم",
        "Zero baseline in graphs" to "بدء الرسم من الصفر",
        "Auto-scale graphs" to "تحجيم الرسم تلقائيًا",
        "Fan" to "المروحة",
        "CPU clock" to "تردد المعالج",
        "Total" to "الإجمالي",
    )
}

/** Composable accessor: reading the state makes the UI recompose on language change. */
@Composable
fun tr(english: String): String {
    Localization.language
    return Localization.translate(english)
}

/** Non-composable accessor for tray menus and notifications. */
fun trStatic(english: String): String = Localization.translate(english)

enum class TemperatureUnit(val symbol: String) {
    Celsius("°C"),
    Fahrenheit("°F");

    fun convertFromCelsius(value: Float): Float = when (this) {
        Celsius -> value
        Fahrenheit -> value * 9f / 5f + 32f
    }

    companion object {
        fun fromName(name: String?): TemperatureUnit =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: Celsius
    }
}

object TemperaturePreferences {

    private const val TEMPERATURE_PREFERENCE_KEY = "TEMPERATURE_UNIT"

    var unit: TemperatureUnit by mutableStateOf(
        TemperatureUnit.fromName(PreferencesRepository.getPreferenceString(TEMPERATURE_PREFERENCE_KEY))
    )
        private set

    fun selectUnit(value: TemperatureUnit) {
        unit = value
        PreferencesRepository.setPreference(TEMPERATURE_PREFERENCE_KEY, value.name)
    }

    fun format(celsius: Float, decimals: Int = 0): String =
        String.format(Locale.US, "%.${decimals}f", unit.convertFromCelsius(celsius))
}

@Composable
fun temperatureSymbol(): String {
    TemperaturePreferences.unit
    return TemperaturePreferences.unit.symbol
}
