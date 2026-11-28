<#
  Ships a Solar mod fix without a launcher release.

  Running launchers check mods/mods.json in the update bucket on start. If it lists a jar for one of their Minecraft
  versions that was published after the jars bundled in that launcher, they download it, check its SHA-256 and the
  manifest's signature (same key as launcher updates), and install it (OneLauncher-src\packages\oneclient_app\src\solar_mods.rs).

  Usage:
      & "...\Rclient\release\publish-mods.ps1"                          # build all jars, publish all of them
      & "...\Rclient\release\publish-mods.ps1" -Versions 1.21.11,26.3   # only these versions
      & "...\Rclient\release\publish-mods.ps1" -Remove 26.3             # withdraw a hot-fix (back to the bundled jar)
      -SkipBuild    use the jars already in Rclient\dist\builds
      -DryRun       write the signed manifest + jars to a local folder instead of uploading (see -PublicBase)
      -PublicBase   base URL the jar links point to (default: the real bucket's mods/ folder); for local tests with -DryRun
      -Yes          don't ask before uploading

  Needs %USERPROFILE%\.rclient-release: updater.key + updater.password (signing), release.token (upload).
  The last published manifest is kept in %USERPROFILE%\.rclient-release\mods-published.json, and the script stops if
  the one in the bucket is different from it (somebody else published, or the bucket was changed).
#>
param(
    [string[]]$Versions,
    [string[]]$Remove = @(),
    [switch]$SkipBuild,
    [switch]$DryRun,
    [string]$PublicBase,
    [switch]$Yes
)
$ErrorActionPreference = 'Stop'

$All = '1.8.9', '1.9.4', '1.10.2', '1.11.2', '1.12.2', '1.21.1', '1.21.10', '1.21.11', '26.1.2', '26.2', '26.3'
$Secrets   = Join-Path $env:USERPROFILE '.rclient-release'
$KeyFile   = Join-Path $Secrets 'updater.key'
$PassFile  = Join-Path $Secrets 'updater.password'
$TokenFile = Join-Path $Secrets 'release.token'
$Published = Join-Path $Secrets 'mods-published.json'
$Project   = 'ovuqtzkvkpfdubvoejvx'
$Bucket    = 'rclient-updates'
$BucketUrl = "https://$Project.supabase.co/storage/v1/object/public/$Bucket"
$Release   = "https://$Project.supabase.co/functions/v1/rclient-release"
$Builds    = Resolve-Path "$PSScriptRoot\..\dist\builds" -ErrorAction SilentlyContinue
$Out       = Join-Path $PSScriptRoot "..\dist\mods-publish"
$env:Path  = "$env:USERPROFILE\.cargo\bin;$env:Path"
if (-not $PublicBase) { $PublicBase = "$BucketUrl/mods" }
$PublicBase = $PublicBase.TrimEnd('/')

if (-not $Versions) { $Versions = if ($Remove.Count) { @() } else { $All } }
foreach ($v in @($Versions) + @($Remove)) { if ($All -notcontains $v) { throw "Unknown Minecraft version $v (known: $($All -join ', '))" } }
foreach ($f in $KeyFile, $PassFile) { if (-not (Test-Path $f)) { throw "Missing $f" } }
if (-not $DryRun -and -not (Test-Path $TokenFile)) { throw "Missing $TokenFile" }

if ($Versions.Count -and -not $SkipBuild) { & "$PSScriptRoot\build-mods.ps1" }
$Builds = Resolve-Path "$PSScriptRoot\..\dist\builds"

# current manifest payload (the bucket's, checked against what this PC published last)
function Get-Payload([string]$json) {
    $signed = $json | ConvertFrom-Json
    return [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($signed.payload))
}
$current = $null
if (-not $DryRun) {
    try {
        $remote = Invoke-WebRequest -UseBasicParsing -Uri "$BucketUrl/mods/mods.json" -Headers @{ 'Cache-Control' = 'no-cache' }
        $current = Get-Payload ([Text.Encoding]::UTF8.GetString($remote.RawContentStream.ToArray()))
    } catch {
        if ($_.Exception.Response -and [int]$_.Exception.Response.StatusCode -in 400, 404) { $current = $null } else { throw }
    }
    if ($current -and (Test-Path $Published)) {
        $mine = [IO.File]::ReadAllText($Published)
        if ($mine -ne $current) { throw "mods/mods.json in the bucket is not the one this PC published last ($Published). Check it before publishing over it." }
    } elseif ($current) {
        Write-Warning "No local copy of the last published manifest; building on the one in the bucket."
    }
}
$mods = [ordered]@{}
if ($current) {
    $parsed = $current | ConvertFrom-Json
    foreach ($p in $parsed.mods.PSObject.Properties) { $mods[$p.Name] = $p.Value }
}

# new entries
$now = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
$uploads = @()
foreach ($mc in $Versions) {
    $jar = Join-Path $Builds "rclient-$mc.jar"
    if (-not (Test-Path $jar)) { throw "Missing $jar (build it first or drop -SkipBuild)" }
    $sha = (Get-FileHash $jar -Algorithm SHA256).Hash.ToLower()
    $name = "mods/rclient-$mc-$($sha.Substring(0, 12)).jar"
    $mods[$mc] = [ordered]@{ url = "$PublicBase/rclient-$mc-$($sha.Substring(0, 12)).jar"; sha256 = $sha; size = (Get-Item $jar).Length; published = $now }
    $uploads += , @($jar, $name)
}
foreach ($mc in $Remove) { $mods.Remove($mc) }

# sorted, compact payload
$sorted = [ordered]@{}
foreach ($k in ($mods.Keys | Sort-Object)) {
    $e = $mods[$k]
    $sorted[$k] = [ordered]@{ url = [string]$e.url; sha256 = [string]$e.sha256; size = [long]$e.size; published = [long]$e.published }
}
$payload = (@{ mods = $sorted } | ConvertTo-Json -Depth 5 -Compress)

# sign (cargo-packager format, same key as launcher updates)
New-Item -ItemType Directory -Force $Out | Out-Null
$payloadFile = Join-Path $Out 'payload.json'
[IO.File]::WriteAllText($payloadFile, $payload, (New-Object Text.UTF8Encoding $false))
Remove-Item "$payloadFile.sig" -ErrorAction SilentlyContinue
$env:CARGO_PACKAGER_SIGN_PRIVATE_KEY = [IO.File]::ReadAllText($KeyFile).Trim()
$env:CARGO_PACKAGER_SIGN_PRIVATE_KEY_PASSWORD = [IO.File]::ReadAllText($PassFile).Trim()
try {
    $old = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
    & cargo packager signer sign $payloadFile 2>&1 | ForEach-Object { "$_" } | Out-Host
    $ErrorActionPreference = $old
    if ($LASTEXITCODE) { throw "Signing failed (exit code $LASTEXITCODE)" }
} finally {
    Remove-Item Env:CARGO_PACKAGER_SIGN_PRIVATE_KEY, Env:CARGO_PACKAGER_SIGN_PRIVATE_KEY_PASSWORD -ErrorAction SilentlyContinue
}
$signature = [IO.File]::ReadAllText("$payloadFile.sig").Trim()
$manifestFile = Join-Path $Out 'mods.json'
$manifest = [ordered]@{ payload = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($payload)); signature = $signature }
[IO.File]::WriteAllText($manifestFile, ($manifest | ConvertTo-Json), (New-Object Text.UTF8Encoding $false))

