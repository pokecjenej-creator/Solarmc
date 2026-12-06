# Deploys the "rclient" edge function straight from Rclient\server\rclient (tests left out) with the Supabase CLI.
# First time only: npx supabase login   (opens the browser; the CLI keeps the login)
# Usage: .\deploy-function.ps1            (or -Name rclient-release for the release function)
param([string]$Name = 'rclient')
$ErrorActionPreference = 'Stop'
$project = 'ovuqtzkvkpfdubvoejvx'
$src = Join-Path $PSScriptRoot "..\server\$Name"
if (-not (Test-Path $src)) { throw "No function source at $src" }

# the CLI wants <workdir>\supabase\functions\<name>; build that in a temp folder
$work = Join-Path ([IO.Path]::GetTempPath()) "solar-deploy-$Name"
if (Test-Path $work) { Remove-Item $work -Recurse -Force }
$dest = Join-Path $work "supabase\functions\$Name"
New-Item -ItemType Directory -Force $dest | Out-Null
Get-ChildItem $src -File | Where-Object { $_.Name -notlike '*.test.ts' } | Copy-Item -Destination $dest
"Deploying $Name with: $((Get-ChildItem $dest).Name -join ', ')"

# both functions check their callers themselves (Minecraft token / release token), so no Supabase JWT.
# --yes: running this script is the confirmation (the CLI refuses to prompt when run by an agent)
npx --yes supabase functions deploy $Name --project-ref $project --no-verify-jwt --workdir $work --yes
if ($LASTEXITCODE) { throw "deploy failed (exit code $LASTEXITCODE)" }
Remove-Item $work -Recurse -Force
"Deployed $Name"
