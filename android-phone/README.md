# CleanMeter Phone 1.5.0

Standalone Android hardware monitor. No Gradle and no AndroidX; the only
bundled runtime library is the optional Shizuku API (MIT).

## Features

- Battery: level, status, temperature, voltage, current, power, health, plug,
  technology.
- CPU: model, live usage, cores, average/max frequency, governor, SoC
  temperature, ABI.
- Memory: used, available, total, usage, low-memory flag.
- Storage: internal and external used/free/usage.
- Network: connection type, link speeds, IPv4, total RX/TX, live rates,
  metered flag.
- Device: manufacturer, model, Android/API, security patch, uptime, screen,
  density, refresh rate, thermal status, app version.
- Arabic (RTL) and English (LTR) with an in-app toggle; choice is persisted.
- Updates once per second and stops when the activity is paused.

### Floating overlay

`PerfOverlay` is a foreground service that draws an always-on-top panel with
`SYSTEM_ALERT_WINDOW`: CPU load, FPS, clock, screen refresh rate, RAM, battery
temperature and network speed. It is draggable, closes with the ✕ button, and
survives leaving the app. Changes made in the Customize screen rebuild the
running panel in place through `ACTION_RELOAD` without stopping the service.

### Overlay customization

`OverlayConfig` mirrors the desktop `OverlayAppearance`/`OverlaySettings` and
adds touch-friendly extras. `OverlayCustomizeActivity` exposes:

- 8 themes, 16 colour slots (24 swatches each), 3 accent modes;
- 4 background styles, 3 gradient directions, corner radius, border width,
  panel opacity 30–100 %, and card/border/divider/shadow switches;
- 4 layouts, 3 densities, 3 orientations, scale, panel width, spacing and
  padding, plus a position lock;
- value/label/unit sizes, decimals, independent FPS decimals, value weight,
  label position, monospace numbers, uppercase labels and a custom title;
- 12 element switches (icons, labels, units, header, accent bar, clock, session,
  used/total, progress, value glow, close button, source line);
- 3 progress styles with size/thickness and 4 graph styles with width/height;
- 33 reading switches (11 on by default);
- refresh interval 250/500/1000/2000 ms, °C/°F and bit/s rates.

Every change is persisted immediately. Reset restores the default appearance
and readings but deliberately keeps the panel position, as the confirmation
dialog promises. The panel icon is generated from the desktop logo with
`tools/make-icon.ps1`.

### Optional Shizuku bridge

`ShizukuShell.java` talks to [Shizuku](https://github.com/RikkaApps/Shizuku-API)
when the user installed it and granted the app's request:

- system CPU load from `/proc/stat` deltas;
- real frame rate of the foreground app from
  `dumpsys SurfaceFlinger --latency <layer>`, preferring the app's
  `SurfaceView`/`VRI` layer and otherwise its newest activity window.

Every command runs on a worker thread with a 5 s timeout and the remote
process is destroyed afterwards, so a dead Shizuku server can never freeze the
panel. Without Shizuku both rows show `—`; the app never invents a number.
`0` FPS means the measured app truly presented no frame in the last 1.2 s.

## Permissions

- `android.permission.ACCESS_NETWORK_STATE` — network type and link speed.
- `android.permission.SYSTEM_ALERT_WINDOW` — the floating panel.
- `android.permission.FOREGROUND_SERVICE` (+ `_SPECIAL_USE`) and
  `POST_NOTIFICATIONS` — keep the panel alive with an ongoing notification.
- `moe.shizuku.manager.permission.API_V23` — optional Shizuku readings.

The app has **no INTERNET permission**, no location, no storage, no
phone-state access, no ads and no telemetry.

## Build

Requirements:

- Android SDK build-tools **35.0.0**
- `platforms/android-35/android.jar`
- JDK **17**
- Python 3

```powershell
$env:ANDROID_HOME = "C:\Users\<you>\AppData\Local\Android\Sdk"
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot"
powershell -ExecutionPolicy Bypass -File .\build-apk.ps1
```

The script mirrors the project to `%TEMP%\cleanmeter-phone-build` because
`aapt2` cannot open non-ASCII paths on Windows, then runs:

1. extract `classes.jar` from each AAR in `libs/`
2. `aapt2 compile` / `aapt2 link`
3. `javac` (framework + library jars)
4. `d8 --min-api 24` (app classes + library jars)
5. append `classes.dex` to the APK
6. `zipalign`
7. `apksigner`

Output: `dist/CleanMeterPhone-1.5.0.apk` (versionName 1.5.0, versionCode 9,
minSdk 24).

The first build creates `signing/cleanmeterfork.jks` (password
`cleanmeterfork`). **Keep this key** if you want to publish updates; Android
will not install an update signed with a different key.

## Source layout

```
AndroidManifest.xml
res/values/styles.xml
res/values/strings.xml
res/values-ar/strings.xml
res/drawable/ic_launcher.png
assets/fonts/                 (nine OFL fonts + OFL.txt)
libs/                         (Shizuku 13.1.5 AARs + MIT license)
java/app/cleanmeterfork/phone/MainActivity.java
java/app/cleanmeterfork/phone/OverlayConfig.java
java/app/cleanmeterfork/phone/OverlayCustomizeActivity.java
java/app/cleanmeterfork/phone/PerfOverlay.java
java/app/cleanmeterfork/phone/ShizukuShell.java
java/app/cleanmeterfork/phone/Sys.java
java/app/cleanmeterfork/phone/Fonts.java
tools/make-icon.ps1
build-apk.ps1
```

## License

GPL-3.0. See `LICENSE` in the release root and
`THIRD-PARTY-NOTICES.md`. Shizuku API is MIT, Copyright (c) 2021 RikkaW.
