# CleanMeter Mod

نسخة معدّلة (Fork) من **CleanMeter 1.1.0** تعمل دون اتصال، بواجهة عربية/إنجليزية كاملة، وطبقة عائمة لمراقبة الأداء، وتطبيق أندرويد مستقل لمراقبة عتاد الهاتف.

- **التحميل:** كل الإصدارات في صفحة [Releases](../../releases).
- **الترخيص:** GPL-3.0، راجع [LICENSE](LICENSE).
- **دون تليمتري أو إعلانات أو تحديث تلقائي**، والتطبيق لا يتصل بالشبكة.
- **مفتاح توقيع APK غير مضمّن في المستودع** ولا يُرفع مع المصدر.

## الإصدارات المتاحة

| الإصدار | ويندوز | أندرويد | المصدر |
|---|---|---|---|
| **1.2.3** | Setup + Portable | APK | مرفقان |
| **1.2.2** | Setup + Portable | APK | مرفقان |
| **1.2.1** | — | — | مرفق فقط |

لا تتوفر ملفات بناء للإصدار 1.2.0. كل ملفات البناء تُرفع كأصول في صفحة Releases، لا داخل شجرة Git، حتى يبقى المستودع خفيفًا.

## ما الجديد في 1.2.3

إصلاح تكبير نافذة الإعدادات على ويندوز:

- زر **تكبير/استعادة** في شريط العنوان، ونقر مزدوج على الشريط.
- إزالة كود كان يفرض عرض `650dp` بعد كل تغيير حجم.
- تكبير يدوي إلى **مساحة عمل الشاشة** مع استثناء شريط المهام، وحفظ/استعادة الحدود السابقة، لأن ويندوز يرفض `SW_MAXIMIZE` على نافذة بلا إطار (`WS_POPUP`).
- عرض رقم الإصدار الحقيقي في الشريط الجانبي بدل `1.1.0` الثابت.

التفاصيل الكاملة في [FORK-CHANGES.md](FORK-CHANGES.md) و[README-AR.md](README-AR.md).

> **حالة الاختبار:** بُني الإصدار دون أخطاء، لكن اختبار زر التكبير بصريًا لم يُجرَ بعد على نسخة 1.2.3. خطوات الاختبار المتبقي مذكورة في `FORK-CHANGES.md`.

## بنية المستودع

```
.
├── core/ target/ HardwareMonitor/ presentmon/   # تطبيق ويندوز (Kotlin + Compose Desktop + .NET)
├── android-phone/                                # تطبيق أندرويد المستقل
├── gradle/ gradlew gradlew.bat                   # Gradle Wrapper
├── README-AR.md                                  # دليل الاستخدام الكامل بالعربية
├── FORK-CHANGES.md                               # كل التغييرات مقارنة بالأصل
├── THIRD-PARTY-NOTICES.md                        # تراخيص المكوّنات الخارجية
└── README-UPSTREAM.md                            # README المشروع الأصلي
```

## البناء

### ويندوز

المتطلبات: Windows 10/11 x64، JDK 17، .NET 8 SDK.

```powershell
.\gradlew.bat :target:desktop:createDistributable
.\gradlew.bat :target:desktop:packageExe
```

الناتج:

- `target/desktop/build/compose/binaries/main/app/cleanmeterfork/`
- `target/desktop/build/compose/binaries/main/exe/cleanmeterfork-1.2.3.exe`

### أندرويد

المتطلبات: Android SDK build-tools 35.0.0، `platforms/android-35`، JDK 17، Python 3.

```powershell
cd android-phone
powershell -ExecutionPolicy Bypass -File .\build-apk.ps1
```

> سكربت البناء ينشئ مفتاح توقيع محليًا عند أول تشغيل. **لا ترفع** `android-phone/signing/` أو أي ملف `.jks`، وغيّر كلمة المرور الافتراضية قبل توزيع نسخة موقّعة.

## الترخيص والإسناد

هذا المشروع مشتق من [CleanMeter](https://github.com/Danil0v3s/CleanMeter) الإصدار 1.1.0 (الالتزام `9c4b5e3`)، وهو مرخّص تحت GPL-3.0. التعديلات في هذا المستودع متاحة تحت الرخصة نفسها. راجع [LICENSE](LICENSE) و[THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).

---

## English

A community fork of **CleanMeter 1.1.0** with full Arabic/English UI, an offline floating performance overlay, and a standalone Android hardware-monitor app.

- Downloads: see the [Releases](../../releases) page.
- License: **GPL-3.0** (see [LICENSE](LICENSE)).
- No telemetry, no ads, no auto-updater, no network access from the app.
- The Android signing key is **not** part of this repository.

Version 1.2.3 fixes the Windows settings window: a maximize/restore button and title-bar double-click, removal of the hard-coded 650dp width, and borderless-window maximize to the monitor work area because Windows rejects `SW_MAXIMIZE` on an undecorated `WS_POPUP` window. The on-screen click test for 1.2.3 is still pending; see [FORK-CHANGES.md](FORK-CHANGES.md).
