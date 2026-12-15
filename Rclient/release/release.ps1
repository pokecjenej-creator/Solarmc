<#
  Solar Client release: builds the launcher, makes the signed installer, and publishes it as an update.

  Usage (PowerShell, from anywhere):
      & "C:\Users\PC\Documents\miencraft client\Rclient\release\release.ps1" -Version 1.0.1 -Notes "What changed"

  Options:
    -SkipBuild        Publish what is already built for that version.
    -Everyone         Release straight to everyone (latest.json + stable links) instead of staging it
                      for Admin -> Updates.
    -NoLinux          Don't build/publish the Linux AppImage.
    -Installer <path> Publish a Windows installer built and code signed by the "Solar Client Windows build"
                      GitHub workflow (SignPath). The updater .sig is made locally. The Windows build is
                      skipped, but the Linux AppImage is still built, so one run can publish both.
    -AppImage <path>  Publish an AppImage you already have instead of building one. <path> is a file, or a
                      folder (the AppImage for this version is picked, else the newest one). Its .sig is
                      looked for next to it (<file>.AppImage.sig); if missing it is made with the updater key.
    -Root <dir>       The OneLauncher-src folder. Default: ..\..\OneLauncher-src relative to this script.
                      If it doesn't exist the script runs standalone: it skips the version bump, changelog,
                      mod build, banner and git tag, and can only publish existing files
                      (-AppImage / -Installer).

  Linux: if WSL has an "Ubuntu" distro (set up once with Rclient\release\linux\setup-linux.sh), the
  AppImage is built there too and published with the same update.

  Secret files in %USERPROFILE%\.rclient-release (keep them backed up, never share them):
    release.token                    always needed; lets this script upload (the server only stores its SHA-256)
    updater.key + updater.password   only needed when a .sig has to be made; running launchers only install
                                     updates signed with it

  What it does:
    1. Sets the launcher version (workspace version in OneLauncher-src\Cargo.toml), writes the changelog
       section (changelog.ps1; -Notes defaults to it) and rebuilds the mod so "What's new" in game shows it.
    2. Builds Rclient.exe and the NSIS installer with cargo-packager (+ the update signature .sig).
       Windows code signing runs automatically when %USERPROFILE%\.rclient-release\signing.json exists
       (Rclient\release\signing\README.md); SolarClient.exe, the installer and its uninstaller are signed.
       Check the setup with: Rclient\release\signing\sign-file.ps1 -Check
    3. Uploads (staged, see the end of the script) to the public "rclient-updates" files on the Solar VPS (api.solarmc.fun):
         SolarClient-<version>-setup.exe         (what the Windows updater downloads)
         SolarClient-<version>-x86_64.AppImage   (what the Linux updater downloads)
         SolarClient-Setup.exe / Rclient-Setup.exe / SolarClient-x86_64.AppImage  (stable links, -Everyone only)
         latest.json                             (uploaded last, -Everyone only; every running launcher checks it)
       A release may contain Windows, Linux or both. A Linux-only release has no Windows entry in latest.json.
#>
param(
    [Parameter(Mandatory)][ValidatePattern('^\d+\.\d+\.\d+$')][string]$Version,
    [string]$Notes = "",
    [switch]$SkipBuild,
    [switch]$Everyone,
    [switch]$NoLinux,
    [string]$Installer = "",
    [string]$AppImage = "",
    [string]$Root = ""
)
$ErrorActionPreference = 'Stop'

# ---------- paths and constants ----------
$Secrets   = Join-Path $env:USERPROFILE '.rclient-release'
$KeyFile   = Join-Path $Secrets 'updater.key'
$TokenFile = Join-Path $Secrets 'release.token'
$PassFile  = Join-Path $Secrets 'updater.password'
$Bucket    = 'rclient-updates'
$Public    = "https://api.solarmc.fun/storage/v1/object/public/$Bucket"
$Release   = "https://release.solarmc.fun/"
$MaxBytes  = 300MB
$env:Path  = "$env:USERPROFILE\.cargo\bin;$env:Path"

