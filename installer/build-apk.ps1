param(
    [switch]$Clean,
    [switch]$Release,
    [string]$BuildTools = $env:ANDROID_BUILD_TOOLS,
    [string]$PlatformJar = $env:ANDROID_JAR,
    [string]$JdkHome = $env:JAVA_HOME,
    [string]$DebugKeystore = $env:ANDROID_DEBUG_KEYSTORE
)

$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$proj = Join-Path $PSScriptRoot 'gate4-installer'
$build = Join-Path $proj 'build'
$classes = Join-Path $build 'classes'
$dexDir = Join-Path $build 'dex'

if (-not $JdkHome) {
    $jdkDir = Get-ChildItem (Join-Path $root 'third_party\android\jdk17') -Directory -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $jdkDir) { throw 'Set JAVA_HOME to a JDK 17 installation (or provide the local third_party/android/jdk17 tree)' }
    $JdkHome = $jdkDir.FullName
}
$jdk = (Resolve-Path $JdkHome).Path
$javac = Join-Path $jdk 'bin\javac.exe'
$jar = Join-Path $jdk 'bin\jar.exe'
if (-not $PlatformJar) {
    $PlatformJar = Join-Path $root 'third_party\android\platforms\android-34\android-34\android.jar'
}
$androidJar = $PlatformJar
if (-not (Test-Path -LiteralPath $androidJar)) { throw "Set ANDROID_JAR to android-34's android.jar (not found: $androidJar)" }

$bt = $BuildTools
if (-not $bt -and $env:ANDROID_HOME) {
    $bt = Get-ChildItem (Join-Path $env:ANDROID_HOME 'build-tools') -Directory -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending | Select-Object -First 1 -ExpandProperty FullName
}
if (-not $bt -or -not (Test-Path (Join-Path $bt 'aapt2.exe'))) {
    throw 'Set ANDROID_BUILD_TOOLS to an Android build-tools directory containing aapt2/d8/zipalign/apksigner'
}
$aapt2 = Join-Path $bt 'aapt2.exe'
$d8 = Join-Path $bt 'd8.bat'
$zipalign = Join-Path $bt 'zipalign.exe'
$apksigner = Join-Path $bt 'apksigner.bat'

if ($Clean -and (Test-Path $build)) { Remove-Item -Recurse -Force $build }
New-Item -ItemType Directory -Force -Path $classes, $dexDir | Out-Null
Get-ChildItem $classes, $dexDir -File -ErrorAction SilentlyContinue | Remove-Item -Force -ErrorAction SilentlyContinue

$src = @(Get-ChildItem (Join-Path $proj 'src') -Recurse -Filter *.java | ForEach-Object { $_.FullName })
if ($src.Count -eq 0) { throw 'No Java sources found' }
Write-Host "javac $($src.Count) sources..."
& $javac -source 8 -target 8 -encoding UTF-8 -bootclasspath $androidJar -classpath $androidJar -d $classes @src
if ($LASTEXITCODE -ne 0) { throw "javac failed ($LASTEXITCODE)" }

$env:JAVA_HOME = $jdk
$env:PATH = "$jdk\bin;$env:PATH"
$classFiles = @(Get-ChildItem $classes -Recurse -Filter *.class | ForEach-Object { $_.FullName })
Write-Host "d8 $($classFiles.Count) classes..."
& $d8 --min-api 29 --lib $androidJar --output $dexDir @classFiles
if ($LASTEXITCODE -ne 0) { throw "d8 failed ($LASTEXITCODE)" }
if (-not (Test-Path (Join-Path $dexDir 'classes.dex'))) { throw 'classes.dex not produced' }

$manifest = Join-Path $proj 'AndroidManifest.xml'
$assets = Join-Path $proj 'assets'
$base = Join-Path $build 'base.apk'
$aligned = Join-Path $build 'aligned.apk'
if (Test-Path $base) { Remove-Item $base -Force }
Write-Host 'aapt2 link...'
& $aapt2 link -o $base --manifest $manifest -I $androidJar -A $assets --min-sdk-version 29 --target-sdk-version 34 --version-code 15 --version-name 2.4
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed ($LASTEXITCODE)" }
Write-Host 'add classes.dex...'
& $jar uf $base -C $dexDir classes.dex
if ($LASTEXITCODE -ne 0) { throw "jar update failed ($LASTEXITCODE)" }
if (Test-Path $aligned) { Remove-Item $aligned -Force }
& $zipalign -f -p 4 $base $aligned
if ($LASTEXITCODE -ne 0) { throw "zipalign failed ($LASTEXITCODE)" }

$dist = Join-Path $root 'dist'
New-Item -ItemType Directory -Force -Path $dist | Out-Null
$suffix = if ($Release) { 'release' } else { 'debug' }
$out = Join-Path $dist "Gate4Installer-2.4-$suffix.apk"
if (Test-Path $out) { Remove-Item $out -Force }

if ($Release) {
    $ks = $env:GATE4_KEYSTORE
    if (-not $ks -or -not (Test-Path -LiteralPath $ks)) { throw 'Set GATE4_KEYSTORE to the release keystore path (kept outside the repository)' }
    $alias = $env:GATE4_KEY_ALIAS
    if (-not $alias) { throw 'Set GATE4_KEY_ALIAS to the release key alias' }
    if (-not $env:GATE4_KEYSTORE_PASS) { throw 'Set GATE4_KEYSTORE_PASS in the environment' }
    $keyPass = $env:GATE4_KEY_PASS
    if (-not $keyPass) { $keyPass = $env:GATE4_KEYSTORE_PASS }
    & $apksigner sign --ks $ks --ks-key-alias $alias --ks-pass "pass:$env:GATE4_KEYSTORE_PASS" --key-pass "pass:$keyPass" --v1-signing-enabled false --min-sdk-version 24 --v2-signing-enabled true --v3-signing-enabled true --out $out $aligned
    if ($LASTEXITCODE -ne 0) { throw "apksigner sign failed ($LASTEXITCODE)" }
    & $apksigner verify --verbose --print-certs $out | Select-Object -First 25
    if ($LASTEXITCODE -ne 0) { throw "apksigner verify failed ($LASTEXITCODE)" }
} else {
    $ks = $DebugKeystore
    if (-not $ks) { $ks = Join-Path $env:USERPROFILE '.android\debug.keystore' }
    if (-not (Test-Path -LiteralPath $ks)) { throw "debug keystore missing: $ks (set ANDROID_DEBUG_KEYSTORE)" }
    & $apksigner sign --ks $ks --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --out $out $aligned
    if ($LASTEXITCODE -ne 0) { throw "apksigner sign failed ($LASTEXITCODE)" }
    & $apksigner verify --verbose $out | Select-Object -First 12
    if ($LASTEXITCODE -ne 0) { throw "apksigner verify failed ($LASTEXITCODE)" }
}
$hash = (Get-FileHash $out -Algorithm SHA256).Hash.ToLower()
"APK=$out"
"BYTES=$((Get-Item $out).Length)"
"SHA256=$hash"
