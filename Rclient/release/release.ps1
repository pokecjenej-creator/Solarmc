<#
  Solar Client release: builds the launcher, makes the signed installer, and publishes it as an update.

  Usage (PowerShell, from anywhere):
      & "C:\Users\PC\Documents\miencraft client\Rclient\release\release.ps1" -Version 1.0.1 -Notes "What changed"
  Add -SkipBuild to publish the installer that is already built for that version.
  Add -Installer <path> to publish the installer from the "Solar Client Windows build" GitHub workflow
  (code signed by SignPath); see Rclient\release\signing\README.md.
  Linux: if WSL has an "Ubuntu" distro (set up once with Rclient\release\linux\setup-linux.sh), the
  AppImage is built there too and published with the same update. -NoLinux skips it.

  Needs secret files in %USERPROFILE%\.rclient-release (keep them backed up, never share them):
    updater.key + updater.password   sign updates; running launchers only install updates signed with it
    release.token  lets this script upload (the server only stores its SHA-256)

  What it does:
    1. Sets the launcher version (workspace version in OneLauncher-src\Cargo.toml), writes the changelog
       section (changelog.ps1; -Notes defaults to it) and rebuilds the mod so "What's new" in game shows it.
    2. Builds Rclient.exe and the NSIS installer with cargo-packager (+ the update signature .sig).
       Windows code signing runs automatically when %USERPROFILE%\.rclient-release\signing.json exists
       (Rclient\release\signing\README.md); SolarClient.exe, the installer and its uninstaller are signed.
       Check the setup with: Rclient\release\signing\sign-file.ps1 -Check
    3. Uploads (staged, see the end of the script) to the public "rclient-updates" files on the Solar VPS (api.solarmc.fun):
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
    [switch]$NoLinux,
    # publish an installer built (and code signed through SignPath) by the "Solar Client Windows build" GitHub
    # workflow instead of building here; the updater .sig is made from it locally. Implies -SkipBuild.
    [string]$Installer = ""
)
$ErrorActionPreference = 'Stop'

if ($Installer) {
    if (-not (Test-Path $Installer -PathType Leaf)) { throw "Installer not found: $Installer" }
    if ((Split-Path $Installer -Leaf) -notlike "*_${Version}_*-setup.exe") { throw "$Installer is not the installer for $Version" }
    $Installer = (Resolve-Path $Installer).Path
    $SkipBuild = $true
}

