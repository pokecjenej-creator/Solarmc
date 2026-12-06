# Uploads the cape textures (Rclient\cosmetics\capes\<id>.png) to the public update bucket as capes/<id>.png,
# where the launcher's Wardrobe preview loads them from. Animated capes upload their first frame (<id>.png);
# the frame files (<id>_<n>.png) are only needed by the mod. Run again after regenerating the capes.
$ErrorActionPreference = 'Stop'
$token = [IO.File]::ReadAllText((Join-Path $env:USERPROFILE '.rclient-release\release.token')).Trim()
$files = @(Get-ChildItem "$PSScriptRoot\..\cosmetics\capes" -Filter *.png | Where-Object { $_.BaseName -match '^[a-z_]{1,20}$' })
# the release function signs at most 12 files per request
for ($i = 0; $i -lt $files.Count; $i += 12) {
    $batch = @($files[$i..([Math]::Min($i + 11, $files.Count - 1))])
    $names = @($batch | ForEach-Object { "capes/$($_.Name)" })
    $signed = Invoke-RestMethod -Method Post -Uri 'https://ovuqtzkvkpfdubvoejvx.supabase.co/functions/v1/rclient-release' `
        -Headers @{ 'X-Release-Token' = $token } -ContentType 'application/json' -Body (@{ files = $names } | ConvertTo-Json)
    foreach ($f in $batch) {
        $url = $signed.urls."capes/$($f.Name)"
        Invoke-RestMethod -Method Put -Uri $url -ContentType 'image/png' -Body ([IO.File]::ReadAllBytes($f.FullName)) -Headers @{ 'x-upsert' = 'true'; 'cache-control' = 'no-cache' } | Out-Null
        "uploaded capes/$($f.Name)"
    }
}
