param(
    [Parameter(Mandatory = $true)][ValidateSet('bus-cycle', 'polaroid-shuffle')][string]$Workload,
    [Parameter(Mandatory = $true)][ValidateRange(1, 200)][int]$Repetitions,
    [ValidateRange(0, 10000)][int]$DelayMs = 500,
    [string]$OutputRoot = 'captures/m1/home-widget-taps'
)

$ErrorActionPreference = 'Stop'
$guardModule = Join-Path $PSScriptRoot 'm1-home-widget-guard.psm1'
Import-Module $guardModule -Force
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
Set-Location $repoRoot

$devices = @(& adb devices | Select-String '\sdevice$')
if ($LASTEXITCODE -ne 0 -or $devices.Count -ne 1) {
    throw "Expected exactly one authorized ADB device; found $($devices.Count)."
}

$focus = (& adb shell dumpsys window | Select-String 'mCurrentFocus' | Select-Object -First 1).ToString()
if ($LASTEXITCODE -ne 0 -or $focus -notmatch 'com\.miui\.home') {
    throw "The launcher must be foreground before widget taps. Current focus: $focus"
}
$display = (& adb shell wm size | Select-String 'Physical size:' | Select-Object -First 1).ToString()
if ($LASTEXITCODE -ne 0 -or $display -notmatch '1080\s*x\s*2460') {
    throw "Unexpected device display geometry; expected 1080x2460. Current: $display"
}
$screen = (& adb shell dumpsys power | Select-String 'mWakefulness=' | Select-Object -First 1).ToString()
if ($LASTEXITCODE -ne 0 -or $screen -notmatch 'mWakefulness=Awake') {
    throw "Screen is not confirmed awake; refusing widget taps. Current: $screen"
}

$widgetDump = (& adb shell dumpsys appwidget | Out-String)
if ($LASTEXITCODE -ne 0) { throw 'Could not inspect widget host before tap run.' }
$section = ($widgetDump -split 'Widgets:', 2)[1]
$section = ($section -split 'Hosts:', 2)[0]
$benchCount = ([regex]::Matches($section, 'cmp:ComponentInfo\{app\.nimbule\.m0bench/app\.nimbule\.widgets\.')).Count
$dailyCount = ([regex]::Matches($section, 'cmp:ComponentInfo\{app\.nimbule\.debug/app\.nimbule\.widgets\.')).Count
if ($benchCount -ne 11 -or $dailyCount -ne 5) {
    throw "Unexpected widget inventory before run: M0Bench=$benchCount daily=$dailyCount."
}

# Coordinates are for the visually verified 1080x2460 benchmark home page:
# Bus Line cycle chip center (419,1692), Polaroid shuffle affordance (698,1355).
$point = if ($Workload -eq 'bus-cycle') { @(419, 1692) } else { @(698, 1355) }
$targetResourceId = if ($Workload -eq 'bus-cycle') {
    'app.nimbule.m0bench:id/bus_cycle'
} else {
    'app.nimbule.m0bench:id/polaroid_shuffle'
}
$runDir = Join-Path $repoRoot (Join-Path $OutputRoot ((Get-Date -Format 'yyyyMMdd-HHmmss') + "-$Workload-$Repetitions"))
New-Item -ItemType Directory -Force -Path $runDir | Out-Null

# A home screen can show the daily app's matching widget at the same coordinate.
# Confirm the coordinate is inside a currently visible M0Bench provider node before tapping.
$hierarchyRemote = '/sdcard/nimbule-m1-home-hierarchy.xml'
$hierarchyLocal = Join-Path $runDir 'home-hierarchy.xml'
& adb shell uiautomator dump $hierarchyRemote | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Could not inspect launcher accessibility hierarchy.' }
& adb pull $hierarchyRemote $hierarchyLocal | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Could not retrieve launcher accessibility hierarchy.' }
[xml]$hierarchy = Get-Content -LiteralPath $hierarchyLocal -Raw
$targetVisible = Test-M1TargetWidgetNode -Hierarchy $hierarchy -ResourceId $targetResourceId -X $point[0] -Y $point[1]
if (-not $targetVisible) {
    throw "Refusing to tap ($($point[0]),$($point[1])): expected target control $targetResourceId is not visible at that point."
}