if ($Root) {
    if (-not (Test-Path $Root -PathType Container)) { throw "-Root folder not found: $Root" }
    $Root = (Resolve-Path $Root).Path
} else {
    $default = Join-Path $PSScriptRoot '..\..\OneLauncher-src'
    $Root = if (Test-Path $default -PathType Container) { (Resolve-Path $default).Path } else { $null }
}
$Standalone = -not $Root
$RepoDir = if ($Root) { Split-Path $Root -Parent } else { $null }
if ($Standalone) {
    Write-Host "note: OneLauncher-src not found; running standalone (use -Root <dir> to point at it)"
    if (-not $AppImage -and -not $Installer) { throw "Standalone mode needs -AppImage and/or -Installer (nothing to build without the repo)" }
    $Out = Join-Path $env:LOCALAPPDATA "solar-release\$Version"
} else {
    $Out = Join-Path $Root 'packages\oneclient_app\target\rclient\installer'
}
$LinuxOut = Join-Path $Out 'linux'

# the release token is always needed; the updater key only when a .sig has to be made
if (-not (Test-Path $TokenFile)) { throw "Missing $TokenFile" }

# ---------- helpers ----------
# Windows PowerShell treats anything a native tool writes to stderr (cargo warnings, progress)
# as an error under 'Stop', so run native tools with 'Continue' and judge them by exit code.
function Invoke-Tool([string]$What, [scriptblock]$Command) {
    $old = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try { & $Command 2>&1 | ForEach-Object { "$_" } | Out-Host } finally { $ErrorActionPreference = $old }
    if ($LASTEXITCODE) { throw "$What failed (exit code $LASTEXITCODE)" }
}

function Set-SigningEnv {
    if (-not (Test-Path $KeyFile) -or -not (Test-Path $PassFile)) {
        throw "A .sig has to be made but $KeyFile / $PassFile are missing. Put the file's .sig next to it (<file>.sig) to skip signing."
    }
    if (-not (Get-Command cargo -ErrorAction SilentlyContinue)) { throw "cargo (cargo-packager) is needed to make a .sig" }
    $env:CARGO_PACKAGER_SIGN_PRIVATE_KEY = [IO.File]::ReadAllText($KeyFile).Trim()
    # (an empty value would delete the variable in PowerShell, so the key has a real password)
    $env:CARGO_PACKAGER_SIGN_PRIVATE_KEY_PASSWORD = [IO.File]::ReadAllText($PassFile).Trim()
}
function Clear-SigningEnv {
    Remove-Item Env:CARGO_PACKAGER_SIGN_PRIVATE_KEY, Env:CARGO_PACKAGER_SIGN_PRIVATE_KEY_PASSWORD -ErrorAction SilentlyContinue
}

# REST call that shows the HTTP status and the server's message when it fails
function Invoke-Api([string]$Method, [string]$Uri, $Body, [string]$ContentType, [hashtable]$Headers = @{}) {
    try {
        return Invoke-RestMethod -Method $Method -Uri $Uri -Headers $Headers -ContentType $ContentType -Body $Body
    } catch {
        $code = if ($_.Exception.Response) { [int]$_.Exception.Response.StatusCode } else { 0 }
        $msg = $_.ErrorDetails.Message
        if ($code -or $msg) { throw "Server answered HTTP ${code}: $msg" }
        throw "Could not reach the server: $($_.Exception.Message)"
    }
}

