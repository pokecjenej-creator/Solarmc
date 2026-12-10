<#
  Builds the Solar mod jars for every Minecraft version the launcher ships (Fabric: Rclient\mod, Ornithe: Rclient\mod-1.8.9,
  Fabric lite 1.14-1.20: Rclient\mod-fabric-lite)
  into Rclient\dist\builds\rclient-<mc>.jar. With -Bundle they are also copied into the launcher
  (OneLauncher-src\packages\oneclient_app\rclient), which compiles them in.
  Used by release.ps1 and publish-mods.ps1.
#>
param([switch]$Bundle)
$ErrorActionPreference = 'Stop'

# one jar per Minecraft version (must match MOD_JARS in oneclient_app\src\rclient.rs)
$AllVersions = '1.8.9', '1.9.4', '1.10.2', '1.11.2', '1.12.2', '1.16.5', '1.20.1', '1.21.1', '1.21.10', '1.21.11', '26.1.2', '26.2', '26.3'
$OrnitheVersions = '1.8.9', '1.9.4', '1.10.2', '1.11.2', '1.12.2'
$LiteVersions = '1.16.5', '1.20.1'

function Invoke-Tool([string]$What, [scriptblock]$Command) {
    $old = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try { & $Command 2>&1 | ForEach-Object { "$_" } | Out-Host } finally { $ErrorActionPreference = $old }
    if ($LASTEXITCODE) { throw "$What failed (exit code $LASTEXITCODE)" }
}

$ModDir = Resolve-Path "$PSScriptRoot\..\mod"
$jdk = Get-ChildItem 'C:\Program Files\Eclipse Adoptium' -Directory -Filter 'jdk-25*' -ErrorAction SilentlyContinue | Select-Object -First 1
if (-not $jdk) { throw "JDK 25 not found in C:\Program Files\Eclipse Adoptium (needed to build the mod)" }
$oldJava = $env:JAVA_HOME
# SOLAR_GRADLE_OFFLINE=1 builds from Gradle's cache (when HTTPS to Mojang/Fabric fails, e.g. an antivirus intercepting it)
$Offline = @(if ($env:SOLAR_GRADLE_OFFLINE) { '--offline' })
$env:JAVA_HOME = $jdk.FullName
Push-Location $ModDir
try {
    Invoke-Tool 'Mod build' { & .\gradlew.bat distAll --console=plain -q @Offline }
    # 1.8 - 1.13 (Ornithe) is its own Gradle project next to the main mod, one build per version
    Push-Location (Resolve-Path "$PSScriptRoot\..\mod-1.8.9")
    try {
        foreach ($mc in $OrnitheVersions) {
            Invoke-Tool "Mod build $mc" { & .\gradlew.bat dist "-Pmc=$mc" --console=plain -q @Offline }
        }
    } finally { Pop-Location }
    # Fabric 1.14 - 1.20 "lite" (branding + capes) is a third Gradle project
    Push-Location (Resolve-Path "$PSScriptRoot\..\mod-fabric-lite")
    try {
        foreach ($mc in $LiteVersions) {
            Invoke-Tool "Mod build $mc" { & .\gradlew.bat dist "-Pmc=$mc" --console=plain -q @Offline }
        }
    } finally { Pop-Location }
} finally { Pop-Location; $env:JAVA_HOME = $oldJava }

if ($Bundle) {
    $Root = Resolve-Path "$PSScriptRoot\..\..\OneLauncher-src"
    foreach ($mc in $AllVersions) {
        Copy-Item (Join-Path $ModDir "..\dist\builds\rclient-$mc.jar") (Join-Path $Root "packages\oneclient_app\rclient\rclient-$mc.jar") -Force
    }
    Write-Host "Mod jars bundled into the launcher"
}
