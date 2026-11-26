# Builds all Solar Client app icons from the sunset logo (Rclient\cosmetics\solar-logo-source.png):
# PNG sizes, tray icon, and a multi-size icon.ico (PNG entries).
param(
    [string]$Dir = "C:\Users\PC\Documents\miencraft client\OneLauncher-src\packages\oneclient_app\icons",
    [string]$Source = "C:\Users\PC\Documents\miencraft client\Rclient\cosmetics\solar-logo-source.png"
)
Add-Type -AssemblyName System.Drawing
$src = [System.Drawing.Bitmap]::FromFile($Source)

# crop to the visible content so the sun fills the icon
$minX = $src.Width; $minY = $src.Height; $maxX = 0; $maxY = 0
for ($py = 0; $py -lt $src.Height; $py++) { for ($px = 0; $px -lt $src.Width; $px++) {
    if ($src.GetPixel($px, $py).A -gt 20) {
        if ($px -lt $minX) { $minX = $px }; if ($py -lt $minY) { $minY = $py }
        if ($px -gt $maxX) { $maxX = $px }; if ($py -gt $maxY) { $maxY = $py } } } }
$crop = New-Object System.Drawing.Rectangle $minX, $minY, ($maxX - $minX + 1), ($maxY - $minY + 1)

function New-Icon([int]$size) {
    $bmp = New-Object System.Drawing.Bitmap $size, $size
    $gfx = [System.Drawing.Graphics]::FromImage($bmp)
    $gfx.InterpolationMode = 'HighQualityBicubic'; $gfx.PixelOffsetMode = 'HighQuality'; $gfx.SmoothingMode = 'AntiAlias'
    $pad = [Math]::Max(1, [int]($size * 0.04))
    $avail = $size - 2 * $pad
    $scale = [Math]::Min($avail / $crop.Width, $avail / $crop.Height)
    $w = [int]($crop.Width * $scale); $h = [int]($crop.Height * $scale)
    $dest = New-Object System.Drawing.Rectangle ([int](($size - $w) / 2)), ([int](($size - $h) / 2)), $w, $h
    $gfx.DrawImage($src, $dest, $crop, [System.Drawing.GraphicsUnit]::Pixel)
    $gfx.Dispose(); return $bmp
}

$map = @{ '32x32.png' = 32; '64x64.png' = 64; '128x128.png' = 128; '128x128@2x.png' = 256; '512x512.png' = 512; 'icon.png' = 512; 'StoreLogo.png' = 50; 'tray.png' = 64 }
foreach ($k in $map.Keys) { $b = New-Icon $map[$k]; $b.Save((Join-Path $Dir $k), [System.Drawing.Imaging.ImageFormat]::Png); $b.Dispose() }

$sizes = 16, 24, 32, 48, 64, 256
$blobs = foreach ($sz in $sizes) { $b = New-Icon $sz; $ms = New-Object System.IO.MemoryStream; $b.Save($ms, [System.Drawing.Imaging.ImageFormat]::Png); $b.Dispose(); , $ms.ToArray() }
$out = New-Object System.IO.MemoryStream; $wr = New-Object System.IO.BinaryWriter $out
$wr.Write([uint16]0); $wr.Write([uint16]1); $wr.Write([uint16]$sizes.Count)
$offset = 6 + 16 * $sizes.Count
for ($i = 0; $i -lt $sizes.Count; $i++) {
    $sz = $sizes[$i]; $d = if ($sz -ge 256) { 0 } else { $sz }
    $wr.Write([byte]$d); $wr.Write([byte]$d); $wr.Write([byte]0); $wr.Write([byte]0)
    $wr.Write([uint16]1); $wr.Write([uint16]32); $wr.Write([uint32]$blobs[$i].Length); $wr.Write([uint32]$offset)
    $offset += $blobs[$i].Length
}
foreach ($bl in $blobs) { $wr.Write($bl) }
[IO.File]::WriteAllBytes((Join-Path $Dir 'icon.ico'), $out.ToArray())
$src.Dispose()
'icons ok'
