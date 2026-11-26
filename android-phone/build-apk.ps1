# Builds CleanMeter Phone without Gradle or AndroidX.
#
# Requirements:
#   - Android SDK build-tools 35.0.0 and platforms/android-35
#   - JDK 17
#   - Python 3 (only used to append classes.dex to the APK)
#
# Usage:  powershell -ExecutionPolicy Bypass -File build-apk.ps1
#
# aapt2 on Windows cannot open paths that contain non-ASCII characters, so the
# sources are mirrored to a temporary ASCII directory if needed.

param(
    [string]$Version = "1.3.0",
    [int]$VersionCode = 7
)

$ErrorActionPreference = "Stop"
$ProjectRoot = $PSScriptRoot

$Sdk = $env:ANDROID_HOME
if (-not $Sdk) { $Sdk = $env:ANDROID_SDK_ROOT }
if (-not $Sdk) { $Sdk = "C:\Users\moaya\AppData\Local\Android\Sdk" }

$BuildTools = Join-Path $Sdk "build-tools\35.0.0"
$AndroidJar = Join-Path $Sdk "platforms\android-35\android.jar"
$Jdk = $env:JAVA_HOME
if (-not $Jdk) { $Jdk = "C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot" }

$Aapt2 = Join-Path $BuildTools "aapt2.exe"
$Zipalign = Join-Path $BuildTools "zipalign.exe"
$Apksigner = Join-Path $BuildTools "apksigner.bat"
$D8 = Join-Path $BuildTools "d8.bat"
$Javac = Join-Path $Jdk "bin\javac.exe"
$Keytool = Join-Path $Jdk "bin\keytool.exe"
$Python = (Get-Command python.exe -ErrorAction SilentlyContinue).Source

foreach ($tool in @($Aapt2, $Zipalign, $Apksigner, $D8, $Javac, $Keytool, $AndroidJar)) {
    if (-not (Test-Path $tool)) { throw "Missing build tool: $tool" }
}
if (-not $Python) { throw "Python 3 is required to append classes.dex to the APK" }

$Work = Join-Path $env:TEMP "cleanmeter-phone-build"
if (Test-Path $Work) { Remove-Item $Work -Recurse -Force }
New-Item -ItemType Directory -Force -Path $Work | Out-Null

foreach ($item in @("AndroidManifest.xml", "res", "java", "assets")) {
    $source = Join-Path $ProjectRoot $item
    if (Test-Path $source) {
        Copy-Item $source (Join-Path $Work $item) -Recurse -Force
    }
}
$Assets = Join-Path $Work "assets"
if (-not (Test-Path $Assets)) { throw "Missing assets directory" }

$Build = Join-Path $Work "build"
New-Item -ItemType Directory -Force -Path `
    (Join-Path $Build "classes"), (Join-Path $Build "dex"), (Join-Path $Build "gen") | Out-Null

# Bundled Java libraries (Shizuku API) ship as AAR files. Their classes.jar is
# what javac and d8 need; the AAR manifest merges are already reflected in
# AndroidManifest.xml (provider + permission), so nothing else is extracted.
Write-Host "==> Unpacking bundled libraries"
$LibJars = @()
$LibSource = Join-Path $ProjectRoot "libs"
if (Test-Path $LibSource) {
    $LibOut = Join-Path $Build "libs"
    New-Item -ItemType Directory -Force -Path $LibOut | Out-Null
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    foreach ($aar in Get-ChildItem $LibSource -Filter *.aar | Sort-Object Name) {
        $jar = Join-Path $LibOut ($aar.BaseName + ".jar")
        $zip = [System.IO.Compression.ZipFile]::OpenRead($aar.FullName)
        try {
            $entry = $zip.Entries | Where-Object { $_.FullName -eq "classes.jar" } |
                Select-Object -First 1
            if (-not $entry) { throw "No classes.jar inside $($aar.Name)" }
            [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $jar, $true)
        } finally {
            $zip.Dispose()
        }
        $LibJars += $jar
    }
}
$Classpath = $AndroidJar
if ($LibJars.Count -gt 0) {
    $Classpath = $Classpath + ";" + ($LibJars -join ";")
}

Write-Host "==> Compiling resources"
& $Aapt2 compile --dir (Join-Path $Work "res") -o (Join-Path $Build "res.zip")
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }

Write-Host "==> Linking resources and manifest"
& $Aapt2 link -o (Join-Path $Build "base.apk") -I $AndroidJar `
    --manifest (Join-Path $Work "AndroidManifest.xml") --auto-add-overlay `
    --version-code $VersionCode --version-name $Version `
    -A $Assets `
    (Join-Path $Build "res.zip")
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

Write-Host "==> Compiling Java"
$Sources = Get-ChildItem (Join-Path $Work "java") -Recurse -Filter *.java |
    ForEach-Object { $_.FullName }
$env:JAVA_HOME = $Jdk
$env:PATH = (Join-Path $Jdk "bin") + ";" + $env:PATH
& $Javac -encoding UTF-8 -source 8 -target 8 -Xlint:-options `
    -classpath $Classpath -d (Join-Path $Build "classes") $Sources
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Write-Host "==> Dexing"
$Classes = Get-ChildItem (Join-Path $Build "classes") -Recurse -Filter *.class |
    ForEach-Object { $_.FullName }
