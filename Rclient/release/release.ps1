<#
  Solar Client release: builds the launcher, makes the signed installer, and publishes it as an update.

  Usage (PowerShell, from anywhere):
      & "C:\Users\PC\Documents\miencraft client\Rclient\release\release.ps1" -Version 1.0.1 -Notes "What changed"
  Add -SkipBuild to publish the installer that is already built for that version.
  Linux: if WSL has an "Ubuntu" distro (set up once with Rclient\release\linux\setup-linux.sh), the
  AppImage is built there too and published with the same update. -NoLinux skips it.

  Needs secret files in %USERPROFILE%\.rclient-release (keep them backed up, never share them):
    updater.key + updater.password   sign updates; running launchers only install updates signed with it
    release.token  lets this script upload (the server only stores its SHA-256)

  What it does:
    1. Sets the launcher version (workspace version in OneLauncher-src\Cargo.toml), writes the changelog
       section (changelog.ps1; -Notes defaults to it) and rebuilds the mod so "What's new" in game shows it.
    2. Builds Rclient.exe and the NSIS installer with cargo-packager (+ the update signature .sig).
       Windows code signing (your Microsoft certificate) runs automatically once you add it in
       OneLauncher-src\packages\oneclient_app\Cargo.toml under [package.metadata.packager.windows]:
           certificate-thumbprint = "<thumbprint>"   or   sign-command = "<signing tool> %1"
    3. Uploads (staged, see the end of the script) to the public Supabase bucket "rclient-updates" (project ovuqtzkvkpfdubvoejvx):
         Rclient-<version>-setup.exe   (what the updater downloads)
         Rclient-Setup.exe             (stable download link for new users)
         latest.json                   (uploaded last; every running launcher checks it)
#>
param(
    [Parameter(Mandatory)][ValidatePattern('^\d+\.\d+\.\d+$')][string]$Version,
    [string]$Notes = "",
    [switch]$SkipBuild,
    # release straight to everyone (latest.json + download links) instead of staging it for Admin -> Updates
    [switch]$Everyone,
    [switch]$NoLinux
)
$ErrorActionPreference = 'Stop'

$Root     = Resolve-Path "$PSScriptRoot\..\..\OneLauncher-src"
$Secrets  = Join-Path $env:USERPROFILE '.rclient-release'
$KeyFile  = Join-Path $Secrets 'updater.key'
$TokenFile = Join-Path $Secrets 'release.token'
$PassFile = Join-Path $Secrets 'updater.password'
$Project  = 'ovuqtzkvkpfdubvoejvx'
$Bucket   = 'rclient-updates'
$Public   = "https://$Project.supabase.co/storage/v1/object/public/$Bucket"
$Release  = "https://$Project.supabase.co/functions/v1/rclient-release"
$Out      = Join-Path $Root 'packages\oneclient_app\target\rclient\installer'
$env:Path = "$env:USERPROFILE\.cargo\bin;$env:Path"

foreach ($f in $KeyFile, $PassFile, $TokenFile) { if (-not (Test-Path $f)) { throw "Missing $f" } }

# Windows PowerShell treats anything a native tool writes to stderr (cargo warnings, progress)
# as an error under 'Stop', so run native tools with 'Continue' and judge them by exit code.
function Invoke-Tool([string]$What, [scriptblock]$Command) {
    $old = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try { & $Command 2>&1 | ForEach-Object { "$_" } | Out-Host } finally { $ErrorActionPreference = $old }
    if ($LASTEXITCODE) { throw "$What failed (exit code $LASTEXITCODE)" }
}

