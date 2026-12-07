# Publishes the launcher's cheat mod rules (Mod Guard) to the VPS. Launchers fetch them before every
# game launch and use them when their "version" is higher than the rules built into the launcher.
# Edit OneLauncher-src\packages\oneclient_core\src\game\mod_guard\rules.json, raise "version", then run this.
# Usage: .\publish-mod-guard.ps1
param([string]$Server = 'root@181.215.60.96')
$ErrorActionPreference = 'Stop'
$rules = Join-Path $PSScriptRoot '..\..\OneLauncher-src\packages\oneclient_core\src\game\mod_guard\rules.json'
$parsed = Get-Content $rules -Raw | ConvertFrom-Json
if (-not $parsed.version -or -not $parsed.signatures) { throw "rules.json has no version or signatures" }

scp -q $rules "${Server}:/tmp/mod-guard.json"
if ($LASTEXITCODE) { throw "upload failed" }
ssh $Server "install -o solar -g solar -m 644 /tmp/mod-guard.json /srv/solar/storage/rclient-updates/mod-guard.json && rm /tmp/mod-guard.json"
if ($LASTEXITCODE) { throw "install failed" }

$live = Invoke-RestMethod 'https://api.solarmc.fun/storage/v1/object/public/rclient-updates/mod-guard.json' -Headers @{ 'Cache-Control' = 'no-cache' }
"Published Mod Guard rules version $($live.version) ($($live.signatures.Count) signatures)"