Write-Host ""
Write-Host "Manifest:"
foreach ($k in $sorted.Keys) { Write-Host ("  {0,-8} {1}  {2} KB  published {3}" -f $k, $sorted[$k].sha256.Substring(0, 12), [math]::Round($sorted[$k].size / 1KB), [DateTimeOffset]::FromUnixTimeSeconds($sorted[$k].published).ToString('yyyy-MM-dd HH:mm')) }
if ($Remove.Count) { Write-Host "  withdrawn: $($Remove -join ', ')" }

if ($DryRun) {
    # a folder that looks like the bucket's mods/ folder, for: python -m http.server 8765 --directory <it>
    foreach ($u in $uploads) { Copy-Item $u[0] (Join-Path $Out (Split-Path $u[1] -Leaf)) -Force }
    Write-Host ""
    Write-Host "Dry run, nothing uploaded. Folder: $((Resolve-Path $Out).Path)"
    return
}

if (-not $Yes) {
    $answer = Read-Host "Upload $($uploads.Count) jar(s) and the manifest to everyone? (y/N)"
    if ($answer -ne 'y') { Write-Host "Cancelled, nothing uploaded."; return }
}

$token = [IO.File]::ReadAllText($TokenFile).Trim()
$names = @($uploads | ForEach-Object { $_[1] }) + @('mods/mods.json')
$signed = Invoke-RestMethod -Method Post -Uri $Release -Headers @{ 'X-Release-Token' = $token } `
    -ContentType 'application/json' -Body (@{ files = $names } | ConvertTo-Json)
function Send-File([string]$Path, [string]$Name, [string]$Type, [string]$Cache) {
    $url = $signed.urls.$Name
    if (-not $url) { throw "No upload URL for $Name" }
    Invoke-RestMethod -Method Put -Uri $url -ContentType $Type -InFile $Path -Headers @{ 'x-upsert' = 'true'; 'cache-control' = $Cache } | Out-Null
    Write-Host "Uploaded $Name"
}
# jars first (immutable names), the manifest last, after everything it points to is there
foreach ($u in $uploads) { Send-File $u[0] $u[1] 'application/java-archive' 'public, max-age=31536000, immutable' }
Send-File $manifestFile 'mods/mods.json' 'application/json' 'no-cache'
[IO.File]::WriteAllText($Published, $payload, (New-Object Text.UTF8Encoding $false))
Write-Host ""
Write-Host "Published. Launchers pick it up the next time they start."