# 1. version
$cargo = Join-Path $Root 'Cargo.toml'
$text = [IO.File]::ReadAllText($cargo)
$re = [regex]'(?m)^version = "[^"]*"'
if (-not $re.IsMatch($text)) { throw "Could not find the workspace version in $cargo" }
[IO.File]::WriteAllText($cargo, $re.Replace($text, "version = `"$Version`"", 1))
Write-Host "Version set to $Version"

# 1b. changelog: Rclient\CHANGELOG.md gets a section for this version (written from the commits since the last
#     release unless one is already there); it becomes the update notes when -Notes is empty, and the mod is
#     rebuilt so the in-game "What's new" screen shows it.
$generatedNotes = & "$PSScriptRoot\changelog.ps1" -Version $Version
if (-not $Notes) { $Notes = $generatedNotes }
if (-not $SkipBuild) {
    $ModDir = Resolve-Path "$PSScriptRoot\..\mod"
    $jdk = Get-ChildItem 'C:\Program Files\Eclipse Adoptium' -Directory -Filter 'jdk-25*' -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $jdk) { throw "JDK 25 not found in C:\Program Files\Eclipse Adoptium (needed to build the mod)" }
    $oldJava = $env:JAVA_HOME
    $env:JAVA_HOME = $jdk.FullName
    Push-Location $ModDir
    try {
        Invoke-Tool 'Mod build' { & .\gradlew.bat distAll --console=plain -q }
        # 1.8 - 1.13 (Ornithe) is its own Gradle project next to the main mod
        $OrnitheVersions = '1.8.9', '1.9.4', '1.10.2', '1.11.2', '1.12.2'
        Push-Location (Resolve-Path "$PSScriptRoot\..\mod-1.8.9")
        # one build per Ornithe version the launcher bundles
        try {
            foreach ($mc in $OrnitheVersions) {
                Invoke-Tool "Mod build $mc" { & .\gradlew.bat dist "-Pmc=$mc" --console=plain -q }
            }
        } finally { Pop-Location }
        # Fabric 1.14 - 1.20 "lite" (branding + capes) is a third Gradle project
        $LiteVersions = '1.16.5', '1.20.1'
        Push-Location (Resolve-Path "$PSScriptRoot\..\mod-fabric-lite")
        try {
            foreach ($mc in $LiteVersions) {
                Invoke-Tool "Mod build $mc" { & .\gradlew.bat dist "-Pmc=$mc" --console=plain -q }
            }
        } finally { Pop-Location }
    } finally { Pop-Location; $env:JAVA_HOME = $oldJava }
    # one jar per Minecraft version OneClient ships bundles for (must match MOD_JARS in oneclient_app\src\rclient.rs)
    foreach ($mc in '1.8.9', '1.9.4', '1.10.2', '1.11.2', '1.12.2', '1.16.5', '1.20.1', '1.21.1', '1.21.10', '1.21.11', '26.1.2', '26.2', '26.3') {
        Copy-Item (Join-Path $ModDir "..\dist\builds\rclient-$mc.jar") (Join-Path $Root "packages\oneclient_app\rclient\rclient-$mc.jar") -Force
    }
    Write-Host "Mod rebuilt with the changelog and bundled into the launcher"
}

function Test-LinuxBuild {
    if ($NoLinux) { return $false }
    $list = (& wsl.exe -l -q 2>$null | Out-String) -replace "`0", ''
    # prefer Ubuntu-22.04 (older glibc = AppImage runs on more distros), else any Ubuntu*
    $names = @($list -split "`r?`n" | ForEach-Object { $_.Trim() } | Where-Object { $_ -match '^Ubuntu' })
    $script:LinuxDistro = if ($names -contains 'Ubuntu-22.04') { 'Ubuntu-22.04' } else { $names | Select-Object -First 1 }
    return [bool]$script:LinuxDistro
}
function ConvertTo-WslPath([string]$Path) {
    $full = (Resolve-Path $Path).Path
    return '/mnt/' + $full.Substring(0, 1).ToLower() + ($full.Substring(2) -replace '\\', '/')
}
$LinuxOut = Join-Path $Out 'linux'
$BuildLinux = Test-LinuxBuild

# 2. build + package
if (-not $SkipBuild) {
    Push-Location $Root
    try {
        Invoke-Tool 'cargo build' { cargo build --profile rclient -p oneclient_app }
        if (Test-Path $Out) { Remove-Item $Out -Recurse -Force }
        $env:CARGO_PACKAGER_SIGN_PRIVATE_KEY = [IO.File]::ReadAllText($KeyFile).Trim()
        # (an empty value would delete the variable in PowerShell, so the key has a real password)
        $env:CARGO_PACKAGER_SIGN_PRIVATE_KEY_PASSWORD = [IO.File]::ReadAllText($PassFile).Trim()
        Invoke-Tool 'cargo packager' { cargo packager -p oneclient_app -f nsis --profile rclient --out-dir $Out }
        if ($BuildLinux) {
            New-Item -ItemType Directory -Force $LinuxOut | Out-Null
            $script = ConvertTo-WslPath "$PSScriptRoot\linux\build-linux.sh"
            $src = ConvertTo-WslPath $Root
            $dst = ConvertTo-WslPath $LinuxOut
            # hand the signing key to WSL through the environment only (never written to disk there)
            $env:WSLENV = 'CARGO_PACKAGER_SIGN_PRIVATE_KEY:CARGO_PACKAGER_SIGN_PRIVATE_KEY_PASSWORD'
            Invoke-Tool 'Linux build (WSL)' { wsl.exe -d $LinuxDistro -- bash $script $src $dst appimage }
        }
    } finally {
        Remove-Item Env:WSLENV -ErrorAction SilentlyContinue
        Remove-Item Env:CARGO_PACKAGER_SIGN_PRIVATE_KEY, Env:CARGO_PACKAGER_SIGN_PRIVATE_KEY_PASSWORD -ErrorAction SilentlyContinue
        Pop-Location
    }
}

$setup = Get-ChildItem $Out -Filter "*_${Version}_*-setup.exe" -ErrorAction SilentlyContinue | Select-Object -First 1
$sig = if ($setup) { Get-Item "$($setup.FullName).sig" -ErrorAction SilentlyContinue }
if (-not $setup -or -not $sig) { throw "Installer for $Version or its .sig not found in $Out" }
Write-Host "Installer: $($setup.Name) ($([math]::Round($setup.Length / 1MB, 1)) MB)"
if ($setup.Length -gt 50MB) { throw "Installer is over the 50 MB upload limit." }

$appimage = $null
if ($BuildLinux) {
    $appimage = Get-ChildItem $LinuxOut -Filter "*_${Version}_*.AppImage" -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $appimage) { $appimage = Get-ChildItem $LinuxOut -Filter "*${Version}*.AppImage" -ErrorAction SilentlyContinue | Select-Object -First 1 }
    $appimageSig = if ($appimage) { Get-Item "$($appimage.FullName).sig" -ErrorAction SilentlyContinue }
    if (-not $appimage -or -not $appimageSig) { throw "Linux AppImage for $Version or its .sig not found in $LinuxOut" }
    Write-Host "Linux AppImage: $($appimage.Name) ($([math]::Round($appimage.Length / 1MB, 1)) MB)"
    if ($appimage.Length -gt 50MB) { throw "AppImage is over the 50 MB upload limit." }
}

