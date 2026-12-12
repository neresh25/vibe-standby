<#
.SYNOPSIS
  Measures the Buds tile on the Home face without touching the screen (no taps, safe on a personal phone).

.DESCRIPTION
  1. "appear": restarts the app (it opens on the last face; leave it on the Home face) and records frames for
     6 s while the tile fades in and the 3D turns.
  2. "idle": records the next 10 s; with nothing moving, very few frames should be drawn.
  Numbers come from `dumpsys gfxinfo`. Use the perf build:  gradle :app:installPerf

.EXAMPLE
  .\tools\buds-perf.ps1 -Label baseline -Serial <adb serial>
#>
param(
    [string]$Label = "run",
    [Parameter(Mandatory = $true)][string]$Serial,
    [string]$Adb = "adb"
)
$pkg = "com.diy.homeview"
function A { & $Adb -s $Serial @args }

function Collect($name) {
    $text = (A shell dumpsys gfxinfo $pkg) -join "`n"
    function Get($p) { $r = [regex]::Match($text, $p); if ($r.Success) { $r.Groups[1].Value } else { "n/a" } }
    $janky = [regex]::Match($text, "Janky frames: (\d+) \(([\d.]+)%\)")
    "{0,-7} frames={1,-4} janky={2,-12} p50={3}ms p90={4}ms p95={5}ms p99={6}ms" -f $name,
        (Get "Total frames rendered: (\d+)"),
        $(if ($janky.Success) { "$($janky.Groups[1].Value) ($($janky.Groups[2].Value)%)" } else { "n/a" }),
        (Get "50th percentile: (\d+)ms"), (Get "90th percentile: (\d+)ms"), (Get "95th percentile: (\d+)ms"), (Get "99th percentile: (\d+)ms")
}

A shell am force-stop $pkg | Out-Null
A logcat -c
A shell am start -n "$pkg/.MainActivity" | Out-Null
Start-Sleep -Milliseconds 300
A shell dumpsys gfxinfo $pkg reset | Out-Null
Start-Sleep -Seconds 6
$r1 = Collect "appear"
A shell dumpsys gfxinfo $pkg reset | Out-Null
Start-Sleep -Seconds 10
$r2 = Collect "idle"
$crash = A logcat -d | Select-String -Pattern "Precondition|Fatal signal|FATAL EXCEPTION" | Select-Object -First 3
"[$Label]"; $r1; $r2
if ($crash) { "CRASH:"; $crash | ForEach-Object { $_.Line } }
