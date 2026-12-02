param(
    [Parameter(Mandatory = $true)][ValidateSet('bus-cycle', 'polaroid-shuffle')][string]$Workload,
    [Parameter(Mandatory = $true)][ValidateRange(1, 200)][int]$Repetitions,
    [ValidateRange(0, 10000)][int]$DelayMs = 500,
    [ValidateRange(100, 10000)][int]$StateTimeoutMs = 2500,
    [ValidateRange(50, 2000)][int]$StatePollIntervalMs = 250,
    [switch]$SkipScreenshots,
    [string]$DeviceSerial,
    [string]$OutputRoot = 'captures/m1/home-widget-taps'
)

$ErrorActionPreference = 'Stop'
Import-Module (Join-Path $PSScriptRoot 'm1-home-widget-guard.psm1') -Force
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
Set-Location $repoRoot

function Invoke-Adb([string[]]$Arguments) {
    $output = & adb -s $script:deviceSerial @Arguments 2>&1 | Out-String
    if ($LASTEXITCODE -ne 0) { throw "adb $($Arguments -join ' ') failed: $output" }
    return $output.Trim()
}
function Get-LauncherFocus {
    $line = (Invoke-Adb @('shell','dumpsys','window') -split "`r?`n" | Select-String 'mCurrentFocus' | Select-Object -First 1)
    if (-not $line -or $line.ToString() -notmatch 'com\.miui\.home') {
        throw "Launcher is not foreground; refusing input. Focus: $line"
    }
}
function Get-AndroidLayoutElements([object]$Node, [string]$ResourceId) {
    if ($null -eq $Node) { return }
    if ($Node -is [array]) {
        foreach ($child in $Node) { Get-AndroidLayoutElements -Node $child -ResourceId $ResourceId }
        return
    }
    $resourceProperty = $Node.PSObject.Properties['resource-id']
    if ($resourceProperty -and $resourceProperty.Value -eq $ResourceId) { Write-Output $Node }
    foreach ($propertyName in @('content', 'children')) {
        $property = $Node.PSObject.Properties[$propertyName]
        if ($property -and $null -ne $property.Value) {
            Get-AndroidLayoutElements -Node $property.Value -ResourceId $ResourceId
        }
    }
}
function Get-Target([string]$Id, [int]$Iteration, [string]$Suffix) {
    Get-LauncherFocus
    $layoutText = & android layout "--device=$script:deviceSerial" --pretty 2>&1 | Out-String
    if ($LASTEXITCODE -ne 0) { throw "Android CLI layout inspection failed at $Suffix for interaction $Iteration`: $layoutText" }
    try { $layout = $layoutText | ConvertFrom-Json -Depth 100 }
    catch { throw "Android CLI returned invalid layout JSON at $Suffix for interaction $Iteration`: $($_.Exception.Message)" }
    $elements = @(Get-AndroidLayoutElements -Node $layout -ResourceId $Id)
    if ($elements.Count -ne 1) { throw "Expected exactly one visible benchmark control $Id at $Suffix for interaction $Iteration; found $($elements.Count)." }
    $element = $elements[0]
    if ($element.bounds -notmatch '^\[(\d+),(\d+)\]\[(\d+),(\d+)\]$') { throw "Control $Id has invalid bounds at $Suffix for interaction ${Iteration}: $($element.bounds)" }
    $left=[int]$Matches[1]; $top=[int]$Matches[2]; $right=[int]$Matches[3]; $bottom=[int]$Matches[4]
    $node = [pscustomobject]@{
        ResourceId=$Id; Left=$left; Top=$top; Right=$right; Bottom=$bottom
        CenterX=[int](($left+$right)/2); CenterY=[int](($top+$bottom)/2)
        Bounds=$element.bounds; ContentDescription=[string]$element.'content-desc'
    }
    $state = $null
    if ($Workload -eq 'bus-cycle') {
        $stateNodes = @(Get-AndroidLayoutElements -Node $layout -ResourceId 'app.nimbule.m0bench:id/bus_list')
        $stateNode = if ($stateNodes.Count -eq 1) { $stateNodes[0] } else { $null }
        if ($null -eq $stateNode -or $stateNode.'content-desc' -notmatch 'Current stop: (Home|Ramwadi|Ma\.Na\.Pa)$') {
            throw "Bus stop state is not exposed by the visible benchmark widget at $Suffix for interaction $Iteration."
        }
        $state = $Matches[1]
    }
    return [pscustomobject]@{ Target = $node; State = $state }
}
function Get-BusTraceMarkers {
    if ($Workload -ne 'bus-cycle') { return [pscustomobject]@{ Available = $true; Lines = @(); Error = $null } }
    $output = & adb -s $script:deviceSerial shell logcat -d -s NimbuleM1:I 2>&1 | Out-String
    if ($LASTEXITCODE -ne 0) {
        return [pscustomobject]@{ Available = $false; Lines = @(); Error = $output.Trim() }
    }
    return [pscustomobject]@{
        Available = $true
        Lines = @($output -split "`r?`n" | Where-Object { $_ -match 'M1_EVENT event=bus_(cycle|publish|render)' })
        Error = $null
    }
}
function Save-Screenshot([int]$Iteration, [string]$Suffix) {
    if ($SkipScreenshots) { return $null }
    $remote = "/sdcard/nimbule-m1-shot-$Iteration-$Suffix.png"
    $local = Join-Path $runDir ("tap-{0:D3}-{1}.png" -f $Iteration,$Suffix)
    Invoke-Adb @('shell','screencap','-p',$remote) | Out-Null
    Invoke-Adb @('pull',$remote,$local) | Out-Null
    return (Get-FileHash -LiteralPath $local -Algorithm SHA256).Hash
}