# 3. upload (signed one-time URLs from the rclient-release function)
$versioned = "SolarClient-$Version-setup.exe"
$manifestPath = Join-Path $Out 'latest.json'
$manifest = [ordered]@{
    version   = $Version
    notes     = $Notes
    pub_date  = (Get-Date).ToUniversalTime().ToString('yyyy-MM-ddTHH:mm:ssZ')
    platforms = [ordered]@{
        'windows-x86_64' = [ordered]@{
            url       = "$Public/$versioned"
            signature = [IO.File]::ReadAllText($sig.FullName).Trim()
            format    = 'nsis'
        }
    }
}
$linuxVersioned = "SolarClient-$Version-x86_64.AppImage"
if ($appimage) {
    $manifest.platforms['linux-x86_64'] = [ordered]@{
        url       = "$Public/$linuxVersioned"
        signature = [IO.File]::ReadAllText($appimageSig.FullName).Trim()
        format    = 'appimage'
    }
}
[IO.File]::WriteAllText($manifestPath, ($manifest | ConvertTo-Json -Depth 5))

# Upload only the versioned files. Nobody gets the update yet: it is registered as *staged*, and an admin
# releases it from the launcher (Admin -> Updates) to everyone, admins, a tag (e.g. Beta tester) or one
# player. Releasing to everyone also points latest.json and the stable download links at it.
$token = [IO.File]::ReadAllText($TokenFile).Trim()
# update banner for the automatic news post (made when the release goes out to everyone)
$bannerName = "news/update-$Version.png"
$bannerPath = Join-Path $Out "update-$Version.png"
& python "$PSScriptRoot\make-banner.py" $Version $bannerPath $Notes | Out-Null
$hasBanner = Test-Path $bannerPath
$names = @($versioned)
if ($hasBanner) { $names += @($bannerName) }
if ($appimage) { $names += @($linuxVersioned) }
if ($Everyone) {
    $names += @('SolarClient-Setup.exe', 'Rclient-Setup.exe', 'latest.json')
    if ($appimage) { $names += @('SolarClient-x86_64.AppImage') }
}
$signed = Invoke-RestMethod -Method Post -Uri $Release -Headers @{ 'X-Release-Token' = $token } `
    -ContentType 'application/json' -Body (@{ files = $names } | ConvertTo-Json)

function Send-File([string]$Path, [string]$Name, [string]$Type) {
    $url = $signed.urls.$Name
    if (-not $url) { throw "No upload URL for $Name" }
    Invoke-RestMethod -Method Put -Uri $url -ContentType $Type -InFile $Path `
        -Headers @{ 'x-upsert' = 'true'; 'cache-control' = 'no-cache' } | Out-Null
    Write-Host "Uploaded $Name"
}
Send-File $setup.FullName $versioned 'application/octet-stream'
if ($hasBanner) { Send-File $bannerPath $bannerName 'image/png' }
if ($appimage) { Send-File $appimage.FullName $linuxVersioned 'application/octet-stream' }
if ($Everyone) {
    Send-File $setup.FullName 'SolarClient-Setup.exe' 'application/octet-stream'
    Send-File $setup.FullName 'Rclient-Setup.exe' 'application/octet-stream'
    if ($appimage) { Send-File $appimage.FullName 'SolarClient-x86_64.AppImage' 'application/octet-stream' }
}

