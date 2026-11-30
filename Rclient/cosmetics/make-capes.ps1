# Solar Client capes: 8 sun-themed pixel designs (64x32 vanilla cape layout; elytra uses the same texture).
#   capes\<id>.png     -> mod (assets/rclient/textures/capes/)
#   previews\<id>.png  -> launcher Wardrobe + website (front face x12)
# Note: PowerShell variable names ignore case, so colours use long names (never $y/$Y style pairs).
param([string]$Out = $PSScriptRoot)
Add-Type -AssemblyName System.Drawing

function Rgb([string]$hex) { [System.Drawing.ColorTranslator]::FromHtml($hex) }
function Mix($ca, $cb, [double]$t) {
    $t = [Math]::Max(0.0, [Math]::Min(1.0, [double]$t))
    [System.Drawing.Color]::FromArgb(255, [int]($ca.R + ($cb.R - $ca.R) * $t), [int]($ca.G + ($cb.G - $ca.G) * $t), [int]($ca.B + ($cb.B - $ca.B) * $t))
}

# Face is 10 x 16 (fx 0..9, fy 0..15). Each design is a function (fx, fy) -> Color.
$designs = [ordered]@{}

$designs.classic = {   # Sunset over water
    param($fx, $fy)
    $skyTop = Rgb '#1B0B33'; $skyMid = Rgb '#7A1F5C'; $skyLow = Rgb '#FF7A1A'
    $sunCol = Rgb '#FFD23F'; $sunRim = Rgb '#FFF1A8'; $sea = Rgb '#140A24'; $glint = Rgb '#FFB534'
    $dx = $fx - 4.5; $dy = $fy - 9.5
    if ($fy -le 9) {
        $d = [Math]::Sqrt($dx * $dx + $dy * $dy)
        if ($d -le 2.9) { return $(if ($d -le 2.0) { $sunCol } else { $sunRim }) }
        if ($fy -le 4) { return Mix $skyTop $skyMid ($fy / 4.0) }
        return Mix $skyMid $skyLow (($fy - 4) / 5.0)
    }
    # water with a broken reflection of the sun
    $w = 3.2 - ($fy - 10) * 0.45
    if ([Math]::Abs($dx) -le $w -and (($fy + [int]($fx / 2)) % 2 -eq 0)) { return Mix $glint $sea (($fy - 10) / 7.0) }
    return Mix (Rgb '#2B1240') $sea (($fy - 10) / 5.0)
}

$designs.bronze = {    # Dawn: copper sunrise
    param($fx, $fy)
    $top = Rgb '#2A1408'; $bottom = Rgb '#D8843A'; $sunCol = Rgb '#FFC27A'; $ray = Rgb '#E8A05A'
    $dx = $fx - 4.5; $dy = $fy - 13.0
    $d = [Math]::Sqrt($dx * $dx + $dy * $dy)
    if ($fy -ge 13) { return Mix (Rgb '#5A2E12') (Rgb '#2A1408') (($fy - 13) / 3.0) }
    if ($d -le 3.4) { return $sunCol }
    $ang = [Math]::Atan2(-$dy, $dx) * 180 / [Math]::PI
    if ($d -le 9 -and ([int](($ang + 90) / 18) % 2 -eq 0) -and $d -ge 4.5) { return Mix $ray (Mix $top $bottom ($fy / 13.0)) ($d / 12.0) }
    return Mix $top $bottom ($fy / 13.0)
}

$designs.silver = {    # Moonlight: crescent + stars
    param($fx, $fy)
    $top = Rgb '#070B1E'; $low = Rgb '#2B3A66'; $moon = Rgb '#E8EEF8'; $star = Rgb '#FFFFFF'
    $d1 = [Math]::Sqrt(($fx - 4.2) * ($fx - 4.2) + ($fy - 5.5) * ($fy - 5.5))
    $d2 = [Math]::Sqrt(($fx - 5.9) * ($fx - 5.9) + ($fy - 4.6) * ($fy - 4.6))
    if ($d1 -le 3.4 -and $d2 -gt 2.9) { return $moon }
    if ($d1 -le 4.2 -and $d2 -gt 3.4) { return Mix $moon (Mix $top $low ($fy / 15.0)) 0.7 }
    $stars = @(@(1, 1), @(8, 2), @(2, 8), @(7, 10), @(4, 13), @(9, 14), @(1, 12))
    foreach ($s in $stars) { if ($s[0] -eq $fx -and $s[1] -eq $fy) { return $star } }
    return Mix $top $low ($fy / 15.0)
}