$deviceLines = @(& adb devices | Select-String '\sdevice$')
if ($LASTEXITCODE -ne 0) { throw 'Could not query ADB devices.' }
if ($DeviceSerial) {
    if (-not ($deviceLines | Where-Object { $_.Line -match "^$([regex]::Escape($DeviceSerial))\s+device$" })) {
        throw "Requested ADB device is not in the authorized device state: $DeviceSerial"
    }
    $script:deviceSerial = $DeviceSerial
} else {
    if ($deviceLines.Count -ne 1) { throw "Expected one authorized ADB device or pass -DeviceSerial; found $($deviceLines.Count)." }
    $script:deviceSerial = ($deviceLines[0].Line.Trim() -split '\s+')[0]
}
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
$fatalError = $null
function Save-PartialResults {
    $rows | Export-Csv -LiteralPath $resultsPath -Encoding utf8
}
try {
for ($i = 1; $i -le $Repetitions; $i++) {
    # Capture first, then inspect focus and the exact control immediately before input.
    $beforeHash = if ($SkipScreenshots) { $null } else { Save-Screenshot $i 'before' }
    $validationClock = [Diagnostics.Stopwatch]::StartNew()
    $target = Get-Target $targetId $i 'before'
    $validationClock.Stop()
    $expectedNext = switch ($target.State) {
        'Home' { 'Ramwadi' }
        'Ramwadi' { 'Ma.Na.Pa' }
        'Ma.Na.Pa' { 'Home' }
        default { $null }
    }
    $markersBefore = Get-BusTraceMarkers
    $tapPoint = Get-M1TapPoint -TargetNode $target.Target -Workload $Workload
    $tapX = $tapPoint.X
    $tapY = $tapPoint.Y
    $tapStrategy = $tapPoint.Strategy
    $tapClock = [Diagnostics.Stopwatch]::StartNew()
    $inputError = $null
    try {
        Invoke-Adb @('shell','input','tap',[string]$tapX,[string]$tapY) | Out-Null
    } catch {
        $inputError = $_.Exception.Message
    }
    $tapClock.Stop()
    if ($inputError) {
        $markersAfter = Get-BusTraceMarkers
        $traceEvidence = Get-M1BusOperationEvidence -Before $markersBefore.Lines -After $markersAfter.Lines
        $rows.Add([pscustomobject]@{
            workload=$Workload; iteration=$i; hostTimestamp=(Get-Date).ToString('o')
            adbInputRoundTripMs=[math]::Round($tapClock.Elapsed.TotalMilliseconds,3)
            targetValidationMs=[math]::Round($validationClock.Elapsed.TotalMilliseconds,3)
            stateObservationMs=0; stateObservationCount=0; observationError=$null
            resourceId=$targetId; boundsBefore=$target.Target.Bounds; boundsAfter=$null
            stateBefore=$target.State; expectedStateAfter=$expectedNext; stateAfter=$null; stateAdvanced=$false
            x=$tapX; y=$tapY; tapStrategy=$tapStrategy; beforeScreenshotSha256=$beforeHash
            afterScreenshotSha256=$null; fullScreenChanged=$null; targetVerifiedAfterTap=$false
            receiverObserved=$traceEvidence.ReceiverObserved; routeMutationObserved=$traceEvidence.RouteChanged
            publicationCallReturned=$traceEvidence.PublicationReturned; receiverOperationIds=($traceEvidence.OperationIds -join ',')
            diagnosticLogAvailable=($markersBefore.Available -and $markersAfter.Available)
            outcome=(Get-M1BusAttemptOutcome -InputCommandSucceeded:$false -TargetVerified:$false)
            error=$inputError
        })
        Save-PartialResults
        break
    }
    if ($DelayMs -gt 0) { Start-Sleep -Milliseconds $DelayMs }

    $afterTarget = $null
    $observationError = $null
    $targetLost = $false
    $observationFailed = $false
    $observationClock = [Diagnostics.Stopwatch]::StartNew()
    $observationCount = 0
    do {
        try {
            $afterTarget = Get-Target $targetId $i 'after'
            $observationCount++
            $observationError = $null
            $targetLost = $false
            $observationFailed = $false
        } catch {
            $observationError = $_.Exception.Message
            $observationCount++
            if ($observationError -match 'Expected exactly one visible benchmark control') {
                $targetLost = $true
            } elseif ($observationError -match 'Launcher is not foreground') {
                $targetLost = $true
            } else {
                $observationFailed = $true
            }
        }
        if ($Workload -ne 'bus-cycle' -or ($afterTarget -and $afterTarget.State -eq $expectedNext)) { break }
        if ($observationClock.Elapsed.TotalMilliseconds -ge $StateTimeoutMs) { break }
        Start-Sleep -Milliseconds $StatePollIntervalMs
    } while ($observationClock.Elapsed.TotalMilliseconds -lt $StateTimeoutMs)
    $observationClock.Stop()
    $observationTimedOut = $Workload -eq 'bus-cycle' -and
        (-not $afterTarget -or $afterTarget.State -ne $expectedNext) -and
        $observationClock.Elapsed.TotalMilliseconds -ge $StateTimeoutMs
    $markersAfter = Get-BusTraceMarkers
    $traceEvidence = Get-M1BusOperationEvidence -Before $markersBefore.Lines -After $markersAfter.Lines
    $afterHash = if ($null -ne $afterTarget -and -not $SkipScreenshots) { Save-Screenshot $i 'after' } else { $null }
    $targetVerifiedAfter = $null -ne $afterTarget
    $stateAdvanced = $Workload -eq 'bus-cycle' -and $targetVerifiedAfter -and
        $null -ne $expectedNext -and $afterTarget.State -eq $expectedNext
    if ($Workload -eq 'bus-cycle') {
        $outcome = Get-M1BusAttemptOutcome `
            -StateAdvanced:$stateAdvanced `
            -TargetVerified:$targetVerifiedAfter `
            -TargetLost:$targetLost `
            -ObservationFailed:$observationFailed `
            -DiagnosticLogAvailable:($markersBefore.Available -and $markersAfter.Available) `
            -ReceiverObserved:$traceEvidence.ReceiverObserved `
            -RouteChanged:$traceEvidence.RouteChanged `
            -PublicationReturned:$traceEvidence.PublicationReturned
    } elseif ($targetVerifiedAfter) {
        $outcome = 'target-remained-visible'
    } else {
        $outcome = 'launcher-or-target-lost'
    }
    $rows.Add([pscustomobject]@{
        workload=$Workload; iteration=$i; hostTimestamp=(Get-Date).ToString('o')
        adbInputRoundTripMs=[math]::Round($tapClock.Elapsed.TotalMilliseconds,3)
        targetValidationMs=[math]::Round($validationClock.Elapsed.TotalMilliseconds,3)
        stateObservationMs=[math]::Round($observationClock.Elapsed.TotalMilliseconds,3)
        stateObservationCount=$observationCount; observationTimedOut=$observationTimedOut
        observationError=$observationError
        resourceId=$targetId; boundsBefore=$target.Target.Bounds
        boundsAfter=if($afterTarget){$afterTarget.Target.Bounds}else{$null}
        stateBefore=$target.State; expectedStateAfter=$expectedNext
        stateAfter=if($afterTarget){$afterTarget.State}else{$null}; stateAdvanced=$stateAdvanced
        x=$tapX; y=$tapY; tapStrategy=$tapStrategy; beforeScreenshotSha256=$beforeHash
        afterScreenshotSha256=$afterHash
        fullScreenChanged=if($null -ne $beforeHash -and $null -ne $afterHash){$beforeHash -ne $afterHash}else{$null}
        targetVerifiedAfterTap=$targetVerifiedAfter
        receiverObserved=$traceEvidence.ReceiverObserved; routeMutationObserved=$traceEvidence.RouteChanged
        publicationCallReturned=$traceEvidence.PublicationReturned; receiverOperationIds=($traceEvidence.OperationIds -join ',')
        diagnosticLogAvailable=($markersBefore.Available -and $markersAfter.Available)
        outcome=$outcome
    })
    Save-PartialResults
}
} catch {
    $fatalError = $_.Exception.Message
    Save-PartialResults
}
$passedCount = @($rows | Where-Object { $_.outcome -eq 'passed' -or ($Workload -ne 'bus-cycle' -and $_.outcome -eq 'target-remained-visible') }).Count
$failedCount = $rows.Count - $passedCount
[ordered]@{
    schema='nimbule-m1-home-widget-taps/v3'; capturedAtLocal=(Get-Date).ToString('o')
    runStatus=if($fatalError){'interrupted'}elseif($failedCount -gt 0 -or $rows.Count -ne $Repetitions){'failed'}else{'completed'}
    fatalError=$fatalError
    workload=$Workload; repetitions=$Repetitions; delayBetweenTapsMs=$DelayMs
    stateTimeoutMs=$StateTimeoutMs; statePollIntervalMs=$StatePollIntervalMs
    stateObservationCommand='android layout'; observationTimedOutRecordedSeparately=$true
    passed=$passedCount; failed=$failedCount; attempts=$rows.Count
    targetPackage='app.nimbule.m0bench'; widgetInstancesBefore=@{m0bench=$benchCount;dailyDebug=$dailyCount}
    targetResourceId=$targetId; dynamicTapPointFromCurrentBounds=$true
    tapStrategy=if($Workload -eq 'polaroid-shuffle'){'visible shuffle glyph within current verified control bounds'}else{'current verified control center'}
    validatedImmediatelyBeforeAndAfterEveryTap=$true; screenshotsPerTap=(-not $SkipScreenshots)
    screenshotsSkippedForPrivacy=$SkipScreenshots.IsPresent
    screenshotHashChangeIsNotProofOfWidgetCorrectness=$true
    busWidgetStateVerifiedByDynamicAccessibleStopLabel=($Workload -eq 'bus-cycle')
    diagnosticEvidence='M0Bench-only NimbuleM1 bus receiver, route mutation, render and updateAppWidget call-return log markers; no marker means input delivery versus receiver dispatch is unresolved.'
    timingMeaning='ADB input round-trip only; not receiver or visible-update latency. Hierarchy validation overhead is reported separately.'
    resultFile='adb-tap-input-times.csv'
} | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $runDir 'run-manifest.json') -Encoding utf8
Write-Output "Saved guarded interaction evidence to $runDir"
Write-Output "Acceptance summary: status=$(if($fatalError){'interrupted'}elseif($failedCount -gt 0 -or $rows.Count -ne $Repetitions){'failed'}else{'completed'}) passed=$passedCount failed=$failedCount attempts=$($rows.Count) requested=$Repetitions"
if ($fatalError) {
    Write-Error "Guarded $Workload run was interrupted; partial CSV and manifest were preserved: $fatalError"
    exit 1
}
if ($failedCount -gt 0 -or $rows.Count -ne $Repetitions) {
    Write-Error "Guarded $Workload acceptance failed; partial evidence has been preserved."
    exit 1
}
