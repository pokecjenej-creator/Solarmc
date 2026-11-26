# Draws the Solar Client installer graphics (24-bit BMP, as NSIS needs):
#   sidebar.bmp 164x314  - Welcome / Finish pages
#   header.bmp  150x57   - top banner of the other pages
# Style matches the launcher: black to dark-gold gradient, Rclient yellow, logo and LilReaper6's head.
param([string]$Out = "C:\Users\PC\Documents\miencraft client\OneLauncher-src\packages\oneclient_app\distribution\windows")
Add-Type -AssemblyName System.Drawing
New-Item -ItemType Directory -Force $Out | Out-Null

$Y  = [System.Drawing.Color]::FromArgb(255, 255, 196, 0)
$YL = [System.Drawing.Color]::FromArgb(255, 255, 224, 102)
$K  = [System.Drawing.Color]::FromArgb(255, 10, 9, 7)
$Gold = [System.Drawing.Color]::FromArgb(255, 42, 31, 0)
$logo = [System.Drawing.Image]::FromFile("C:\Users\PC\Documents\miencraft client\OneLauncher-src\packages\oneclient_app\icons\512x512.png")
$skin = [System.Drawing.Bitmap]::FromFile("C:\Users\PC\Documents\miencraft client\Rclient\mod\src\main\resources\assets\rclient\textures\skin.png")

function Save-Bmp($bmp, $path) {
    $out = New-Object System.Drawing.Bitmap $bmp.Width, $bmp.Height, ([System.Drawing.Imaging.PixelFormat]::Format24bppRgb)
    $g = [System.Drawing.Graphics]::FromImage($out); $g.DrawImage($bmp, 0, 0, $bmp.Width, $bmp.Height); $g.Dispose()
    $out.Save($path, [System.Drawing.Imaging.ImageFormat]::Bmp); $out.Dispose()
}
function Head($g, [int]$x, [int]$y, [int]$size) {
    $g.InterpolationMode = 'NearestNeighbor'; $g.PixelOffsetMode = 'Half'
    $g.DrawImage($skin, (New-Object System.Drawing.Rectangle $x, $y, $size, $size), (New-Object System.Drawing.Rectangle 8, 8, 8, 8), 'Pixel')
    $g.DrawImage($skin, (New-Object System.Drawing.Rectangle $x, $y, $size, $size), (New-Object System.Drawing.Rectangle 40, 8, 8, 8), 'Pixel')
    $g.InterpolationMode = 'HighQualityBicubic'; $g.PixelOffsetMode = 'Default'
}

# ---- sidebar 164x314 ----
$s = New-Object System.Drawing.Bitmap 164, 314
$g = [System.Drawing.Graphics]::FromImage($s)
$g.SmoothingMode = 'AntiAlias'; $g.TextRenderingHint = 'AntiAliasGridFit'; $g.InterpolationMode = 'HighQualityBicubic'
$rect = New-Object System.Drawing.Rectangle 0, 0, 164, 314
$g.FillRectangle((New-Object System.Drawing.Drawing2D.LinearGradientBrush $rect, $K, $Gold, 90), $rect)
# soft yellow glow behind the logo
$glow = New-Object System.Drawing.Drawing2D.GraphicsPath; $glow.AddEllipse(12, 40, 140, 140)
$pgb = New-Object System.Drawing.Drawing2D.PathGradientBrush $glow
$pgb.CenterColor = [System.Drawing.Color]::FromArgb(70, 255, 196, 0); $pgb.SurroundColors = @([System.Drawing.Color]::FromArgb(0, 255, 196, 0))
$g.FillPath($pgb, $glow)
$g.DrawImage($logo, 42, 70, 80, 80)
$fmt = New-Object System.Drawing.StringFormat; $fmt.Alignment = 'Center'
$g.DrawString('Solar Client', (New-Object System.Drawing.Font 'Segoe UI', 15, ([System.Drawing.FontStyle]::Bold)), (New-Object System.Drawing.SolidBrush $Y), (New-Object System.Drawing.RectangleF 0, 160, 164, 40), $fmt)
$g.DrawString('Minecraft client', (New-Object System.Drawing.Font 'Segoe UI', 9), (New-Object System.Drawing.SolidBrush $YL), (New-Object System.Drawing.RectangleF 0, 196, 164, 20), $fmt)
# player card at the bottom
$g.FillRectangle((New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(150, 0, 0, 0))), 14, 262, 136, 36)
$g.FillRectangle((New-Object System.Drawing.SolidBrush $Y), 14, 262, 3, 36)
Head $g 22 268 24
$g.DrawString('LilReaper6', (New-Object System.Drawing.Font 'Segoe UI', 9, ([System.Drawing.FontStyle]::Bold)), (New-Object System.Drawing.SolidBrush $Y), 52, 266)
$g.DrawString('yellow to black', (New-Object System.Drawing.Font 'Segoe UI', 7), (New-Object System.Drawing.SolidBrush $YL), 52, 281)
# yellow accent stripe on the right edge
$g.FillRectangle((New-Object System.Drawing.SolidBrush $Y), 160, 0, 4, 314)
$g.Dispose()
Save-Bmp $s (Join-Path $Out 'sidebar.bmp')
$s.Save((Join-Path $Out 'sidebar-preview.png'), [System.Drawing.Imaging.ImageFormat]::Png); $s.Dispose()

# ---- header 150x57 ----
$h = New-Object System.Drawing.Bitmap 150, 57
$g = [System.Drawing.Graphics]::FromImage($h)
$g.SmoothingMode = 'AntiAlias'; $g.TextRenderingHint = 'AntiAliasGridFit'; $g.InterpolationMode = 'HighQualityBicubic'
$rect = New-Object System.Drawing.Rectangle 0, 0, 150, 57
$g.FillRectangle((New-Object System.Drawing.Drawing2D.LinearGradientBrush $rect, $K, $Gold, 0), $rect)
$g.DrawImage($logo, 8, 10, 37, 37)
$g.DrawString('Solar Client', (New-Object System.Drawing.Font 'Segoe UI', 11, ([System.Drawing.FontStyle]::Bold)), (New-Object System.Drawing.SolidBrush $Y), 50, 13)
$g.FillRectangle((New-Object System.Drawing.SolidBrush $Y), 0, 54, 150, 3)
$g.Dispose()
Save-Bmp $h (Join-Path $Out 'header.bmp')
$h.Save((Join-Path $Out 'header-preview.png'), [System.Drawing.Imaging.ImageFormat]::Png); $h.Dispose()
$logo.Dispose(); $skin.Dispose()
Get-ChildItem $Out | Select-Object Name, Length
