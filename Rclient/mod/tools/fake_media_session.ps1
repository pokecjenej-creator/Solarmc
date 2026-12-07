# Dev only: a silent, muted media session in Windows' media controls (SMTC) with a test title, artist and cover,
# so the Solar Music Player can be tried and game-tested without playing anything out loud.
# Run: powershell -ExecutionPolicy Bypass -File tools/fake_media_session.ps1 [seconds] [cover.png]
param([int]$Seconds = 120, [string]$Cover = "$PSScriptRoot/../src/main/resources/assets/rclient/icon.png")
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Runtime.WindowsRuntime
$null = [Windows.Media.Playback.MediaPlayer, Windows.Media.Playback, ContentType = WindowsRuntime]
$null = [Windows.Media.Core.MediaSource, Windows.Media.Core, ContentType = WindowsRuntime]
$null = [Windows.Storage.StorageFile, Windows.Storage, ContentType = WindowsRuntime]
$null = [Windows.Storage.Streams.RandomAccessStreamReference, Windows.Storage.Streams, ContentType = WindowsRuntime]
$asTask = [System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
    $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'
} | Select-Object -First 1
function Await($op, [Type]$type) { $t = $asTask.MakeGenericMethod($type).Invoke($null, @($op)); $null = $t.Wait(-1); $t.Result }

# a silent 16-bit mono WAV, long enough for the test
$wav = Join-Path $env:TEMP 'solar-silence.wav'
$rate = 8000; $n = $rate * [Math]::Max(10, $Seconds)
$fs = [System.IO.File]::Create($wav); $w = New-Object System.IO.BinaryWriter $fs
$w.Write([Text.Encoding]::ASCII.GetBytes('RIFF')); $w.Write([int](36 + $n * 2)); $w.Write([Text.Encoding]::ASCII.GetBytes('WAVEfmt '))
$w.Write([int]16); $w.Write([int16]1); $w.Write([int16]1); $w.Write([int]$rate); $w.Write([int]($rate * 2)); $w.Write([int16]2); $w.Write([int16]16)
$w.Write([Text.Encoding]::ASCII.GetBytes('data')); $w.Write([int]($n * 2)); $w.Write((New-Object byte[] ($n * 2))); $w.Close()

$file = Await ([Windows.Storage.StorageFile]::GetFileFromPathAsync($wav)) ([Windows.Storage.StorageFile])
$item = New-Object Windows.Media.Playback.MediaPlaybackItem ([Windows.Media.Core.MediaSource]::CreateFromStorageFile($file))
$props = $item.GetDisplayProperties()
$props.Type = [Windows.Media.MediaPlaybackType]::Music
$props.MusicProperties.Title = 'Solar Sunrise'
$props.MusicProperties.Artist = 'Solar Client'
$props.MusicProperties.AlbumTitle = 'Game Test'
$coverFile = Await ([Windows.Storage.StorageFile]::GetFileFromPathAsync((Resolve-Path $Cover).Path)) ([Windows.Storage.StorageFile])
$props.Thumbnail = [Windows.Storage.Streams.RandomAccessStreamReference]::CreateFromFile($coverFile)
$item.ApplyDisplayProperties($props)
$player = New-Object Windows.Media.Playback.MediaPlayer
$player.IsMuted = $true
$player.Source = $item
$player.Play()
Write-Output 'playing'
Start-Sleep -Seconds $Seconds
$player.Dispose()
