# Solar Music Player: reads what Windows' media controls (SMTC) say is playing and sends it to the game as one JSON
# line per second; reads commands (toggle, next, prev, quit) from stdin. Started by dev.rclient.media.MediaSession.
# No account or API key: every player that shows up in the Windows volume flyout (Spotify, browsers, ...) works.
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
Add-Type -AssemblyName System.Runtime.WindowsRuntime
Add-Type -AssemblyName System.Drawing
$asTask = [System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
    $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'
} | Select-Object -First 1
function Await($op, [Type]$type) {
    $t = $asTask.MakeGenericMethod($type).Invoke($null, @($op))
    if (-not $t.Wait(3000)) { return $null }
    $t.Result
}
$null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
$null = [Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType = WindowsRuntime]
$asStream = [System.IO.WindowsRuntimeStreamExtensions].GetMethod('AsStreamForRead', [Type[]]@([Windows.Storage.Streams.IInputStream]))
$mgrType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]
$mgr = Await ($mgrType::RequestAsync()) $mgrType
$onlySpotify = $args -contains '-spotify'
$lastKey = $null
$stdin = New-Object System.IO.StreamReader ([Console]::OpenStandardInput()), ([System.Text.Encoding]::UTF8)
$read = $stdin.ReadLineAsync()

function Pick() {
    $sessions = @($mgr.GetSessions())
    $spotify = $sessions | Where-Object { $_.SourceAppUserModelId -like '*Spotify*' } | Select-Object -First 1
    if ($spotify) { return $spotify }
    if ($onlySpotify) { return $null }
    $cur = $mgr.GetCurrentSession()
    if ($cur) { return $cur }
    $sessions | Select-Object -First 1
}

function Cover($props) {
    if ($null -eq $props.Thumbnail) { return '' }
    $s = Await ($props.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])
    if ($null -eq $s) { return '' }
    $net = $asStream.Invoke($null, @($s))
    $img = [System.Drawing.Image]::FromStream($net)
    $bmp = New-Object System.Drawing.Bitmap 96, 96
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    # crop the middle square (browser thumbnails are wide)
    $side = [Math]::Min($img.Width, $img.Height)
    $src = New-Object System.Drawing.Rectangle ([int](($img.Width - $side) / 2)), ([int](($img.Height - $side) / 2)), $side, $side
    $g.DrawImage($img, (New-Object System.Drawing.Rectangle 0, 0, 96, 96), $src, [System.Drawing.GraphicsUnit]::Pixel)
    $ms = New-Object System.IO.MemoryStream
    $bmp.Save($ms, [System.Drawing.Imaging.ImageFormat]::Png)
    $g.Dispose(); $bmp.Dispose(); $img.Dispose(); $net.Dispose()
    [Convert]::ToBase64String($ms.ToArray())
}

while ($true) {
    $cmd = $null
    if ($read.IsCompleted) {
        $cmd = $read.Result
        if ($null -eq $cmd -or $cmd -eq 'quit') { break }
        $read = $stdin.ReadLineAsync()
    }
    try {
        $s = Pick
        if ($cmd -and $s) {
            switch ($cmd) {
                'toggle' { $null = Await ($s.TryTogglePlayPauseAsync()) ([bool]) }
                'next' { $null = Await ($s.TrySkipNextAsync()) ([bool]) }
                'prev' { $null = Await ($s.TrySkipPreviousAsync()) ([bool]) }
            }
            Start-Sleep -Milliseconds 250
            $s = Pick
        }
        if ($null -eq $s) {
            [Console]::Out.WriteLine('{"playing":false,"title":""}')
        } else {
            $p = Await ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $tl = $s.GetTimelineProperties()
            $info = $s.GetPlaybackInfo()
            $key = "$($s.SourceAppUserModelId)|$($p.Title)|$($p.Artist)|$($p.AlbumTitle)"
            $art = $null
            if ($key -ne $lastKey) {
                $art = ''
                try { $art = Cover $p } catch { $art = '' }
                $lastKey = $key
            }
            $pos = $tl.Position.TotalMilliseconds
            $playing = $info.PlaybackStatus -eq [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionPlaybackStatus]::Playing
            if ($playing -and $tl.LastUpdatedTime.Year -gt 2000) {
                $pos += ([DateTimeOffset]::Now - $tl.LastUpdatedTime).TotalMilliseconds
            }
            $o = [ordered]@{
                app = $s.SourceAppUserModelId; title = $p.Title; artist = $p.Artist; album = $p.AlbumTitle
                playing = $playing; position = [long]$pos; duration = [long]$tl.EndTime.TotalMilliseconds
            }
            if ($null -ne $art) { $o.art = $art }
            [Console]::Out.WriteLine(($o | ConvertTo-Json -Compress))
        }
    } catch {
        [Console]::Out.WriteLine((@{ error = "$($_.Exception.Message)" } | ConvertTo-Json -Compress))
    }
    [Console]::Out.Flush()
    for ($i = 0; $i -lt 10 -and -not $read.IsCompleted; $i++) { Start-Sleep -Milliseconds 100 }
}
