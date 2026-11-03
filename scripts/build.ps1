# Build script for SignalStyle (no Gradle, only Android SDK build-tools).
#
# Requirements:
#   - JDK 17+ (JAVA_HOME or -Jdk)
#   - Android SDK with platforms/android-36 and build-tools (ANDROID_HOME or -Sdk)
#   - Python 3 (python on PATH, or -Python)
#
# Usage:
#   powershell -ExecutionPolicy Bypass -File scripts\build.ps1
#   powershell -ExecutionPolicy Bypass -File scripts\build.ps1 -Sdk "C:\Android\Sdk" -Jdk "C:\jdk17"

param(
    [string]$Jdk = $env:JAVA_HOME,
    [string]$Sdk = $env:ANDROID_HOME,
    [string]$Python = "python",
    [string]$Keystore = "",
    [string]$KsPass = "android",
    [string]$KeyAlias = "androiddebugkey"
)

$ErrorActionPreference = "Stop"

$root = Split-Path $PSScriptRoot -Parent
$app = Join-Path $root "app"
$outDir = Join-Path $root "build"

if (-not $Jdk) { throw "JAVA_HOME is not set; pass -Jdk <jdk17 path>" }
if (-not $Sdk) { throw "ANDROID_HOME is not set; pass -Sdk <android sdk path>" }

$javac = Join-Path $Jdk "bin\javac.exe"
$java = Join-Path $Jdk "bin\java.exe"

$platform = Get-ChildItem (Join-Path $Sdk "platforms") -Directory |
    Sort-Object Name -Descending |
    Where-Object { Test-Path (Join-Path $_.FullName "android.jar") } |
    Select-Object -First 1
if (-not $platform) { throw "no platforms/android-*/android.jar found under $Sdk" }
$androidJar = Join-Path $platform.FullName "android.jar"

$buildTools = Get-ChildItem (Join-Path $Sdk "build-tools") -Directory |
    Sort-Object Name -Descending | Select-Object -First 1
if (-not $buildTools) { throw "build-tools not found under $Sdk" }
$bt = $buildTools.FullName
$d8Jar = Join-Path $bt "lib\d8.jar"

$stubsOut = Join-Path $outDir "stubs"
$clsOut = Join-Path $outDir "classes"
$dexOut = Join-Path $outDir "dex"
Remove-Item $outDir -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $stubsOut, $clsOut, $dexOut | Out-Null

$env:JAVA_HOME = $Jdk
$encNoBom = New-Object System.Text.UTF8Encoding($false)
Get-ChildItem (Join-Path $app "src") -Recurse -Filter *.java | ForEach-Object {
    $txt = [System.IO.File]::ReadAllText($_.FullName).TrimStart([char]0xFEFF)
    [System.IO.File]::WriteAllText($_.FullName, $txt, $encNoBom)
}

$stubFiles = Get-ChildItem (Join-Path $app "stubs") -Recurse -Filter *.java | ForEach-Object { $_.FullName }
& $javac -encoding UTF-8 -nowarn -d $stubsOut @stubFiles
if ($LASTEXITCODE -ne 0) { throw "javac stubs failed" }

$srcFiles = Get-ChildItem (Join-Path $app "src") -Recurse -Filter *.java | ForEach-Object { $_.FullName }
& $javac -encoding UTF-8 -nowarn -source 8 -target 8 -bootclasspath $androidJar -cp $stubsOut -d $clsOut @srcFiles
if ($LASTEXITCODE -ne 0) { throw "javac module failed" }

$classFiles = Get-ChildItem $clsOut -Recurse -Filter *.class | ForEach-Object { $_.FullName }
& $java -cp $d8Jar com.android.tools.r8.D8 --min-api 33 --output $dexOut @classFiles
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

$baseApk = Join-Path $outDir "base.apk"
$unsigned = Join-Path $outDir "unsigned.apk"
$aligned = Join-Path $outDir "aligned.apk"
$signed = Join-Path $outDir "SignalStyle.apk"

& (Join-Path $bt "aapt2.exe") link -o $baseApk -I $androidJar --manifest (Join-Path $app "AndroidManifest.xml") -A (Join-Path $app "assets") --min-sdk-version 33 --target-sdk-version 36
if ($LASTEXITCODE -ne 0) { throw "aapt2 failed" }

& $Python (Join-Path $PSScriptRoot "adddex.py") $baseApk (Join-Path $dexOut "classes.dex") $unsigned
if ($LASTEXITCODE -ne 0) { throw "adddex failed" }

& (Join-Path $bt "zipalign.exe") -f 4 $unsigned $aligned
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

if (-not $Keystore) {
    $Keystore = Join-Path $root "debug.keystore"
    if (-not (Test-Path $Keystore)) {
        & (Join-Path $Jdk "bin\keytool.exe") -genkeypair -v -keystore $Keystore `
            -storepass $KsPass -keypass $KsPass -alias $KeyAlias `
            -keyalg RSA -keysize 2048 -validity 10000 `
            -dname "CN=Android Debug,O=Android,C=US"
        if ($LASTEXITCODE -ne 0) { throw "keytool failed" }
    }
}

& (Join-Path $bt "apksigner.bat") sign --ks $Keystore --ks-pass "pass:$KsPass" --key-pass "pass:$KsPass" --out $signed $aligned
if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }

Write-Output "built: $signed"
Get-Item -LiteralPath $signed | Select-Object Name, Length
