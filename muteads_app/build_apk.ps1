param(
    [string]$OutApk = "$PSScriptRoot\dist\muteads.apk"
)

$ErrorActionPreference = "Stop"
$RepoRoot = Split-Path -Parent $PSScriptRoot
$ToolsDir = Join-Path $RepoRoot ".tools"

$JdkBin = Get-ChildItem -Path (Join-Path $ToolsDir "jdk17") -Filter "javac.exe" -Recurse -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty DirectoryName
$BtDir = Get-ChildItem -Path (Join-Path $ToolsDir "build-tools") -Filter "aapt2.exe" -Recurse -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty DirectoryName
$AndroidJar = Get-ChildItem -Path (Join-Path $ToolsDir "platforms") -Filter "android.jar" -Recurse -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty FullName

if (-not $JdkBin -or -not $BtDir -or -not $AndroidJar) {
    throw "Missing toolchain in $ToolsDir. Run scripts/setup_tools.ps1 first."
}

$env:JAVA_HOME = Split-Path -Parent $JdkBin
$env:PATH = "$JdkBin;$env:PATH"

$BuildDir = Join-Path $PSScriptRoot "build"
$ObjDir = Join-Path $BuildDir "obj"
$DexDir = Join-Path $BuildDir "dex"
New-Item -ItemType Directory -Path $ObjDir, $DexDir, (Split-Path -Parent $OutApk) -Force | Out-Null

$Manifest = Join-Path $PSScriptRoot "AndroidManifest.xml"
$UnsignedApk = Join-Path $BuildDir "unsigned.apk"
$AlignedApk = Join-Path $BuildDir "aligned.apk"

Write-Host "[1/5] Packaging manifest with aapt2..."
& "$BtDir\aapt2.exe" link -o $UnsignedApk --manifest $Manifest -I $AndroidJar --auto-add-overlay
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "[2/5] Compiling Java sources..."
$JavaFiles = Get-ChildItem -Path (Join-Path $PSScriptRoot "src") -Filter "*.java" -Recurse | Select-Object -ExpandProperty FullName
& "$JdkBin\javac.exe" -source 11 -target 11 -classpath $AndroidJar -d $ObjDir $JavaFiles
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "[3/5] Converting bytecode to DEX with d8..."
$ClassFiles = Get-ChildItem -Path $ObjDir -Filter "*.class" -Recurse | Select-Object -ExpandProperty FullName
& "$BtDir\d8.bat" --min-api 29 --lib $AndroidJar --output $DexDir $ClassFiles
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "[4/5] Adding classes.dex and aligning APK..."
Copy-Item (Join-Path $DexDir "classes.dex") (Join-Path $BuildDir "classes.dex") -Force
Push-Location $BuildDir
try {
    & "$JdkBin\jar.exe" uf $UnsignedApk "classes.dex"
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
} finally {
    Pop-Location
}
& "$BtDir\zipalign.exe" -f -p 4 $UnsignedApk $AlignedApk
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "[5/5] Signing APK with local debug keystore..."
$Keystore = Join-Path $ToolsDir "debug.keystore"
if (-not (Test-Path $Keystore)) {
    & "$JdkBin\keytool.exe" -genkeypair -v -keystore $Keystore -storepass android -alias muteads -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=MuteAds,OU=OpenSource,O=MuteAds,L=Local,S=Local,C=US" | Out-Null
}
& "$BtDir\apksigner.bat" sign --ks $Keystore --ks-pass pass:android --key-pass pass:android --out $OutApk $AlignedApk
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "[OK] Built signed APK: $OutApk"