function Test-LinuxBuild {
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

# ---------- -Installer: validate the CI-built Windows installer ----------
if ($Installer) {
    if (-not (Test-Path $Installer -PathType Leaf)) { throw "Installer not found: $Installer" }
    if ((Split-Path $Installer -Leaf) -notlike "*_${Version}_*-setup.exe") { throw "$Installer is not the installer for $Version" }
    $Installer = (Resolve-Path $Installer).Path
}
if ($AppImage -and $NoLinux) { throw "-AppImage and -NoLinux cannot be used together" }

# ---------- 1. version ----------
if (-not $Standalone) {
    $cargo = Join-Path $Root 'Cargo.toml'
    $text = [IO.File]::ReadAllText($cargo)
    $re = [regex]'(?m)^version = "[^"]*"'
    if (-not $re.IsMatch($text)) { throw "Could not find the workspace version in $cargo" }
    [IO.File]::WriteAllText($cargo, $re.Replace($text, "version = `"$Version`"", 1))
    Write-Host "Version set to $Version"

    # 1b. changelog: Rclient\CHANGELOG.md gets a section for this version (written from the commits since the
    #     last release unless one is already there); it becomes the update notes when -Notes is empty, and the
    #     mod is rebuilt so the in-game "What's new" screen shows it.
    $generatedNotes = & "$PSScriptRoot\changelog.ps1" -Version $Version
    if (-not $Notes) { $Notes = $generatedNotes }
    # the launcher's Settings -> Changelog is compiled from this copy
    Copy-Item "$PSScriptRoot\..\CHANGELOG.md" "$Root\packages\oneclient_core\CHANGELOG.md" -Force
    if (-not $SkipBuild -and -not $AppImage) {
        # every Solar mod jar, copied into the launcher (version list lives in build-mods.ps1)
        & "$PSScriptRoot\build-mods.ps1" -Bundle
        Write-Host "Mod rebuilt with the changelog and bundled into the launcher"
    }
}

# ---------- 2. build + package ----------
$BuildLinux = if ($NoLinux) { $false } elseif ($AppImage) { $true } elseif ($Standalone) { $false } else { Test-LinuxBuild }
# with -Installer the Windows build is replaced by the CI installer; Linux is still built
$BuildWindows  = (-not $SkipBuild) -and (-not $Installer) -and (-not $Standalone)
$BuildLinuxNow = (-not $SkipBuild) -and $BuildLinux -and (-not $AppImage) -and (-not $Standalone)

$packagerToml = $null
$packagerTomlText = $null
if ($BuildWindows -or $BuildLinuxNow) {
    Push-Location $Root
    try {
        Set-SigningEnv
        if ($BuildWindows) {
            Invoke-Tool 'cargo build' { cargo build --profile rclient -p oneclient_app }
            if (Test-Path $Out) { Remove-Item $Out -Recurse -Force }
            # Windows code signing: cargo-packager runs its sign command on the exe, the uninstaller and the
            # installer. Its command line is split on spaces (no quoting), so it points at a tiny launcher in a
            # path without spaces.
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
            Invoke-Tool 'cargo packager' { cargo packager -p oneclient_app -f nsis --profile rclient --out-dir $Out }
        }
        if ($BuildLinuxNow) {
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
        Clear-SigningEnv
        Pop-Location
    }
}

# ---------- Windows installer built by GitHub Actions ----------
if ($Installer) {
    New-Item -ItemType Directory -Force $Out | Out-Null
    # replace only the old setup files; keep the linux folder
    Get-ChildItem $Out -File -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -like '*-setup.exe' -or $_.Name -like '*-setup.exe.sig' } | Remove-Item -Force
    $copy = Join-Path $Out (Split-Path $Installer -Leaf)
    Copy-Item $Installer $copy
    Set-SigningEnv
    try {
        # the .sig must be made after code signing
        Invoke-Tool 'updater signature' { cargo packager signer sign $copy }
    } finally {
        Clear-SigningEnv
    }
    Write-Host "Using the installer from GitHub Actions: $(Split-Path $Installer -Leaf)"
}

# ---------- -AppImage: use an AppImage you already have ----------
if ($AppImage) {
    if (Test-Path $AppImage -PathType Container) {
        $found = Get-ChildItem $AppImage -Filter "*${Version}*.AppImage" -File | Sort-Object LastWriteTime -Descending | Select-Object -First 1
        if (-not $found) { $found = Get-ChildItem $AppImage -Filter '*.AppImage' -File | Sort-Object LastWriteTime -Descending | Select-Object -First 1 }
        if (-not $found) { throw "No .AppImage found in $AppImage" }
        $AppImage = $found.FullName
    }
    if (-not (Test-Path $AppImage -PathType Leaf)) { throw "AppImage not found: $AppImage" }
    $AppImage = (Resolve-Path $AppImage).Path
    New-Item -ItemType Directory -Force $LinuxOut | Out-Null
    # work on a copy so nothing is written next to your original file
    Get-ChildItem $LinuxOut -File -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -like '*.AppImage' -or $_.Name -like '*.AppImage.sig' } | Remove-Item -Force
    $appCopy = Join-Path $LinuxOut (Split-Path $AppImage -Leaf)
    Copy-Item $AppImage $appCopy
    if (Test-Path "$AppImage.sig") {
        Copy-Item "$AppImage.sig" "$appCopy.sig"
    } else {
        Set-SigningEnv
        try { Invoke-Tool 'updater signature' { cargo packager signer sign $appCopy } } finally { Clear-SigningEnv }
    }
    Write-Host "Using AppImage: $AppImage"
}

# ---------- locate the artifacts ----------
$setup = $null; $sig = $null
if (Test-Path $Out) {
    $setup = Get-ChildItem $Out -Filter "*_${Version}_*-setup.exe" -File -ErrorAction SilentlyContinue | Select-Object -First 1
}
if ($setup) {
    $sig = Get-Item "$($setup.FullName).sig" -ErrorAction SilentlyContinue
    if (-not $sig) { throw "Signature $($setup.FullName).sig not found" }
    Write-Host "Windows installer: $($setup.Name) ($([math]::Round($setup.Length / 1MB, 1)) MB)"
    # the Solar VPS takes uploads up to 300 MB (server/shared/file-storage.ts, Caddyfile)
    if ($setup.Length -gt $MaxBytes) { throw "Installer is over the 300 MB upload limit." }
    $authenticode = Get-AuthenticodeSignature $setup.FullName
    if ($authenticode.Status -eq 'Valid') {
        Write-Host "Code signed by: $($authenticode.SignerCertificate.Subject)"
    } elseif (Test-Path (Join-Path $Secrets 'signing.json')) {
        throw "signing.json is set up but the installer is not validly signed ($($authenticode.Status))"
    }
}

$appimage = $null; $appimageSig = $null
if ($BuildLinux -and (Test-Path $LinuxOut)) {
    if ($AppImage) {
        $appimage = Get-Item $appCopy
    } else {
        $appimage = Get-ChildItem $LinuxOut -Filter "*_${Version}_*.AppImage" -File -ErrorAction SilentlyContinue | Select-Object -First 1
        if (-not $appimage) { $appimage = Get-ChildItem $LinuxOut -Filter "*${Version}*.AppImage" -File -ErrorAction SilentlyContinue | Select-Object -First 1 }
    }
    if ($appimage) {
        $appimageSig = Get-Item "$($appimage.FullName).sig" -ErrorAction SilentlyContinue
        if (-not $appimageSig) { throw "Linux AppImage .sig not found for $($appimage.FullName)" }
        Write-Host "Linux AppImage: $($appimage.Name) ($([math]::Round($appimage.Length / 1MB, 1)) MB)"
        if ($appimage.Length -gt $MaxBytes) { throw "AppImage is over the 300 MB upload limit." }
    } elseif (-not $SkipBuild) {
        throw "Linux AppImage for $Version not found in $LinuxOut"
    }
}

if (-not $setup -and -not $appimage) { throw "Nothing to publish for $Version (no Windows installer, no AppImage)" }
if (-not $setup) { Write-Warning "no Windows installer for $Version; pass -Installer <path> to include one" }

# ---------- 3. manifest ----------
New-Item -ItemType Directory -Force $Out | Out-Null
$versioned = "SolarClient-$Version-setup.exe"
$linuxVersioned = "SolarClient-$Version-x86_64.AppImage"
$manifestPath = Join-Path $Out 'latest.json'
$platforms = [ordered]@{}
if ($setup) {
    $platforms['windows-x86_64'] = [ordered]@{
        url       = "$Public/$versioned"
        signature = [IO.File]::ReadAllText($sig.FullName).Trim()
        format    = 'nsis'
    }
}
if ($appimage) {
    $platforms['linux-x86_64'] = [ordered]@{
        url       = "$Public/$linuxVersioned"
        signature = [IO.File]::ReadAllText($appimageSig.FullName).Trim()
        format    = 'appimage'
    }
}
$manifest = [ordered]@{
    version   = $Version
    notes     = $Notes
    pub_date  = (Get-Date).ToUniversalTime().ToString('yyyy-MM-ddTHH:mm:ssZ')
    platforms = $platforms
}
[IO.File]::WriteAllText($manifestPath, ($manifest | ConvertTo-Json -Depth 5))

# ---------- 4. upload ----------
# Upload only the versioned files. Nobody gets the update yet: it is registered as *staged*, and an admin
# releases it from the launcher (Admin -> Updates) to everyone, admins, a tag (e.g. Beta tester) or one
# player. Releasing to everyone also points latest.json and the stable download links at it.
$token = [IO.File]::ReadAllText($TokenFile).Trim()
# update banner for the automatic news post (made when the release goes out to everyone)
$bannerName = "news/update-$Version.png"
$bannerPath = Join-Path $Out "update-$Version.png"
$bannerScript = Join-Path $PSScriptRoot 'make-banner.py'
if ((Test-Path $bannerScript) -and (Get-Command python -ErrorAction SilentlyContinue)) {
    & python $bannerScript $Version $bannerPath $Notes | Out-Null
}
$hasBanner = Test-Path $bannerPath

$names = @()
if ($setup)     { $names += @($versioned) }
if ($hasBanner) { $names += @($bannerName) }
if ($appimage)  { $names += @($linuxVersioned) }
if ($Everyone) {
    if ($setup)    { $names += @('SolarClient-Setup.exe', 'Rclient-Setup.exe') }
    $names += @('latest.json')
    if ($appimage) { $names += @('SolarClient-x86_64.AppImage') }
}
$signed = Invoke-Api 'Post' $Release (@{ files = $names } | ConvertTo-Json) 'application/json' @{ 'X-Release-Token' = $token }

function Send-File([string]$Path, [string]$Name, [string]$Type) {
    $url = $signed.urls.$Name
    if (-not $url) { throw "No upload URL for $Name" }
    # read the bytes first: -InFile opens the file in a way the antivirus sometimes refuses for fresh .png files
    Invoke-Api 'Put' $url ([IO.File]::ReadAllBytes($Path)) $Type @{ 'x-upsert' = 'true'; 'cache-control' = 'no-cache' } | Out-Null
    Write-Host "Uploaded $Name"
}
if ($setup)     { Send-File $setup.FullName $versioned 'application/octet-stream' }
if ($hasBanner) { Send-File $bannerPath $bannerName 'image/png' }
if ($appimage)  { Send-File $appimage.FullName $linuxVersioned 'application/octet-stream' }
if ($Everyone) {
    if ($setup) {
        Send-File $setup.FullName 'SolarClient-Setup.exe' 'application/octet-stream'
        Send-File $setup.FullName 'Rclient-Setup.exe' 'application/octet-stream'
    }
    if ($appimage) { Send-File $appimage.FullName 'SolarClient-x86_64.AppImage' 'application/octet-stream' }
}

# register the release with the server
$regBody = @{ version = $Version; notes = $Notes; platforms = $platforms; everyone = [bool]$Everyone }
if ($hasBanner) { $regBody.banner = "$Public/$bannerName" }
$register = @{ register = $regBody } | ConvertTo-Json -Depth 6
$reg = Invoke-Api 'Post' $Release ([Text.Encoding]::UTF8.GetBytes($register)) 'application/json' @{ 'X-Release-Token' = $token }
if (-not $reg.ok) { throw "Registering $Version failed: $($reg | ConvertTo-Json -Compress)" }

# latest.json last, after everything it points to is uploaded
if ($Everyone) { Send-File $manifestPath 'latest.json' 'application/json' }

# ---------- 5. tag the release ----------
# mark this release in git, so the next changelog starts from here
if ($RepoDir) {
    & git -C $RepoDir tag -f "launcher-v$Version" 2>$null | Out-Null
    if ($LASTEXITCODE -eq 0) { Write-Host "Tagged launcher-v$Version (push it with: git push origin launcher-v$Version)" }
}

Write-Host ""
if ($Everyone) {
    Write-Host "Released Solar Client $Version to everyone"
    if ($setup)    { Write-Host "  New users download:  $Public/SolarClient-Setup.exe" }
    if ($appimage) { Write-Host "  Linux download:      $Public/SolarClient-x86_64.AppImage" }
} else {
    Write-Host "Staged Solar Client $Version (not released yet)"
    Write-Host "  Release it in the launcher: Admin -> Updates -> $Version -> choose who gets it -> Release"
}
