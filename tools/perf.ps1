<#
.SYNOPSIS
  Runs six fixed scenarios on the connected device or emulator and saves frame-time numbers.

.DESCRIPTION
  For each scenario: restart the app, drive it with `adb shell input`, reset `dumpsys gfxinfo`, run the
  scenario's actions, then save the 50th / 90th / 95th / 99th percentile frame time and the janky-frame share.
  One result file per scenario goes to tools/perf-results/<date>-<label>-<scenario>.txt, plus a summary file.

  Scenarios
    a  Home face idle for 10 s
    b  Swipe through all three faces, twice
    c  Face -> home screen -> every app -> back to the face
    d  Now Playing lyrics playing for 15 s  (needs "Use sample data" switched ON: hold the top-left corner 3 s)
    e  Toggle six Home tiles, twice
    f  Home screen idle for 10 s

  Measure the `perf` build (not debuggable, R8 on): run once with -Install, or install it yourself with
    gradle --no-daemon :app:installPerf
  The emulator draws with software graphics, so its numbers are only good for before / after comparisons.

.EXAMPLE
  .\tools\perf.ps1 -Label baseline -SampleReady
  .\tools\perf.ps1 -Label final -SampleReady -Only a,f
#>
param(
    [string]$Label = "run",
    [string[]]$Only = @(),
    [switch]$SampleReady,
    [switch]$Install
)

$ErrorActionPreference = "Stop"
$Only = @($Only | ForEach-Object { $_ -split "," } | Where-Object { $_ })   # -File passes "a,b,e" as one string
$pkg = "com.diy.homeview"
$adb = Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe"
$projectRoot = Split-Path -Parent $PSScriptRoot
$outDir = Join-Path $PSScriptRoot "perf-results"
New-Item -ItemType Directory -Force $outDir | Out-Null
$date = Get-Date -Format "yyyy-MM-dd"

# --- Positions in design dp (the 1280 x 800 canvas). Update these when a layout changes. ---
# Home screen dock (premium pass): five 88 dp icons, centres 112 dp apart around x = 640, at y = 697.
$FaceGap = @(640, 200)                      # empty gap between Home face tiles: counts as "tap the face"
$Apps = @(                                  # dock icons: name, x, y
    @("NowPlaying", 416, 697), @("Home", 528, 697), @("Calendar", 640, 697),
    @("Weather", 752, 697), @("Timer", 864, 697)
)
$HomeTiles = @(@(794, 400), @(1102, 400), @(178, 650), @(486, 650), @(794, 650), @(1102, 650))
$InfoMiniPlayer = @(190, 500)               # album art of the Info face's mini player
$NpPlay = @(975, 509)                       # Now Playing play / pause
$NpLyrics = @(721, 509)                     # Now Playing lyrics button

if ($Install) {
    # Needs JDK 17 in JAVA_HOME.
    $gradle = Join-Path $projectRoot "gradlew.bat"
    Push-Location $projectRoot
    & $gradle --no-daemon :app:installPerf
    Pop-Location
}

# --- Screen geometry: map design dp to pixels, including letterbox bars. ---
$sizeLines = (& $adb shell wm size) | Select-String "(\d+)x(\d+)"
$m = [regex]::Match(($sizeLines | Select-Object -Last 1).ToString(), "(\d+)x(\d+)")
$a = [int]$m.Groups[1].Value; $b = [int]$m.Groups[2].Value
$W = [math]::Max($a, $b); $H = [math]::Min($a, $b)   # the app is landscape only
$scale = [math]::Min($W / 1280.0, $H / 800.0)
$offX = ($W - 1280 * $scale) / 2.0
$offY = ($H - 800 * $scale) / 2.0

function Px($x, $y) { @([int]($offX + $x * $scale), [int]($offY + $y * $scale)) }
function Tap($p) { $q = Px $p[0] $p[1]; & $adb shell input tap $q[0] $q[1] | Out-Null }
function Swipe($x1, $y1, $x2, $y2, $ms) {
    $s = Px $x1 $y1; $e = Px $x2 $y2
    & $adb shell input swipe $s[0] $s[1] $e[0] $e[1] $ms | Out-Null
}
function Back { & $adb shell input keyevent KEYCODE_BACK | Out-Null }
function Pause($seconds) { Start-Sleep -Milliseconds ([int]($seconds * 1000)) }