$designs.gold = {      # Solar Flare: radiant sun
    param($fx, $fy)
    $core = Rgb '#FFFBE0'; $mid = Rgb '#FFC400'; $edge = Rgb '#B35A00'
    $dx = $fx - 4.5; $dy = $fy - 6.5
    $d = [Math]::Sqrt($dx * $dx + $dy * $dy)
    $ang = [Math]::Atan2($dy, $dx) * 180 / [Math]::PI
    if ($d -le 1.6) { return $core }
    if ($d -le 3.0) { return Mix $core $mid (($d - 1.6) / 1.4) }
    $beam = (([int](($ang + 180) / 22.5)) % 2 -eq 0)
    $base = Mix $mid $edge (($d - 3) / 9.0)
    if ($beam) { return Mix (Rgb '#FFE066') $base (($d - 3) / 10.0) }
    return $base
}

$designs.reaper = {    # Eclipse: black sun with a burning corona
    param($fx, $fy)
    $space = Rgb '#050307'; $blood = Rgb '#3A0610'
    $dx = $fx - 4.5; $dy = $fy - 6.0
    $d = [Math]::Sqrt($dx * $dx + $dy * $dy)
    $ang = [Math]::Atan2($dy, $dx) * 180 / [Math]::PI
    if ($d -le 2.6) { return Rgb '#000000' }
    if ($d -le 3.5) { return Rgb '#FFE9A0' }
    if ($d -le 4.6) { return Rgb '#FF9A1A' }
    $spike = ([Math]::Abs((($ang + 360) % 45) - 22.5) -lt 4) -and $d -le 6.6
    if ($spike) { return Rgb '#C2410C' }
    return Mix $space $blood (($fy - 8) / 8.0)
}

$designs.legend = {    # Supernova
    param($fx, $fy)
    $void = Rgb '#04020F'; $nebula = Rgb '#4C1D95'; $pink = Rgb '#DB2777'
    $dx = $fx - 4.5; $dy = $fy - 7.0
    $d = [Math]::Sqrt($dx * $dx + $dy * $dy)
    if ($d -le 1.0) { return Rgb '#FFFFFF' }
    if (($fx -eq 4 -or $fx -eq 5) -and [Math]::Abs($dy) -le 6) { return Mix (Rgb '#FFF3B0') $void ([Math]::Abs($dy) / 6.5) }
    if (($fy -eq 7) -and [Math]::Abs($dx) -le 5) { return Mix (Rgb '#FFF3B0') $void ([Math]::Abs($dx) / 5.5) }
    if ($d -le 2.6) { return Rgb '#FFC400' }
    if ([Math]::Abs([Math]::Abs($dx) - [Math]::Abs($dy)) -lt 0.6 -and $d -le 4.2) { return Rgb '#FF7AB6' }
    $stars = @(@(0, 2), @(9, 1), @(1, 13), @(8, 12), @(9, 6), @(0, 9))
    foreach ($s in $stars) { if ($s[0] -eq $fx -and $s[1] -eq $fy) { return Rgb '#E9D5FF' } }
    $neb = [Math]::Max(0, 1 - [Math]::Abs($fy - 12) / 4.0) * (0.5 + 0.5 * [Math]::Sin($fx * 1.3))
    return Mix (Mix $void $nebula $neb) $pink ($neb * 0.3)
}

$designs.recruiter = { # Twin Suns over the dunes
    param($fx, $fy)
    $skyTop = Rgb '#FFE6A3'; $skyLow = Rgb '#FF8A3D'; $dune = Rgb '#B4531F'; $duneDark = Rgb '#7A3312'
    $d1 = [Math]::Sqrt(($fx - 3.0) * ($fx - 3.0) + ($fy - 5.0) * ($fy - 5.0))
    $d2 = [Math]::Sqrt(($fx - 7.2) * ($fx - 7.2) + ($fy - 3.0) * ($fy - 3.0))
    if ($d1 -le 2.2) { return Rgb '#FFF7D6' }
    if ($d2 -le 1.3) { return Rgb '#FFFFFF' }
    $duneLine = 11 + [Math]::Sin(($fx + 1) * 0.7) * 1.3
    if ($fy -ge $duneLine) { return Mix $dune $duneDark (($fy - $duneLine) / 4.0) }
    return Mix $skyTop $skyLow ($fy / 11.0)
}

$designs.ambassador = { # Sun Crown
    param($fx, $fy)
    $royal = Rgb '#24093D'; $royalLow = Rgb '#5B1E8A'; $gold = Rgb '#FFC400'; $goldLight = Rgb '#FFE680'
    if ($fx -eq 0 -or $fx -eq 9) { return Rgb '#B38600' }
    $dx = $fx - 4.5; $dy = $fy - 7.0
    $d = [Math]::Sqrt($dx * $dx + $dy * $dy)
    if ($d -le 2.0) { return $goldLight }
    if ($d -le 2.8) { return $gold }
    $ang = [Math]::Atan2(-$dy, $dx) * 180 / [Math]::PI
    if ($dy -lt 0 -and $d -le 5.2 -and ([int](($ang + 11.25) / 22.5) % 2 -eq 0)) { return $gold }
    if ($fy -eq 13 -and $fx -ge 2 -and $fx -le 7) { return $gold }
    return Mix $royal $royalLow ($fy / 15.0)
}

