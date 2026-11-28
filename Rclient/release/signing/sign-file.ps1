<#
  Windows code signing for Solar Client (SolarClient.exe, the NSIS installer and its uninstaller).

  release.ps1 hands this script to cargo-packager as its sign command, so every file the packager makes gets signed.
  The settings live outside the repo in %USERPROFILE%\.rclient-release\signing.json (see README.md next to this file):

    { "mode": "trusted-signing",            Microsoft Artifact Signing / Trusted Signing (Azure)
      "endpoint": "https://weu.codesigning.azure.net",
      "account": "<code signing account name>",
      "profile": "<certificate profile name>" }

    { "mode": "thumbprint", "thumbprint": "<SHA-1 of a code signing certificate in the Windows store>" }

    { "mode": "command", "command": "<any tool> ... {file}" }

  Optional for trusted-signing: %USERPROFILE%\.rclient-release\azure.env with AZURE_TENANT_ID / AZURE_CLIENT_ID /
  AZURE_CLIENT_SECRET lines (an app registration with the "Artifact Signing Certificate Profile Signer" role).
  Without it, the Azure login of `az login` is used.

  Usage:  sign-file.ps1 <file>        sign one file (what cargo-packager calls)
          sign-file.ps1 -Check        say whether signing is set up, and test it on a copy of a Windows exe
#>
param(
    [Parameter(Position = 0)][string]$File,
    [switch]$Check
)
$ErrorActionPreference = 'Stop'

$Secrets = Join-Path $env:USERPROFILE '.rclient-release'
$ConfigFile = Join-Path $Secrets 'signing.json'

function Get-SigningConfig {
    if (-not (Test-Path $ConfigFile)) { return $null }
    return Get-Content $ConfigFile -Raw | ConvertFrom-Json
}

function Find-SignTool {
    $kits = 'C:\Program Files (x86)\Windows Kits\10\bin'
    $tool = Get-ChildItem $kits -Directory -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -match '^\d+\.' } | Sort-Object { [version]$_.Name } -Descending |
        ForEach-Object { Join-Path $_.FullName 'x64\signtool.exe' } | Where-Object { Test-Path $_ } | Select-Object -First 1
    if (-not $tool) { throw "signtool.exe not found (install the Windows SDK 'Signing Tools' feature)" }
    return $tool
}

function Find-AzureDlib {
    $candidates = @(
        "$env:LOCALAPPDATA\Microsoft\MicrosoftArtifactSigningClientTools\Azure.CodeSigning.Dlib.dll",
        "$env:LOCALAPPDATA\Microsoft\MicrosoftTrustedSigningClientTools\Azure.CodeSigning.Dlib.dll",
        "$env:ProgramFiles\Microsoft\ArtifactSigningClientTools\Azure.CodeSigning.Dlib.dll"
    )
    $nuget = Get-ChildItem "$env:USERPROFILE\.nuget\packages\microsoft.trusted.signing.client", "$env:USERPROFILE\.nuget\packages\microsoft.artifactsigning.client" `
        -Recurse -Filter Azure.CodeSigning.Dlib.dll -ErrorAction SilentlyContinue | Where-Object { $_.FullName -match '\\x64\\' }
    $found = @($candidates | Where-Object { Test-Path $_ }) + @($nuget | ForEach-Object FullName)
    if (-not $found) {
        throw "Azure.CodeSigning.Dlib.dll not found. Install the client tools: winget install -e --id Microsoft.Azure.ArtifactSigningClientTools"
    }
    return $found[0]
}

function Invoke-Sign([string]$Path) {
    $config = Get-SigningConfig
    if (-not $config) { throw "No $ConfigFile, so nothing can be signed (see Rclient\release\signing\README.md)" }
    $Path = (Resolve-Path $Path).Path
    switch ($config.mode) {
        'trusted-signing' {
            foreach ($k in 'endpoint', 'account', 'profile') { if (-not $config.$k) { throw "signing.json: '$k' is missing" } }
            $envFile = Join-Path $Secrets 'azure.env'
            if (Test-Path $envFile) {
                foreach ($line in Get-Content $envFile) {
                    if ($line -match '^\s*([A-Z_]+)\s*=\s*(.+?)\s*$') { Set-Item "Env:$($Matches[1])" $Matches[2] }
                }
            }
            $metadata = Join-Path ([IO.Path]::GetTempPath()) "solar-signing-metadata-$PID.json"
            @{ Endpoint = $config.endpoint; CodeSigningAccountName = $config.account; CertificateProfileName = $config.profile } |
                ConvertTo-Json | Set-Content $metadata -Encoding ascii
            try {
                & (Find-SignTool) sign /v /fd SHA256 /tr 'http://timestamp.acs.microsoft.com' /td SHA256 /d 'Solar Client' `
                    /dlib (Find-AzureDlib) /dmdf $metadata $Path
                if ($LASTEXITCODE) { throw "signtool failed (exit code $LASTEXITCODE)" }
            } finally { Remove-Item $metadata -ErrorAction SilentlyContinue }
        }
        'thumbprint' {
            if (-not $config.thumbprint) { throw "signing.json: 'thumbprint' is missing" }
            $timestamp = if ($config.timestamp) { $config.timestamp } else { 'http://timestamp.digicert.com' }
            & (Find-SignTool) sign /fd SHA256 /sha1 $config.thumbprint /tr $timestamp /td SHA256 /d 'Solar Client' $Path
            if ($LASTEXITCODE) { throw "signtool failed (exit code $LASTEXITCODE)" }
        }
        'command' {
            if (-not $config.command -or $config.command -notmatch '\{file\}') { throw "signing.json: 'command' must contain {file}" }
            $cmd = $config.command.Replace('{file}', "`"$Path`"")
            & cmd.exe /d /c $cmd
            if ($LASTEXITCODE) { throw "signing command failed (exit code $LASTEXITCODE)" }
        }
        default { throw "signing.json: unknown mode '$($config.mode)' (trusted-signing, thumbprint or command)" }
    }
    $sig = Get-AuthenticodeSignature $Path
    if ($sig.Status -ne 'Valid') { throw "$Path is not validly signed after signing: $($sig.Status) $($sig.StatusMessage)" }
    Write-Host "Signed $(Split-Path $Path -Leaf) as $($sig.SignerCertificate.Subject)"
}

if ($Check) {
    $config = Get-SigningConfig
    if (-not $config) {
        Write-Host "Not set up: $ConfigFile does not exist. Releases are built unsigned."
        Write-Host "See Rclient\release\signing\README.md for what to get and how to fill it in."
        exit 1
    }
    Write-Host "Mode: $($config.mode)"
    Write-Host "signtool: $(Find-SignTool)"
    if ($config.mode -eq 'trusted-signing') { Write-Host "Azure dlib: $(Find-AzureDlib)" }
    # sign a throwaway copy of a small Windows exe to prove the whole chain works
    $test = Join-Path ([IO.Path]::GetTempPath()) "solar-sign-test-$PID.exe"
    Copy-Item "$env:WINDIR\System32\where.exe" $test
    try {
        # (signtool replaces the copy's Microsoft signature with ours)
        Invoke-Sign $test
        Write-Host "Signing works."
    } finally { Remove-Item $test -ErrorAction SilentlyContinue }
    exit 0
}

if (-not $File) { throw "Usage: sign-file.ps1 <file>   or   sign-file.ps1 -Check" }
Invoke-Sign $File