$regBody = @{ version = $Version; notes = $Notes; platforms = $manifest.platforms; everyone = [bool]$Everyone }
if ($hasBanner) { $regBody.banner = "$Public/$bannerName" }
$register = @{ register = $regBody } | ConvertTo-Json -Depth 6
$reg = Invoke-RestMethod -Method Post -Uri $Release -Headers @{ 'X-Release-Token' = $token } `
    -ContentType 'application/json' -Body ([Text.Encoding]::UTF8.GetBytes($register))
if (-not $reg.ok) { throw "Registering $Version failed: $($reg | ConvertTo-Json -Compress)" }

# latest.json last, after everything it points to is uploaded
if ($Everyone) { Send-File $manifestPath 'latest.json' 'application/json' }

# mark this release in git, so the next changelog starts from here
& git -C (Resolve-Path "$PSScriptRoot\..\..") tag -f "launcher-v$Version" 2>$null | Out-Null
if ($LASTEXITCODE -eq 0) { Write-Host "Tagged launcher-v$Version (push it with: git push origin launcher-v$Version)" }

Write-Host ""
if ($Everyone) {
    Write-Host "Released Solar Client $Version to everyone"
    Write-Host "  New users download:  $Public/SolarClient-Setup.exe"
} else {
    Write-Host "Staged Solar Client $Version (not released yet)"
    Write-Host "  Release it in the launcher: Admin -> Updates -> $Version -> choose who gets it -> Release"
}
