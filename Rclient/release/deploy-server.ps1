# Deploys the Solar server (Rclient\server: rclient, rclient-release, shared, vps) to the VPS and restarts it.
# Needs SSH access as root with this PC's key. Settings and secrets stay on the VPS in /etc/solar/*.env.
# Usage: .\deploy-server.ps1
param([string]$Server = 'root@181.215.60.96')
$ErrorActionPreference = 'Stop'
$src = Join-Path $PSScriptRoot '..\server'
$tgz = Join-Path ([IO.Path]::GetTempPath()) 'solar-server.tgz'

& (Join-Path $env:SystemRoot 'System32\tar.exe') -czf $tgz -C $src rclient rclient-release shared vps
if ($LASTEXITCODE) { throw "tar failed" }
scp -q $tgz "${Server}:/tmp/solar-server.tgz"
if ($LASTEXITCODE) { throw "upload failed" }
$remote = @'
rm -rf /opt/solar/rclient /opt/solar/rclient-release /opt/solar/shared /opt/solar/vps
tar xzf /tmp/solar-server.tgz -C /opt/solar && rm /tmp/solar-server.tgz
chown -R solar:solar /opt/solar
cp /opt/solar/vps/solar@.service /etc/systemd/system/ && systemctl daemon-reload
cp /opt/solar/vps/Caddyfile /etc/caddy/Caddyfile && caddy validate --config /etc/caddy/Caddyfile >/dev/null 2>&1 && systemctl reload caddy
cd /opt/solar && sudo -u solar DENO_DIR=/opt/solar/.deno deno cache vps/main.ts rclient/index.ts rclient-release/index.ts
systemctl restart solar@rclient solar@rclient-release
sleep 3; systemctl is-active solar@rclient solar@rclient-release
'@
# one line joined with &&, so it stops at the first failing step (piping a script would carry PowerShell's CR and BOM)
$oneLine = (($remote -split "`r?`n") | Where-Object { $_.Trim() }) -join ' && '
ssh $Server $oneLine
if ($LASTEXITCODE) { throw "deploy failed (exit code $LASTEXITCODE)" }
Remove-Item $tgz
"Deployed the Solar server to $Server"
