param(
    [Parameter(Mandatory = $true)][string]$RunLabel,
    [Parameter(Mandatory = $true)][ValidateSet('SaverOnUnplugged', 'NormalUnplugged', 'Charging')][string]$ExpectedPowerMode,
    [string]$DeviceSerial,
    [string]$TargetApk = 'captures/m2/baseline-c714396/app.nimbule.m0bench-installed.apk',
    [string]$TestApk = 'macrobenchmark/build/outputs/apk/m0Bench/macrobenchmark-m0Bench.apk',
    [string]$TestClass = 'app.nimbule.benchmark.NimbuleStartupBenchmark',
    [Parameter(Mandatory = $true)]
    [ValidateSet('warmStartupCompilationNone', 'warmStartupDefaultCompilation', 'hotStartupCompilationNone', 'coldStartupCompilationNone')]
    [string]$TestMethod
)

$ErrorActionPreference = 'Stop'
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
Set-Location $repoRoot

function Invoke-AdbText([string[]]$Arguments) {
    $text = & adb -s $script:serial @Arguments 2>&1 | Out-String
    if ($LASTEXITCODE -ne 0) { throw "adb $($Arguments -join ' ') failed: $text" }
    return $text.Trim()
}

function Get-DeviceSnapshot {
    $batteryText = Invoke-AdbText @('shell', 'dumpsys', 'battery')
    $powerText = Invoke-AdbText @('shell', 'dumpsys', 'power')
    $settingText = Invoke-AdbText @('shell', 'settings', 'get', 'global', 'low_power')
    $battery = [ordered]@{}
    foreach ($key in @('level', 'temperature', 'voltage', 'Charge counter', 'USB powered', 'AC powered', 'Wireless powered', 'status')) {
        $match = [regex]::Match($batteryText, "(?m)^\s*$([regex]::Escape($key)):\s*(.+)$")
        if ($match.Success) { $battery[$key] = $match.Groups[1].Value.Trim() }
    }
    $modeMatch = [regex]::Match($powerText, '(?im)Battery saver is currently:\s*(ON|OFF)')
    if (-not $modeMatch.Success) { throw 'Could not determine Battery Saver state from dumpsys power.' }
    [pscustomobject]@{
        battery = $battery
        batterySaver = $modeMatch.Groups[1].Value.ToUpperInvariant()
        lowPowerSetting = $settingText
    }
}

function Get-ObservedPowerMode([object]$Snapshot) {
    $sourceKeys = @('USB powered', 'AC powered', 'Wireless powered')
    $missing = @($sourceKeys | Where-Object { -not $Snapshot.battery.Contains($_) })
    if ($missing.Count -gt 0) { throw "Cannot verify external power state; dumpsys battery omitted: $($missing -join ', ')." }
    $activeSources = @($sourceKeys | Where-Object { [string]$Snapshot.battery[$_] -match '^(?i:true|1)$' })
    [pscustomobject]@{
        batterySaver = $Snapshot.batterySaver
        externallyPowered = ($activeSources.Count -gt 0)
        activePowerSources = $activeSources
        batteryStatus = [string]$Snapshot.battery['status']
    }
}

function Get-ExpectedPowerMode([string]$Mode) {
    switch ($Mode) {
        'SaverOnUnplugged' { return [pscustomobject]@{ batterySaver = 'ON'; externallyPowered = $false } }
        'NormalUnplugged' { return [pscustomobject]@{ batterySaver = 'OFF'; externallyPowered = $false } }
        'Charging' { return [pscustomobject]@{ batterySaver = 'OFF'; externallyPowered = $true } }
        default { throw "Unsupported power mode: $Mode" }
    }
}

function Test-PowerMode([object]$Observed, [object]$Expected) {
    return $Observed.batterySaver -eq $Expected.batterySaver -and
        $Observed.externallyPowered -eq $Expected.externallyPowered
}

