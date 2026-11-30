param(
    [Parameter(Mandatory = $true)][ValidateSet('bus-cycle', 'polaroid-shuffle')][string]$Workload,
    [Parameter(Mandatory = $true)][ValidateRange(1, 200)][int]$Repetitions,
    [ValidateRange(0, 10000)][int]$DelayMs = 500,
    [string]$OutputRoot = 'captures/m1/home-widget-taps'
)

$ErrorActionPreference = 'Stop'
Import-Module (Join-Path $PSScriptRoot 'm1-home-widget-guard.psm1') -Force
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
Set-Location $repoRoot

function Invoke-Adb([string[]]$Arguments) {
    $output = & adb @Arguments 2>&1 | Out-String
    if ($LASTEXITCODE -ne 0) { throw "adb $($Arguments -join ' ') failed: $output" }
    return $output.Trim()
}
function Get-LauncherFocus {
    $line = (Invoke-Adb @('shell','dumpsys','window') -split "`r?`n" | Select-String 'mCurrentFocus' | Select-Object -First 1)
    if (-not $line -or $line.ToString() -notmatch 'com\.miui\.home') {
        throw "Launcher is not foreground; refusing input. Focus: $line"
    }
}
function Get-Target([string]$Id, [int]$Iteration, [string]$Suffix) {
    Get-LauncherFocus
    $remote = "/sdcard/nimbule-m1-hierarchy-$Iteration-$Suffix.xml"
    $local = Join-Path $runDir "hierarchy-$Iteration-$Suffix.xml"
    Invoke-Adb @('shell','uiautomator','dump',$remote) | Out-Null
    Invoke-Adb @('pull',$remote,$local) | Out-Null
    [xml]$hierarchy = Get-Content -LiteralPath $local -Raw
    $node = Get-M1TargetWidgetNode -Hierarchy $hierarchy -ResourceId $Id
    if ($null -eq $node) { throw "Exact benchmark control $Id not visible at $Suffix for interaction $Iteration." }
    $state = $null
    if ($Workload -eq 'bus-cycle') {
        $stateNode = Get-M1TargetWidgetNode -Hierarchy $hierarchy -ResourceId 'app.nimbule.m0bench:id/bus_list'
        if ($null -eq $stateNode -or $stateNode.ContentDescription -notmatch 'Current stop: (Home|Ramwadi|Ma\.Na\.Pa)$') {
            throw "Bus stop state is not exposed by the visible benchmark widget at $Suffix for interaction $Iteration."
        }
        $state = $Matches[1]
    }
    return [pscustomobject]@{ Target = $node; State = $state }
}
function Save-Screenshot([int]$Iteration, [string]$Suffix) {
    $remote = "/sdcard/nimbule-m1-shot-$Iteration-$Suffix.png"
    $local = Join-Path $runDir ("tap-{0:D3}-{1}.png" -f $Iteration,$Suffix)
    Invoke-Adb @('shell','screencap','-p',$remote) | Out-Null
    Invoke-Adb @('pull',$remote,$local) | Out-Null
    return (Get-FileHash -LiteralPath $local -Algorithm SHA256).Hash
}

$deviceLines = @(& adb devices | Select-String '\sdevice$')
if ($LASTEXITCODE -ne 0 -or $deviceLines.Count -ne 1) { throw "Expected exactly one authorized ADB device; found $($deviceLines.Count)." }
$focus = Invoke-Adb @('shell','dumpsys','window')
if ($focus -notmatch 'mCurrentFocus=.*com\.miui\.home') { throw 'MIUI Home must be foreground before starting.' }
$display = Invoke-Adb @('shell','wm','size')
if ($display -notmatch 'Physical size:\s*1080\s*x\s*2460') { throw "Unexpected display geometry: $display" }
$screen = Invoke-Adb @('shell','dumpsys','power')
if ($screen -notmatch 'mWakefulness=Awake') { throw 'Screen is not awake; refusing input.' }
$widgetDump = Invoke-Adb @('shell','dumpsys','appwidget')
$section = (($widgetDump -split 'Widgets:',2)[1] -split 'Hosts:',2)[0]
$benchCount = ([regex]::Matches($section,'cmp:ComponentInfo\{app\.nimbule\.m0bench/app\.nimbule\.widgets\.')).Count
$dailyCount = ([regex]::Matches($section,'cmp:ComponentInfo\{app\.nimbule\.debug/app\.nimbule\.widgets\.')).Count
if ($benchCount -ne 11 -or $dailyCount -ne 5) { throw "Widget inventory changed: benchmark=$benchCount daily=$dailyCount; refusing input." }

