# Third-Party Notices — CleanMeter Fork 1.2.2

This distribution contains or links against the following third-party
components. The corresponding license texts are in the `licenses/` folder.

---

## 1. CleanMeter 1.1.0 (upstream)

- Copyright (c) Danil0v3s and contributors.
- License: **GNU General Public License v3.0** (`licenses/GPL-3.0.txt`).
- Source: <https://github.com/Danil0v3s/CleanMeter>, tag `1.1.0`, commit `9c4b5e3`.
- The complete modified source of this fork is included in `source/`.

## 2. LibreHardwareMonitorLib 0.9.7-pre780

- Copyright (c) 2009-2024 LibreHardwareMonitor contributors.
- License: **Mozilla Public License 2.0** (`licenses/MPL-2.0.txt`).
- Source: <https://github.com/LibreHardwareMonitor/LibreHardwareMonitor>
- Used by `HardwareMonitor` (C#). The DLL is distributed in executable form;
  its source is available at the upstream repository and the exact NuGet
  package version is pinned in `HardwareMonitor.csproj`.

## 3. PresentMon

- Copyright (c) 2018 Intel Corporation.
- License: **MIT** (`licenses/MIT.txt`).
- Source: <https://github.com/GameTechDev/PresentMon>
- `presentmon/presentmon.exe` is **PresentMon 2.6.0**, redistributed unmodified.

## 4. .NET 8 Runtime

- Copyright (c) .NET Foundation and Contributors.
- License: **MIT** (`licenses/MIT.txt`).
- Source: <https://github.com/dotnet/runtime>
- Bundled self-contained so the target machine does not need a separate
  .NET installation. The app image contains Microsoft's runtime files.

## 5. Eclipse Temurin / OpenJDK 17 Runtime

- Copyright (c) Oracle and/or its affiliates, and contributors.
- License: **GPL-2.0 with the Classpath Exception**
  (`licenses/GPL-2.0.txt`).
- Source: <https://github.com/adoptium/temurin17-binaries>
- The `runtime/` directory is a jlink image produced by jpackage.

## 6. Kotlin and Compose Multiplatform

- Kotlin — Copyright 2010-2024 JetBrains s.r.o. and Kotlin contributors.
- Compose Multiplatform — Copyright 2020-2024 JetBrains s.r.o. and contributors.
- kotlinx.coroutines, kotlinx.serialization — Copyright JetBrains s.r.o.
- Skiko — Copyright 2020-2024 JetBrains s.r.o.
- License: **Apache License 2.0** (`licenses/Apache-2.0.txt`).
- Sources: <https://github.com/JetBrains/kotlin>,
  <https://github.com/JetBrains/compose-multiplatform>,
  <https://github.com/JetBrains/skiko>

## 7. JNA (Java Native Access)

- Copyright (c) 2007-2024 Timothy Wall and contributors.
- License: **LGPL-2.1 or later, or Apache-2.0** (dual).
- Source: <https://github.com/java-native-access/jna>
- The license text shipped inside the JNA JAR is extracted as
  `licenses/JNA-LICENSE.txt`; Apache-2.0 is also in
  `licenses/Apache-2.0.txt`.

## 8. JNativeHook

- Copyright (c) 2010-2024 Alexander Barker and contributors.
- License: **LGPL-3.0** (`licenses/LGPL-3.0.txt`).
- Source: <https://github.com/kwhat/jnativehook>

## 9. Other libraries

| Component | License |
|---|---|
| SLF4J | MIT (`licenses/MIT.txt`) |
| Microsoft.Extensions.Hosting / DependencyInjection / Logging | MIT (`licenses/MIT.txt`) |
| Serilog, Serilog.Extensions.Hosting, Serilog.Sinks.* | Apache-2.0 (`licenses/Apache-2.0.txt`) |
| Apache Commons / Guava (transitive, if present) | Apache-2.0 |
| Android framework (phone app) | Apache-2.0 |

The Android application uses Android framework classes plus the **Shizuku
API** library described in the next section. Its own source is licensed
GPL-3.0 and included in `source/`.

## 10. Shizuku API 13.1.5 (Android app, optional feature)

- Copyright (c) 2021 RikkaW.
- License: **MIT** (`licenses/Shizuku-MIT.txt`, also shipped as
  `android-phone/libs/LICENSE-Shizuku-API.txt` in the source archive).
- Source: <https://github.com/RikkaApps/Shizuku-API>
- Four AAR artifacts from Maven Central (`dev.rikka.shizuku`): `api`,
  `provider`, `aidl`, and `shared`, all version 13.1.5. The build script
  extracts `classes.jar` from each and dexes it into the APK.
- Used only as an optional bridge: when the user installs Shizuku and grants
  this app its permission, the panel reads the real system CPU load and the
  foreground app's frame rate through Shizuku's shell. Shizuku itself is a
  separate application, **not** bundled with this release.
- Shizuku is a trademark of its author; no endorsement is implied.

## 11. Bundled fonts (Android app)

The APK ships nine font files under `assets/fonts/` so Arabic and Latin text
looks identical on every phone. All of them are licensed under the **SIL Open
Font License 1.1**; the full text and file list are in
`android-phone/assets/fonts/OFL.txt` inside the source archive.

| File | Upstream project |
|---|---|
| NotoSansArabic-Variable.ttf | google/fonts — ofl/notosansarabic |
| NotoNaskhArabic-Variable.ttf | google/fonts — ofl/notonaskharabic |
| NotoKufiArabic-Variable.ttf | google/fonts — ofl/notokufiarabic |
| NotoSans-Variable.ttf | google/fonts — ofl/notosans |
| NotoSansMono-Regular.ttf | notofonts/noto-fonts |
| NotoSansMono-Bold.ttf | notofonts/noto-fonts |
| Amiri-Regular.ttf | google/fonts — ofl/amiri |
| Cairo-Variable.ttf | google/fonts — ofl/cairo |
| NotoColorEmoji-Regular.ttf | google/fonts — ofl/notocoloremoji |

Noto is a trademark of Google LLC. The fonts are unmodified copies and are
embedded, not sold separately.

## 12. PawnIO (optional, NOT bundled)

- PawnIO is a signed kernel driver by namazso used by LibreHardwareMonitor for
  low-level hardware access on modern Windows.
- It is **not** included in this distribution. Users install it separately
  from <https://pawnio.eu>.
- Refer to the PawnIO project for its license and source.
- This fork does **not** ship or install WinRing0.

## 13. Build-time tools (not redistributed)

- Gradle 8.8 — Apache-2.0.
- WiX Toolset (used by jpackage to create the EXE installer) — Microsoft
  Reciprocal License; only used at build time.
- Android SDK build-tools (aapt2, d8, zipalign, apksigner) — Apache-2.0;
  only used at build time.

---

## Source availability

The full corresponding source for the GPL-3.0 derivative work, including the
Windows fork, the C# monitor, the Android app and the build scripts, is in
`source/`. The GPL requires that anyone who receives the binaries can also
obtain the source; please keep the `source/` folder together with the
executables when redistributing.

## No warranty

These components are provided “as is”, without warranty of any kind. See the
individual license texts for the full disclaimers.