# ---------- Cosmetics Store capes (bought with Solar coins) ----------

$designs.aurora = {     # Aurora: green/violet curtains of light over a dark sky
    param($fx, $fy)
    $night = Rgb '#050A1C'; $green = Rgb '#3DFFB0'; $violet = Rgb '#A04DFF'
    $wave = 5.0 + 2.2 * [Math]::Sin(($fx + 1) * 0.9) + $fx * 0.25
    $dist = [Math]::Abs($fy - $wave)
    if ($dist -le 3.5) {
        $glow = Mix $green $violet ($fy / 15.0)
        return Mix $glow $night ($dist / 3.5)
    }
    if (($fx * 7 + $fy * 3) % 23 -eq 0) { return Rgb '#FFFFFF' }
    return Mix $night (Rgb '#0E1838') ($fy / 15.0)
}

$designs.ember = {      # Ember: glowing coals rising from the bottom
    param($fx, $fy)
    $soot = Rgb '#0B0605'; $coal = Rgb '#3A0D05'; $hot = Rgb '#FF5A12'; $bright = Rgb '#FFC23A'
    $heat = ($fy / 15.0) + 0.25 * [Math]::Sin($fx * 1.7 + $fy * 0.6)
    if ($fy -ge 11 -and (($fx + $fy) % 3 -ne 0)) { return Mix $hot $bright (($fy - 11) / 4.0) }
    if ((($fx * 5 + $fy * 11) % 17) -eq 0) { return $bright }
    return Mix $soot $coal $heat
}

$designs.ocean = {      # Ocean Tide: layered blue waves with white crests
    param($fx, $fy)
    $deep = Rgb '#04173A'; $sea = Rgb '#0B5FA8'; $foam = Rgb '#DFF6FF'
    $band = ($fy + [Math]::Round(1.2 * [Math]::Sin($fx * 1.1))) % 4
    if ($band -eq 0 -and $fy -ge 3) { return $foam }
    return Mix $sea $deep ($fy / 15.0)
}

$designs.nebula = {     # Nebula: purple and pink star cloud
    param($fx, $fy)
    $space = Rgb '#090414'; $purple = Rgb '#6A1FB5'; $pink = Rgb '#FF5FC8'
    $dx = $fx - 4.5; $dy = $fy - 7.5
    $d = [Math]::Sqrt($dx * $dx * 1.6 + $dy * $dy * 0.7)
    $swirl = 0.5 + 0.5 * [Math]::Sin([Math]::Atan2($dy, $dx) * 3 + $d)
    if ((($fx * 13 + $fy * 7) % 19) -eq 0) { return Rgb '#FFFFFF' }
    if ($d -le 6.0) { return Mix (Mix $pink $purple $swirl) $space ($d / 6.0) }
    return $space
}

$designs.sakura = {     # Sakura: cherry blossoms on soft pink
    param($fx, $fy)
    $petalBg = Rgb '#FFD3E6'; $deeper = Rgb '#F28AB8'; $flower = Rgb '#FFFFFF'; $centre = Rgb '#E2457F'; $branch = Rgb '#5A2B1E'
    $flowers = @(@(2, 3), @(7, 5), @(3, 10), @(7, 12))
    foreach ($f in $flowers) {
        $ddx = $fx - $f[0]; $ddy = $fy - $f[1]
        if ($ddx -eq 0 -and $ddy -eq 0) { return $centre }
        if ([Math]::Abs($ddx) + [Math]::Abs($ddy) -eq 1) { return $flower }
    }
    if ($fy -eq [int](13 - $fx * 1.2) -and $fx -le 9) { return $branch }
    return Mix $petalBg $deeper ($fy / 15.0)
}

$designs.obsidian = {   # Obsidian: dark glass with a gold edge
    param($fx, $fy)
    $glass = Rgb '#0E0A16'; $sheen = Rgb '#3B2A5C'; $gold = Rgb '#FFC400'
    if ($fx -eq 0 -or $fx -eq 9 -or $fy -eq 0 -or $fy -eq 15) { return $gold }
    if (($fx + $fy) % 7 -eq 0) { return Mix $sheen $glass 0.3 }
    return Mix $glass $sheen ((($fx * 3 + $fy * 5) % 11) / 22.0)
}

# ---------- Corrupted Universe community event (unlocked for everyone as the community plays on corruptedmc.lol) ----------