$targetId = if ($Workload -eq 'bus-cycle') {'app.nimbule.m0bench:id/bus_cycle'} else {'app.nimbule.m0bench:id/polaroid_shuffle'}
$runDir = Join-Path $repoRoot (Join-Path $OutputRoot ((Get-Date -Format 'yyyyMMdd-HHmmss') + "-$Workload-$Repetitions"))
New-Item -ItemType Directory -Force -Path $runDir | Out-Null
$rows = [Collections.Generic.List[object]]::new()
$resultsPath = Join-Path $runDir 'adb-tap-input-times.csv'
function Save-PartialResults {
    $rows | Export-Csv -LiteralPath $resultsPath -Encoding utf8
}
for ($i = 1; $i -le $Repetitions; $i++) {
    # Capture first, then inspect focus and the exact control immediately before input.
    $beforeHash = Save-Screenshot $i 'before'
    $validationClock = [Diagnostics.Stopwatch]::StartNew()
    $target = Get-Target $targetId $i 'before'
    $validationClock.Stop()
    $tapPoint = Get-M1TapPoint -TargetNode $target.Target -Workload $Workload
    $tapX = $tapPoint.X
    $tapY = $tapPoint.Y
    $tapStrategy = $tapPoint.Strategy
    $tapClock = [Diagnostics.Stopwatch]::StartNew()
    Invoke-Adb @('shell','input','tap',[string]$tapX,[string]$tapY) | Out-Null
    $tapClock.Stop()
    if ($DelayMs -gt 0) { Start-Sleep -Milliseconds $DelayMs }
    try {
        $afterTarget = Get-Target $targetId $i 'after'
    } catch {
        $rows.Add([pscustomobject]@{
            workload=$Workload; iteration=$i; hostTimestamp=(Get-Date).ToString('o')
            adbInputRoundTripMs=[math]::Round($tapClock.Elapsed.TotalMilliseconds,3)
            targetValidationMs=[math]::Round($validationClock.Elapsed.TotalMilliseconds,3)
            resourceId=$targetId; boundsBefore=$target.Target.Bounds; boundsAfter=$null
            stateBefore=$target.State; stateAfter=$null; stateAdvanced=$false
            x=$tapX; y=$tapY; tapStrategy=$tapStrategy; beforeScreenshotSha256=$beforeHash
            afterScreenshotSha256=$null; fullScreenChanged=$null
            targetVerifiedAfterTap=$false; outcome='target-or-launcher-lost-after-input'
        })
        Save-PartialResults
        throw
    }
    $afterHash = Save-Screenshot $i 'after'
    $expectedNext = switch ($target.State) {
        'Home' { 'Ramwadi' }
        'Ramwadi' { 'Ma.Na.Pa' }
        'Ma.Na.Pa' { 'Home' }
        default { $null }
    }
    $stateAdvanced = $null -ne $expectedNext -and $afterTarget.State -eq $expectedNext
    $rows.Add([pscustomobject]@{
        workload=$Workload; iteration=$i; hostTimestamp=(Get-Date).ToString('o')
        adbInputRoundTripMs=[math]::Round($tapClock.Elapsed.TotalMilliseconds,3)
        targetValidationMs=[math]::Round($validationClock.Elapsed.TotalMilliseconds,3)
        resourceId=$targetId; boundsBefore=$target.Target.Bounds; boundsAfter=$afterTarget.Target.Bounds
        stateBefore=$target.State; stateAfter=$afterTarget.State; stateAdvanced=$stateAdvanced
        x=$tapX; y=$tapY; tapStrategy=$tapStrategy; beforeScreenshotSha256=$beforeHash
        afterScreenshotSha256=$afterHash; fullScreenChanged=($beforeHash -ne $afterHash)
        targetVerifiedAfterTap=$true
        outcome=if($Workload -eq 'bus-cycle' -and -not $stateAdvanced){'route-did-not-advance'}else{'target-remained-visible'}
    })
    Save-PartialResults
}
[ordered]@{
    schema='nimbule-m1-home-widget-taps/v2'; capturedAtLocal=(Get-Date).ToString('o')
    workload=$Workload; repetitions=$Repetitions; delayBetweenTapsMs=$DelayMs
    targetPackage='app.nimbule.m0bench'; widgetInstancesBefore=@{m0bench=$benchCount;dailyDebug=$dailyCount}
    targetResourceId=$targetId; dynamicTapPointFromCurrentBounds=$true
    tapStrategy=if($Workload -eq 'polaroid-shuffle'){'visible shuffle glyph within current verified control bounds'}else{'current verified control center'}
    validatedImmediatelyBeforeAndAfterEveryTap=$true; screenshotsPerTap=$true
    screenshotHashChangeIsNotProofOfWidgetCorrectness=$true
    busWidgetStateVerifiedByDynamicAccessibleStopLabel=($Workload -eq 'bus-cycle')
    timingMeaning='ADB input round-trip only; not receiver or visible-update latency. Hierarchy validation overhead is reported separately.'
    resultFile='adb-tap-input-times.csv'
} | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $runDir 'run-manifest.json') -Encoding utf8
Write-Output "Saved guarded interaction evidence to $runDir"
