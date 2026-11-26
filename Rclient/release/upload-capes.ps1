# Uploads the cape textures (Rclient\cosmetics\capes\*.png) to the public update bucket as capes/<id>.png,
# where the launcher's Wardrobe preview loads them from. Run again after regenerating the capes.
$ErrorActionPreference = 'Stop'
$token = [IO.File]::ReadAllText((Join-Path $env:USERPROFILE '.rclient-release\release.token')).Trim()
$files = Get-ChildItem "$PSScriptRoot\..\cosmetics\capes" -Filter *.png
$names = @($files | ForEach-Object { "capes/$($_.Name)" })
$signed = Invoke-RestMethod -Method Post -Uri 'https://ovuqtzkvkpfdubvoejvx.supabase.co/functions/v1/rclient-release' `
    -Headers @{ 'X-Release-Token' = $token } -ContentType 'application/json' -Body (@{ files = $names } | ConvertTo-Json)
foreach ($f in $files) {
    $url = $signed.urls."capes/$($f.Name)"
    Invoke-RestMethod -Method Put -Uri $url -ContentType 'image/png' -InFile $f.FullName -Headers @{ 'x-upsert' = 'true'; 'cache-control' = 'no-cache' } | Out-Null
    "uploaded capes/$($f.Name)"
}
