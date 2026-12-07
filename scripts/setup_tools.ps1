param(
    [switch]$WithArtemis = $true,
    [switch]$WithAndroidBuildTools = $true
)

$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"

$RepoRoot = Split-Path -Parent $PSScriptRoot
$ToolsDir = Join-Path $RepoRoot ".tools"
$DlDir = Join-Path $ToolsDir "downloads"
New-Item -ItemType Directory -Path $ToolsDir, $DlDir -Force | Out-Null

function Get-Download {
    param([string]$Url, [string]$OutFile)
    if (Test-Path $OutFile) { Remove-Item $OutFile -Force }
    curl.exe -f -sSL --connect-timeout 10 --max-time 180 $Url -o $OutFile
    if ($LASTEXITCODE -ne 0 -or -not (Test-Path $OutFile)) {
        throw "Failed to download $Url"
    }
}

# 1. Android Platform-Tools (adb)
$AdbExe = Join-Path $ToolsDir "platform-tools\adb.exe"
if (-not (Test-Path $AdbExe)) {
    Write-Host "[1/4] Downloading Android platform-tools (adb)..."
    $zip = Join-Path $DlDir "platform-tools.zip"
    Get-Download "https://dl.google.com/android/repository/platform-tools-latest-windows.zip" $zip
    Expand-Archive -Path $zip -DestinationPath $ToolsDir -Force
    Remove-Item $zip -Force
} else {
    Write-Host "[1/4] adb already present."
}

# 2. Astral uv
$UvExe = Join-Path $ToolsDir "uv\uv.exe"
if (-not (Test-Path $UvExe)) {
    Write-Host "[2/4] Downloading Astral uv..."
    $zip = Join-Path $DlDir "uv.zip"
    Get-Download "https://github.com/astral-sh/uv/releases/latest/download/uv-x86_64-pc-windows-msvc.zip" $zip
    New-Item -ItemType Directory -Path (Join-Path $ToolsDir "uv") -Force | Out-Null
    Expand-Archive -Path $zip -DestinationPath (Join-Path $ToolsDir "uv") -Force
    Remove-Item $zip -Force
} else {
    Write-Host "[2/4] uv already present."
}

# 3. Portable JDK 17 + Android Build Tools (for MuteAds APK)
if ($WithAndroidBuildTools) {
    if (-not (Get-ChildItem -Path (Join-Path $ToolsDir "jdk17") -Filter "javac.exe" -Recurse -ErrorAction SilentlyContinue)) {
        Write-Host "[3/4] Downloading portable OpenJDK 17 & Android SDK build-tools..."
        $jdkZip = Join-Path $DlDir "jdk17.zip"
        $btZip = Join-Path $DlDir "build-tools.zip"
        $plZip = Join-Path $DlDir "platform-34.zip"
        Get-Download "https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jdk/hotspot/normal/eclipse" $jdkZip
        Get-Download "https://dl.google.com/android/repository/build-tools_r34-windows.zip" $btZip
        Get-Download "https://dl.google.com/android/repository/platform-34-ext7_r03.zip" $plZip
        Expand-Archive -Path $jdkZip -DestinationPath (Join-Path $ToolsDir "jdk17") -Force
        Expand-Archive -Path $btZip -DestinationPath (Join-Path $ToolsDir "build-tools") -Force
        Expand-Archive -Path $plZip -DestinationPath (Join-Path $ToolsDir "platforms") -Force
        Remove-Item $jdkZip, $btZip, $plZip -Force
    } else {
        Write-Host "[3/4] JDK 17 and Android build-tools already present."
    }
}

# 4. ARTEMIS repository & dependencies
$ArtemisDir = Join-Path $RepoRoot "artemis"
if ($WithArtemis) {
    if (-not (Test-Path $ArtemisDir)) {
        Write-Host "[4/4] Cloning ARTEMIS into $ArtemisDir..."
        git clone https://github.com/google/artemis.git $ArtemisDir
    }
    if (-not (Test-Path (Join-Path $ArtemisDir ".env")) -and (Test-Path (Join-Path $ArtemisDir ".env.example"))) {
        Copy-Item (Join-Path $ArtemisDir ".env.example") (Join-Path $ArtemisDir ".env")
    }
    Write-Host "[4/4] Syncing ARTEMIS Python dependencies with uv..."
    Push-Location $ArtemisDir
    try {
        $env:PATH = "$(Join-Path $ToolsDir 'platform-tools');$(Join-Path $ToolsDir 'uv');$env:PATH"
        & $UvExe sync --quiet
    } finally {
        Pop-Location
    }
}

if (Test-Path $DlDir) { Remove-Item $DlDir -Recurse -Force }
Write-Host "[OK] Workspace tools ready in $ToolsDir"