$Root     = Resolve-Path "$PSScriptRoot\..\..\OneLauncher-src"
$Secrets  = Join-Path $env:USERPROFILE '.rclient-release'
$KeyFile  = Join-Path $Secrets 'updater.key'
$TokenFile = Join-Path $Secrets 'release.token'
$PassFile = Join-Path $Secrets 'updater.password'
$Bucket   = 'rclient-updates'
$Public   = "https://api.solarmc.fun/storage/v1/object/public/$Bucket"
$Release  = "https://release.solarmc.fun/"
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
# the launcher's Settings -> Changelog is compiled from this copy
Copy-Item "$PSScriptRoot\..\CHANGELOG.md" "$Root\packages\oneclient_core\CHANGELOG.md" -Force
if (-not $SkipBuild) {
    # every Solar mod jar, copied into the launcher (version list lives in build-mods.ps1)
    & "$PSScriptRoot\build-mods.ps1" -Bundle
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
        # Windows code signing: cargo-packager runs its sign command on the exe, the uninstaller and the installer.
        # Its command line is split on spaces (no quoting), so it points at a tiny launcher in a path without spaces.
        $packagerToml = Join-Path $Root 'packages\oneclient_app\Cargo.toml'
        $packagerTomlText = [IO.File]::ReadAllText($packagerToml)
        $Signed = Test-Path (Join-Path $Secrets 'signing.json')
        if ($Signed) {
            $signDir = Join-Path $env:LOCALAPPDATA 'solar-sign'
            if ($signDir -match ' ') { throw "Signing needs a folder without spaces; $signDir has one" }
            New-Item -ItemType Directory -Force $signDir | Out-Null
            $signCmd = Join-Path $signDir 'sign.cmd'
            $signScript = Join-Path $PSScriptRoot 'signing\sign-file.ps1'
            [IO.File]::WriteAllText($signCmd, "@powershell.exe -NoProfile -ExecutionPolicy Bypass -File `"$signScript`" `"%~1`"`r`n")
            $signLine = "sign-command = `"$($signCmd.Replace('\', '/')) %1`""
            $patched = $packagerTomlText -replace '(\[package\.metadata\.packager\.windows\]\r?\n)', "`$1$signLine`r`n"
            if ($patched -eq $packagerTomlText) { throw "Could not add the sign command to $packagerToml" }
            [IO.File]::WriteAllText($packagerToml, $patched)
            Write-Host "Windows code signing: on ($(Get-Content (Join-Path $Secrets 'signing.json') -Raw | ConvertFrom-Json | ForEach-Object mode))"
        } else {
            Write-Warning "Windows code signing: off (no signing.json in $Secrets); the installer will be unsigned"
        }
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
        # the sign command is only for this build; never leave it in Cargo.toml
        if ($packagerTomlText) { [IO.File]::WriteAllText($packagerToml, $packagerTomlText) }
        Remove-Item Env:WSLENV -ErrorAction SilentlyContinue
        Remove-Item Env:CARGO_PACKAGER_SIGN_PRIVATE_KEY, Env:CARGO_PACKAGER_SIGN_PRIVATE_KEY_PASSWORD -ErrorAction SilentlyContinue
        Pop-Location
    }
}

if ($Installer) {
    # the CI installer replaces whatever was built here; its .sig must be made after code signing
    if (Test-Path $Out) { Remove-Item $Out -Recurse -Force }
    New-Item -ItemType Directory -Force $Out | Out-Null
    $copy = Join-Path $Out (Split-Path $Installer -Leaf)
    Copy-Item $Installer $copy
    $env:CARGO_PACKAGER_SIGN_PRIVATE_KEY = [IO.File]::ReadAllText($KeyFile).Trim()
    $env:CARGO_PACKAGER_SIGN_PRIVATE_KEY_PASSWORD = [IO.File]::ReadAllText($PassFile).Trim()
    try {
        Invoke-Tool 'updater signature' { cargo packager signer sign $copy }
    } finally {
        Remove-Item Env:CARGO_PACKAGER_SIGN_PRIVATE_KEY, Env:CARGO_PACKAGER_SIGN_PRIVATE_KEY_PASSWORD -ErrorAction SilentlyContinue
    }
    Write-Host "Using the installer from GitHub Actions: $(Split-Path $Installer -Leaf)"
}

$setup = Get-ChildItem $Out -Filter "*_${Version}_*-setup.exe" -ErrorAction SilentlyContinue | Select-Object -First 1
$sig = if ($setup) { Get-Item "$($setup.FullName).sig" -ErrorAction SilentlyContinue }
if (-not $setup -or -not $sig) { throw "Installer for $Version or its .sig not found in $Out" }
Write-Host "Installer: $($setup.Name) ($([math]::Round($setup.Length / 1MB, 1)) MB)"
# the Solar VPS takes uploads up to 300 MB (server/shared/file-storage.ts, Caddyfile); 50 MB was the old Supabase cap
if ($setup.Length -gt 300MB) { throw "Installer is over the 300 MB upload limit." }
$authenticode = Get-AuthenticodeSignature $setup.FullName
if ($authenticode.Status -eq 'Valid') {
    Write-Host "Code signed by: $($authenticode.SignerCertificate.Subject)"
} elseif (Test-Path (Join-Path $Secrets 'signing.json')) {
    throw "signing.json is set up but the installer is not validly signed ($($authenticode.Status))"
}

$appimage = $null
if ($BuildLinux) {
    $appimage = Get-ChildItem $LinuxOut -Filter "*_${Version}_*.AppImage" -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $appimage) { $appimage = Get-ChildItem $LinuxOut -Filter "*${Version}*.AppImage" -ErrorAction SilentlyContinue | Select-Object -First 1 }
    $appimageSig = if ($appimage) { Get-Item "$($appimage.FullName).sig" -ErrorAction SilentlyContinue }
    if (-not $appimage -or -not $appimageSig) { throw "Linux AppImage for $Version or its .sig not found in $LinuxOut" }
    Write-Host "Linux AppImage: $($appimage.Name) ($([math]::Round($appimage.Length / 1MB, 1)) MB)"
    if ($appimage.Length -gt 300MB) { throw "AppImage is over the 300 MB upload limit." }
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
    # read the bytes first: -InFile opens the file in a way the antivirus sometimes refuses for fresh .png files
    Invoke-RestMethod -Method Put -Uri $url -ContentType $Type -Body ([IO.File]::ReadAllBytes($Path)) `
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