function StartApp {
    & $adb shell am force-stop $pkg | Out-Null
    & $adb shell am start -n "$pkg/.MainActivity" | Out-Null
    Pause 4
}

# The faces are, left to right: Clock, Info, Home. The pager stops at both ends,
# so swiping right three times always lands on Clock, then we swipe left to the one we want.
function GoToFace($index) {
    1..3 | ForEach-Object { Swipe 300 400 1000 400 250; Pause 0.7 }
    if ($index -gt 0) { 1..$index | ForEach-Object { Swipe 1000 400 300 400 250; Pause 0.7 } }
}

function ResetStats { & $adb shell dumpsys gfxinfo $pkg reset | Out-Null }

$results = @()
function Collect($name) {
    $text = (& $adb shell dumpsys gfxinfo $pkg) -join "`n"
    function Get($pattern) { $r = [regex]::Match($text, $pattern); if ($r.Success) { $r.Groups[1].Value } else { "n/a" } }
    $janky = [regex]::Match($text, "Janky frames: (\d+) \(([\d.]+)%\)")
    $row = [pscustomobject]@{
        Scenario = $name
        Frames   = Get "Total frames rendered: (\d+)"
        Janky    = if ($janky.Success) { "$($janky.Groups[1].Value) ($($janky.Groups[2].Value)%)" } else { "n/a" }
        P50_ms   = Get "50th percentile: (\d+)ms"
        P90_ms   = Get "90th percentile: (\d+)ms"
        P95_ms   = Get "95th percentile: (\d+)ms"
        P99_ms   = Get "99th percentile: (\d+)ms"
    }
    $script:results += $row
    $device = (& $adb shell getprop ro.product.model).Trim()
    $header = "label=$Label date=$date device=$device screen=${W}x${H}"
    $body = $row | Format-List | Out-String
    Set-Content -Path (Join-Path $outDir "$date-$Label-$name.txt") -Value ($header + "`r`n" + $body.Trim())
    Write-Host ("  {0,-4} frames={1} janky={2} p50={3}ms p90={4}ms p99={5}ms" -f $name, $row.Frames, $row.Janky, $row.P50_ms, $row.P90_ms, $row.P99_ms)
}

function Want($name) { ($Only.Count -eq 0) -or ($Only -contains $name) }

# --- Scenarios ---
if (Want "a") {
    Write-Host "a: Home face idle 10 s"
    StartApp; GoToFace 2; ResetStats; Pause 10; Collect "a"
}
if (Want "b") {
    Write-Host "b: swipe through the faces, twice"
    StartApp; GoToFace 0; ResetStats
    1..2 | ForEach-Object {
        1..2 | ForEach-Object { Swipe 1000 400 300 400 300; Pause 0.9 }
        1..2 | ForEach-Object { Swipe 300 400 1000 400 300; Pause 0.9 }
    }
    Collect "b"
}
if (Want "c") {
    Write-Host "c: face -> home screen -> every app -> back"
    StartApp; GoToFace 2; ResetStats
    Tap $FaceGap; Pause 2.5
    foreach ($app in $Apps) { Tap @($app[1], $app[2]); Pause 2.5; Back; Pause 1.8 }
    Back; Pause 1.5
    Collect "c"
}
if (Want "d") {
    if (-not $SampleReady) {
        Write-Host "d: skipped (switch 'Use sample data' ON first, then pass -SampleReady)"
    } else {
        Write-Host "d: Now Playing lyrics, sample data, 15 s"
        StartApp; GoToFace 1; Tap $InfoMiniPlayer; Pause 3
        Tap $NpPlay; Pause 0.5; Tap $NpLyrics; Pause 1.5
        ResetStats; Pause 15; Collect "d"
        Back; Pause 1; Back
    }
}
if (Want "e") {
    Write-Host "e: toggle six Home tiles, twice"
    StartApp; GoToFace 2; ResetStats
    1..2 | ForEach-Object { foreach ($t in $HomeTiles) { Tap $t; Pause 0.6 } }
    Pause 1; Collect "e"
}
if (Want "f") {
    Write-Host "f: home screen idle 10 s"
    StartApp; GoToFace 2; Tap $FaceGap; Pause 3; ResetStats; Pause 10; Collect "f"
    Back
}

$summary = Join-Path $outDir "$date-$Label-summary.txt"
Set-Content -Path $summary -Value (($results | Format-Table -AutoSize | Out-String).Trim())
Write-Host "Saved results to $outDir"