function Get-RemoteSha256([string]$PackageName) {
    $paths = Invoke-AdbText @('shell', 'pm', 'path', $PackageName)
    $baseLine = ($paths -split "`r?`n" | Where-Object { $_ -match '^package:.+/base\.apk$' } | Select-Object -First 1)
    if (-not $baseLine) { throw "No base APK found for installed package $PackageName." }
    $remotePath = $baseLine -replace '^package:', ''
    $hashOutput = Invoke-AdbText @('shell', 'sha256sum', $remotePath)
    $match = [regex]::Match($hashOutput, '(?i)^([0-9a-f]{64})\s+')
    if (-not $match.Success) { throw "Could not parse installed APK SHA-256 for ${PackageName}: $hashOutput" }
    return $match.Groups[1].Value.ToUpperInvariant()
}

foreach ($path in @($TargetApk, $TestApk)) {
    if (-not (Test-Path -LiteralPath $path -PathType Leaf)) { throw "Required APK not found: $path" }
}

$deviceList = @(& adb devices | Select-String '\sdevice$')
if ($LASTEXITCODE -ne 0) { throw 'Could not query adb devices.' }
if (-not $DeviceSerial) {
    if ($deviceList.Count -ne 1) { throw "Pass -DeviceSerial when exactly one authorized ADB device is not present (found $($deviceList.Count))." }
    $script:serial = ($deviceList[0].Line.Trim() -split '\s+')[0]
} else {
    $script:serial = $DeviceSerial
    if (-not ($deviceList | Where-Object { $_.Line -match "^$([regex]::Escape($DeviceSerial))\s+device$" })) {
        throw "Requested ADB device is not in the authorized device state: $DeviceSerial"
    }
}

$targetPath = (Resolve-Path -LiteralPath $TargetApk).Path
$testPath = (Resolve-Path -LiteralPath $TestApk).Path
$targetHash = (Get-FileHash -LiteralPath $targetPath -Algorithm SHA256).Hash
$testHash = (Get-FileHash -LiteralPath $testPath -Algorithm SHA256).Hash
$installedTargetHash = Get-RemoteSha256 'app.nimbule.m0bench'
$installedTestHash = Get-RemoteSha256 'app.nimbule.benchmark'
if ($installedTargetHash -ne $targetHash) { throw "Installed M0Bench hash does not match requested target APK. Install with adb install -r first. Expected $targetHash; installed $installedTargetHash." }
if ($installedTestHash -ne $testHash) { throw "Installed Macrobenchmark APK hash does not match requested test APK. Install the matching test APK first. Expected $testHash; installed $installedTestHash." }

$snapshotBefore = Get-DeviceSnapshot
$batteryLevel = [int]$snapshotBefore.battery['level']
if ($batteryLevel -lt 25) { throw "Macrobenchmark requires battery >=25%; device is at $batteryLevel%. Charge first. Low-battery suppression is intentionally not used." }
$expectedPowerState = Get-ExpectedPowerMode $ExpectedPowerMode
$powerModeBefore = Get-ObservedPowerMode $snapshotBefore
if (-not (Test-PowerMode $powerModeBefore $expectedPowerState)) {
    throw "Observed power state is Battery Saver $($powerModeBefore.batterySaver), externally powered=$($powerModeBefore.externallyPowered) [$($powerModeBefore.activePowerSources -join ',')]; expected $ExpectedPowerMode. No measurement was started."
}

