param([int]$ParentPid, [string]$ArtDir)

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

function Emit($value) {
	[Console]::Out.WriteLine(($value | ConvertTo-Json -Compress))
	[Console]::Out.Flush()
}

try {
	Add-Type -AssemblyName System.Runtime.WindowsRuntime
	$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
		$_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'
	})[0]
	[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime] | Out-Null
	[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties, Windows.Media.Control, ContentType = WindowsRuntime] | Out-Null
	[Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType = WindowsRuntime] | Out-Null
} catch {
	Emit ([ordered]@{ state = 'unavailable'; message = 'Media controls need Windows 10 or newer' })
	exit
}

function Await($operation, [Type]$type) {
	$task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
	$task.Wait(-1) | Out-Null
	$task.Result
}

$manager = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
$lastKey = ''
$artFile = ''
$artTries = 0

while ($true) {
	if (-not (Get-Process -Id $ParentPid -ErrorAction SilentlyContinue)) {
		exit
	}
	try {
		$session = $null
		foreach ($candidate in $manager.GetSessions()) {
			if ($candidate.SourceAppUserModelId -like '*Spotify*') {
				$session = $candidate
				break
			}
		}
		if ($null -eq $session) {
			$session = $manager.GetCurrentSession()
		}
		if ($null -eq $session) {
			Emit ([ordered]@{ state = 'idle' })
		} else {
			$props = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
			$timeline = $session.GetTimelineProperties()
			$playback = $session.GetPlaybackInfo()
			$key = "$($props.Artist)|$($props.Title)"
			if ($key -ne $lastKey) {
				$lastKey = $key
				$artFile = ''
				$artTries = 0
			}
			if ($artFile -eq '' -and $artTries -lt 6 -and $null -ne $props.Thumbnail) {
				$artTries++
				try {
					$stream = Await ($props.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])
					$source = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($stream)
					$path = Join-Path $ArtDir ('art-' + [Guid]::NewGuid().ToString('N') + '.img')
					$target = [System.IO.File]::Create($path)
					$source.CopyTo($target)
					$target.Close()
					$source.Close()
					$artFile = $path
				} catch {
					$artFile = ''
				}
			}
			Emit ([ordered]@{
				state = 'ok'
				app = $session.SourceAppUserModelId
				title = $props.Title
				artist = $props.Artist
				album = $props.AlbumTitle
				position = [long]$timeline.Position.TotalMilliseconds
				duration = [long]$timeline.EndTime.TotalMilliseconds
				updated = $timeline.LastUpdatedTime.ToUnixTimeMilliseconds()
				playing = ($playback.PlaybackStatus.ToString() -eq 'Playing')
				art = $artFile
			})
		}
	} catch {
		Emit ([ordered]@{ state = 'error'; message = $_.Exception.Message })
	}
	Start-Sleep -Milliseconds 400
}