$beforeScreenshot = Join-Path $runDir 'before.png'
& adb shell screencap -p /sdcard/nimbule-m1-before.png | Out-Null
& adb pull /sdcard/nimbule-m1-before.png $beforeScreenshot | Out-Null
$beforeHash = (Get-FileHash -LiteralPath $beforeScreenshot -Algorithm SHA256).Hash
$rows = for ($i = 1; $i -le $Repetitions; $i++) {
    $focus = (& adb shell dumpsys window | Select-String 'mCurrentFocus' | Select-Object -First 1).ToString()
    if ($LASTEXITCODE -ne 0 -or $focus -notmatch 'com\.miui\.home') {
        throw "Stopped before tap $i because the launcher lost focus: $focus"
    }
    $clock = [Diagnostics.Stopwatch]::StartNew()
    & adb shell input tap $point[0] $point[1] | Out-Null
    $exitCode = $LASTEXITCODE
    $clock.Stop()
    if ($exitCode -ne 0) { throw "ADB tap $i failed with exit code $exitCode." }
    [pscustomobject]@{
        workload = $Workload
        iteration = $i
        hostTimestamp = (Get-Date).ToString('o')
        adbInputRoundTripMs = [math]::Round($clock.Elapsed.TotalMilliseconds, 3)
        x = $point[0]
        y = $point[1]
    }
    if ($DelayMs -gt 0 -and $i -lt $Repetitions) { Start-Sleep -Milliseconds $DelayMs }
}
$rows | Export-Csv -LiteralPath (Join-Path $runDir 'adb-tap-input-times.csv') -Encoding utf8
$afterHierarchyRemote = '/sdcard/nimbule-m1-home-hierarchy-after.xml'
$afterHierarchyLocal = Join-Path $runDir 'home-hierarchy-after.xml'
& adb shell uiautomator dump $afterHierarchyRemote | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Could not inspect launcher accessibility hierarchy after tap run.' }
& adb pull $afterHierarchyRemote $afterHierarchyLocal | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Could not retrieve launcher hierarchy after tap run.' }
[xml]$afterHierarchy = Get-Content -LiteralPath $afterHierarchyLocal -Raw
$targetStillVisible = Test-M1TargetWidgetNode -Hierarchy $afterHierarchy -ResourceId $targetResourceId -X $point[0] -Y $point[1]
$afterScreenshot = Join-Path $runDir 'after.png'
& adb shell screencap -p /sdcard/nimbule-m1-after.png | Out-Null
& adb pull /sdcard/nimbule-m1-after.png $afterScreenshot | Out-Null
$afterHash = (Get-FileHash -LiteralPath $afterScreenshot -Algorithm SHA256).Hash
[ordered]@{
    schema = 'nimbule-m1-home-widget-taps/v1'
    capturedAtLocal = (Get-Date).ToString('o')
    workload = $Workload
    repetitions = $Repetitions
    delayBetweenTapsMs = $DelayMs
    screen = ($display -replace '^\s*Physical size:\s*', '').Trim()
    targetPackage = 'app.nimbule.m0bench'
    widgetInstancesBefore = [ordered]@{ m0bench = $benchCount; dailyDebug = $dailyCount }
    coordinatesPx = [ordered]@{ x = $point[0]; y = $point[1] }
    targetWidgetNodeVerified = $true
    targetControlStillVisibleAfterRun = $targetStillVisible
    targetResourceId = $targetResourceId
    beforeScreenshotSha256 = $beforeHash
    afterScreenshotSha256 = $afterHash
    timingMeaning = 'Host adb input command round-trip only; not receiver latency or visible widget-update latency.'
    resultFile = 'adb-tap-input-times.csv'
} | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $runDir 'run-manifest.json') -Encoding utf8
Write-Output "Saved tap input timings to $runDir"