& $D8 --lib $AndroidJar --min-api 24 --output (Join-Path $Build "dex") @Classes @LibJars
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

$AddDex = Join-Path $Build "adddex.py"
@"
import shutil, zipfile
base = r"$($Build)\base.apk"
unsigned = r"$($Build)\unsigned.apk"
dex = r"$($Build)\dex\classes.dex"
shutil.copyfile(base, unsigned)
with zipfile.ZipFile(unsigned, "a", zipfile.ZIP_DEFLATED) as z:
    z.write(dex, "classes.dex")
"@ | Set-Content -Path $AddDex -Encoding ASCII
& $Python $AddDex
if ($LASTEXITCODE -ne 0) { throw "could not add classes.dex" }

Write-Host "==> Aligning"
& $Zipalign -f 4 (Join-Path $Build "unsigned.apk") (Join-Path $Build "aligned.apk")
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

$SigningDir = Join-Path $ProjectRoot "signing"
New-Item -ItemType Directory -Force -Path $SigningDir | Out-Null
$Keystore = Join-Path $Build "cleanmeterfork.jks"
$StoredKeystore = Join-Path $SigningDir "cleanmeterfork.jks"
if (Test-Path $StoredKeystore) {
    Copy-Item $StoredKeystore $Keystore -Force
} else {
    Write-Host "==> Creating release keystore (password: cleanmeterfork)"
    & $Keytool -genkeypair -keystore $Keystore -storetype PKCS12 `
        -alias cleanmeterfork -keyalg RSA -keysize 2048 -validity 10000 `
        -storepass cleanmeterfork -keypass cleanmeterfork `
        -dname "CN=CleanMeter Fork, O=CleanMeterFork, OU=Phone, C=SA"
    if ($LASTEXITCODE -ne 0) { throw "keytool failed" }
    Copy-Item $Keystore $StoredKeystore -Force
}

$ApkName = "CleanMeterPhone-$Version.apk"
$Signed = Join-Path $Build $ApkName
Write-Host "==> Signing"
& $Apksigner sign --ks $Keystore --ks-key-alias cleanmeterfork `
    --ks-pass pass:cleanmeterfork --key-pass pass:cleanmeterfork `
    --out $Signed (Join-Path $Build "aligned.apk")
if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }

Write-Host "==> Verifying"
& $Apksigner verify --print-certs $Signed

$Dist = Join-Path $ProjectRoot "dist"
New-Item -ItemType Directory -Force -Path $Dist | Out-Null
Copy-Item $Signed (Join-Path $Dist $ApkName) -Force
Write-Host ""
Write-Host "APK: $(Join-Path $Dist $ApkName)"
Write-Host ("SHA256: " + (Get-FileHash (Join-Path $Dist $ApkName) -Algorithm SHA256).Hash)