$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$safeLabel = $RunLabel -replace '[^A-Za-z0-9._-]', '-'
$runDir = Join-Path $repoRoot "captures/m3/runs/$stamp-$safeLabel"
New-Item -ItemType Directory -Force -Path $runDir | Out-Null
$logPath = Join-Path $runDir 'startup-macrobenchmark.log'
$targetForceStoppedBeforeRun = $false
if ($TestMethod -eq 'coldStartupCompilationNone') {
    # Startup cold-start preparation only; no data is cleared and only M0Bench is affected.
    Invoke-AdbText @('shell', 'am', 'force-stop', 'app.nimbule.m0bench') | Out-Null
    $targetForceStoppedBeforeRun = $true
}
$startedAt = (Get-Date).ToString('o')
$classSelector = "$TestClass#$TestMethod"
$rawOutput = & adb -s $script:serial shell am instrument -w -e class $classSelector -e androidx.benchmark.dropShaders.enable false app.nimbule.benchmark/androidx.test.runner.AndroidJUnitRunner 2>&1 | Tee-Object -FilePath $logPath | Out-String
$instrumentationExitCode = $LASTEXITCODE
$snapshotAfter = Get-DeviceSnapshot
$powerModeAfter = Get-ObservedPowerMode $snapshotAfter
$powerModeStable = (Test-PowerMode $powerModeBefore $expectedPowerState) -and (Test-PowerMode $powerModeAfter $expectedPowerState)
$passed = $rawOutput -match '(?im)^OK\s+\(\d+\s+tests?\)' -or $rawOutput -match '(?im)^Tests run:\s*\d+,\s*Failures:\s*0'
$failed = $rawOutput -match '(?im)^FAILURES!!!' -or $rawOutput -match '(?im)^INSTRUMENTATION_FAILED:' -or $rawOutput -match '(?im)^Tests run:\s*\d+,\s*Failures:\s*[1-9]'
$traceMatches = [regex]::Matches($rawOutput, '(?m)INSTRUMENTATION_STATUS: additionalTestOutputFile_[^=\r\n]*=(/storage/emulated/0/[^\s]+?\.perfetto-trace)')
$tracePaths = @($traceMatches | ForEach-Object { $_.Groups[1].Value } | Select-Object -Unique)
$traceDirectory = Join-Path $runDir 'traces'
$pulledTraceCount = 0
$tracePullErrors = @()
if ($tracePaths.Count -gt 0) {
    New-Item -ItemType Directory -Force -Path $traceDirectory | Out-Null
    foreach ($remoteTrace in $tracePaths) {
        $localTrace = Join-Path $traceDirectory ([IO.Path]::GetFileName($remoteTrace))
        $pullOutput = & adb -s $script:serial pull $remoteTrace $localTrace 2>&1 | Out-String
        if ($LASTEXITCODE -eq 0) { $pulledTraceCount++ } else { $tracePullErrors += $remoteTrace }
    }
}
$traceCaptureComplete = $tracePaths.Count -gt 0 -and $pulledTraceCount -eq $tracePaths.Count
$result = if ($passed -and -not $failed -and $instrumentationExitCode -eq 0 -and $traceCaptureComplete -and $powerModeStable) { 'passed' } else { 'failed_or_incomplete' }
$manifest = [ordered]@{
    schema = 'nimbule-m3-startup-run/v1'
    runLabel = $RunLabel
    capturedAtStartLocal = $startedAt
    capturedAtEndLocal = (Get-Date).ToString('o')
    gitCommit = (& git rev-parse HEAD).Trim()
    targetPackage = 'app.nimbule.m0bench'
    targetApkSha256 = $targetHash
    installedTargetApkSha256 = $installedTargetHash
    testPackage = 'app.nimbule.benchmark'
    testApkSha256 = $testHash
    installedTestApkSha256 = $installedTestHash
    testClass = $TestClass
    testMethod = $TestMethod
    targetForceStoppedBeforeRun = $targetForceStoppedBeforeRun
    instrumentationArguments = @{ 'androidx.benchmark.dropShaders.enable' = 'false' }
    expectedPowerMode = $ExpectedPowerMode
    powerModeBefore = $powerModeBefore
    powerModeAfter = $powerModeAfter
    powerModeStable = $powerModeStable
    before = $snapshotBefore
    after = $snapshotAfter
    instrumentationExitCode = $instrumentationExitCode
    result = $result
    rawLog = 'startup-macrobenchmark.log'
    reportedTraceCount = $tracePaths.Count
    pulledTraceCount = $pulledTraceCount
    traceCaptureComplete = $traceCaptureComplete
    tracePullFailures = $tracePullErrors
    deviceSerialRecorded = $false
    lowBatteryErrorsSuppressed = $false
}
$manifest | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath (Join-Path $runDir 'run-manifest.json') -Encoding utf8
Write-Output (Join-Path $runDir 'run-manifest.json')
if ($result -ne 'passed') { throw "Macrobenchmark did not pass; inspect $logPath. Result: $result" }