$designs.cu_rift = {    # Corrupted Rift: a glitching purple crack through black
    param($fx, $fy)
    $void = Rgb '#07030D'; $deep = Rgb '#3E0F6B'; $purple = Rgb '#8B2BE2'; $core = Rgb '#E7B6FF'
    $crack = @(3, 4, 5, 6, 5, 4, 3, 2, 3, 4, 5, 6, 7, 6, 5, 4)[$fy]
    $d = [Math]::Abs($fx - $crack)
    if ($d -eq 0) { return $core }
    if ($d -eq 1) { return $purple }
    if ($d -eq 2) { return $deep }
    # glitch scanlines: broken rows of purple pixels
    if (($fy -eq 4 -or $fy -eq 11) -and (($fx + $fy) % 3 -eq 0)) { return Rgb '#B04DFF' }
    if ((($fx * 7 + $fy * 13) % 23) -eq 0) { return Rgb '#5A1C9A' }
    return Mix $void (Rgb '#14081F') ($fy / 15.0)
}

$designs.cu_core = {    # Corrupted Core: a purple core in the void, corrupted pixels and the CU letters
    param($fx, $fy)
    $void = Rgb '#050208'; $glow = Rgb '#4A0E80'; $mid = Rgb '#A030FF'; $hot = Rgb '#F0C8FF'; $letter = Rgb '#D9A6FF'
    # "CU" in 3x5 pixel letters at the bottom (C at fx 1..3, U at fx 6..8, rows 10..14)
    if ($fy -ge 10 -and $fy -le 14) {
        $r = $fy - 10
        if ($fx -ge 1 -and $fx -le 3 -and ($fx -eq 1 -or $r -eq 0 -or $r -eq 4)) { return $letter }
        if ($fx -ge 6 -and $fx -le 8 -and ($fx -eq 6 -or $fx -eq 8 -or $r -eq 4)) { return $letter }
    }
    $dx = $fx - 4.5; $dy = $fy - 5.0
    $d = [Math]::Sqrt($dx * $dx + $dy * $dy)
    if ($d -le 1.6) { return $hot }
    if ($d -le 2.9) { return $mid }
    if ((($fx * 7 + $fy * 13) % 11) -eq 0) { return Rgb '#C060FF' }    # corrupted pixels
    if ($d -le 4.6) { return Mix $glow $void (($d - 2.9) / 1.7) }
    return $void
}

New-Item -ItemType Directory -Force (Join-Path $Out 'capes'), (Join-Path $Out 'previews') | Out-Null
foreach ($id in $designs.Keys) {
    $paint = $designs[$id]
    $bmp = New-Object System.Drawing.Bitmap 64, 32
    # front (outer) face x1..10 y1..16; back x12..21; edges and top/bottom take the edge colour
    for ($fy = 0; $fy -lt 16; $fy++) {
        for ($fx = 0; $fx -lt 10; $fx++) {
            $col = & $paint $fx $fy
            $bmp.SetPixel(1 + $fx, 1 + $fy, $col)
            $bmp.SetPixel(12 + (9 - $fx), 1 + $fy, (Mix $col ([System.Drawing.Color]::Black) 0.35))
        }
        $bmp.SetPixel(0, 1 + $fy, (& $paint 0 $fy)); $bmp.SetPixel(11, 1 + $fy, (& $paint 9 $fy))
    }
    for ($fx = 0; $fx -lt 10; $fx++) { $bmp.SetPixel(1 + $fx, 0, (& $paint $fx 0)); $bmp.SetPixel(11 + $fx, 0, (& $paint $fx 15)) }
    # elytra (x22..45, y0..21): the design stretched over each wing
    for ($ey = 0; $ey -lt 22; $ey++) { for ($ex = 22; $ex -lt 46; $ex++) {
        $fx = [int](($ex - 22) % 12 * 10 / 12); $fy = [int]($ey * 16 / 22)
        $bmp.SetPixel($ex, $ey, (& $paint $fx $fy)) } }
    $bmp.Save((Join-Path $Out "capes\$id.png"), [System.Drawing.Imaging.ImageFormat]::Png)

    $prev = New-Object System.Drawing.Bitmap 120, 192
    $gfx = [System.Drawing.Graphics]::FromImage($prev)
    $gfx.InterpolationMode = 'NearestNeighbor'; $gfx.PixelOffsetMode = 'Half'
    $gfx.DrawImage($bmp, (New-Object System.Drawing.Rectangle 0, 0, 120, 192), (New-Object System.Drawing.Rectangle 1, 1, 10, 16), 'Pixel')
    $gfx.Dispose()
    $prev.Save((Join-Path $Out "previews\$id.png"), [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose(); $prev.Dispose()
}
"made $($designs.Count) capes"
