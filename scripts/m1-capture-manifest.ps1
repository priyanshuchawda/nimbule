param(
    [Parameter(Mandatory = $true)][string]$RunLabel,
    [Parameter(Mandatory = $true)][ValidateSet('None', 'Default', 'Full', 'Partial', 'NotApplicable')][string]$Compilation,
    [Parameter(Mandatory = $true)][ValidateSet('COLD', 'WARM', 'HOT', 'NotApplicable')][string]$StartupMode,
    [Parameter(Mandatory = $true)][int]$Iterations,
    [string[]]$InstrumentationArguments = @(),
    [string]$TargetApk = 'app/build/outputs/apk/m0Bench/app-m0Bench.apk',
    [string]$TestApk = 'macrobenchmark/build/outputs/apk/m0Bench/macrobenchmark-m0Bench.apk',
    [string]$OutputRoot = 'captures/m1'
)

$ErrorActionPreference = 'Stop'
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
Set-Location $repoRoot

function Invoke-AdbText([string[]]$Arguments) {
    $text = & adb @Arguments 2>&1 | Out-String
    if ($LASTEXITCODE -ne 0) { throw "adb $($Arguments -join ' ') failed: $text" }
    return $text.Trim()
}

function Get-RemoteApkHash([string]$PackageName, [string]$TempApk) {
    $paths = Invoke-AdbText @('shell', 'pm', 'path', $PackageName)
    $basePath = ($paths -split "`r?`n" | Where-Object { $_ -match '^package:.+/base\.apk$' } | Select-Object -First 1) -replace '^package:', ''
    if (-not $basePath) { throw "No base APK path for installed package $PackageName" }
    & adb pull $basePath $TempApk | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "Could not pull installed base APK for $PackageName" }
    return (Get-FileHash -LiteralPath $TempApk -Algorithm SHA256).Hash
}

function Get-ApkEntryHashes([string]$ApkPath) {
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $archive = [System.IO.Compression.ZipFile]::OpenRead($ApkPath)
    try {
        $hashes = @{}
        foreach ($entry in $archive.Entries) {
            $stream = $entry.Open()
            try {
                $sha = [System.Security.Cryptography.SHA256]::Create()
                try { $hashes[$entry.FullName] = ([BitConverter]::ToString($sha.ComputeHash($stream)) -replace '-', '') }
                finally { $sha.Dispose() }
            }
            finally { $stream.Dispose() }
        }
        return $hashes
    }
    finally { $archive.Dispose() }
}

function Get-ApkGitRevision([string]$ApkPath) {
    $archive = [System.IO.Compression.ZipFile]::OpenRead($ApkPath)
    try {
        $entry = $archive.GetEntry('META-INF/version-control-info.textproto')
        if (-not $entry) { return $null }
        $stream = $entry.Open()
        try {
            $reader = [System.IO.StreamReader]::new($stream)
            try {
                $content = $reader.ReadToEnd()
                return [regex]::Match($content, 'revision:\s*"([0-9a-f]{40})"').Groups[1].Value
            }
            finally { $reader.Dispose() }
        }
        finally { $stream.Dispose() }
    }
    finally { $archive.Dispose() }
}

$targetPath = Join-Path $repoRoot $TargetApk
$testPath = Join-Path $repoRoot $TestApk
if (-not (Test-Path -LiteralPath $targetPath)) { throw "Target APK not found: $targetPath" }
if (-not (Test-Path -LiteralPath $testPath)) { throw "Test APK not found: $testPath" }

$devices = (& adb devices | Select-String "\sdevice$").Count
if ($LASTEXITCODE -ne 0 -or $devices -ne 1) { throw "Expected exactly one authorized ADB device; found $devices" }

$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$runDir = Join-Path $repoRoot (Join-Path $OutputRoot "$stamp-$RunLabel")
New-Item -ItemType Directory -Force -Path $runDir | Out-Null
$tempDir = Join-Path $env:TEMP "nimbule-m1-hashes-$stamp"
New-Item -ItemType Directory -Force -Path $tempDir | Out-Null
try {
    $installedTargetHash = Get-RemoteApkHash 'app.nimbule.m0bench' (Join-Path $tempDir 'target.apk')
    $installedTestHash = Get-RemoteApkHash 'app.nimbule.benchmark' (Join-Path $tempDir 'test.apk')
    $widgetDump = Invoke-AdbText @('shell', 'dumpsys', 'appwidget')
    $widgetSection = ($widgetDump -split 'Widgets:', 2)[1]
    $widgetSection = ($widgetSection -split 'Hosts:', 2)[0]
    $m0BenchProviderCount = ([regex]::Matches($widgetSection, '(?m)^\s*provider=.*app\.nimbule\.m0bench/app\.nimbule\.widgets\.')).Count
    $debugProviderCount = ([regex]::Matches($widgetSection, '(?m)^\s*provider=.*app\.nimbule\.debug/app\.nimbule\.widgets\.')).Count
    $battery = Invoke-AdbText @('shell', 'dumpsys', 'battery')
    $launcher = Invoke-AdbText @('shell', 'dumpsys', 'package', 'com.miui.home')
    $launcherVersion = [regex]::Match($launcher, 'versionName=([^\s]+)').Groups[1].Value
    $launcherCode = [regex]::Match($launcher, 'versionCode=(\d+)').Groups[1].Value
    $art = Invoke-AdbText @('shell', 'pm', 'list', 'packages', '--apex-only', '--show-versioncode')
    $artLine = ($art -split "`r?`n" | Where-Object { $_ -match 'com\.google\.android\.art' } | Select-Object -First 1)
    $batteryValues = [ordered]@{}
    foreach ($key in 'USB powered', 'AC powered', 'Wireless powered', 'status', 'level', 'voltage', 'temperature') {
        $match = [regex]::Match($battery, "(?m)^\s*$([regex]::Escape($key)):\s*(.+)$")
        if ($match.Success) { $batteryValues[$key] = $match.Groups[1].Value.Trim() }
    }
    $targetHash = (Get-FileHash -LiteralPath $targetPath -Algorithm SHA256).Hash
    $testHash = (Get-FileHash -LiteralPath $testPath -Algorithm SHA256).Hash
    $installedTargetEntries = Get-ApkEntryHashes (Join-Path $tempDir 'target.apk')
    $localTargetEntries = Get-ApkEntryHashes $targetPath
    $entryNames = @($installedTargetEntries.Keys + $localTargetEntries.Keys | Sort-Object -Unique)
    $differentEntries = @($entryNames | Where-Object {
        $_ -ne 'META-INF/version-control-info.textproto' -and
        ($installedTargetEntries[$_] -ne $localTargetEntries[$_])
    })
    $onlyVcsMetadataDiffers = ($differentEntries.Count -eq 0 -and
        ($installedTargetEntries['META-INF/version-control-info.textproto'] -ne $localTargetEntries['META-INF/version-control-info.textproto']))
    $installedTargetGitRevision = Get-ApkGitRevision (Join-Path $tempDir 'target.apk')
    $localTargetGitRevision = Get-ApkGitRevision $targetPath
    $benchmarkSourcePath = Join-Path $repoRoot 'macrobenchmark/src/main/java/app/nimbule/benchmark/NimbuleStartupBenchmark.kt'
    $benchmarkSourceHash = (Get-FileHash -LiteralPath $benchmarkSourcePath -Algorithm SHA256).Hash
    $gitStatus = @(& git status --porcelain)
    if ($testHash -ne $installedTestHash) { throw 'Installed test APK does not match the current local test artifact; install only the test APK before capturing a run.' }

    $manifest = [ordered]@{
        schema = 'nimbule-m1-run-manifest/v1'
        capturedAtLocal = (Get-Date).ToString('o')
        runLabel = $RunLabel
        gitCommit = (& git rev-parse HEAD).Trim()
        workingTreeClean = ($gitStatus.Count -eq 0)
        workingTreePaths = $gitStatus
        benchmarkSourceSha256 = $benchmarkSourceHash
        targetPackage = 'app.nimbule.m0bench'
        targetApkSha256 = $targetHash
        installedTargetApkSha256 = $installedTargetHash
        targetArtifactMatchesInstalled = ($targetHash -eq $installedTargetHash)
        targetPayloadMatchesExceptVcsMetadata = ($differentEntries.Count -eq 0)
        targetDifferentEntries = $differentEntries
        onlyVcsMetadataDiffers = $onlyVcsMetadataDiffers
        installedTargetGitRevision = $installedTargetGitRevision
        localTargetGitRevision = $localTargetGitRevision
        testPackage = 'app.nimbule.benchmark'
        testApkSha256 = $testHash
        installedTestApkSha256 = $installedTestHash
        testArtifactMatchesInstalled = ($testHash -eq $installedTestHash)
        compilationMode = $Compilation
        startupMode = $StartupMode
        requestedIterations = $Iterations
        instrumentationArguments = $InstrumentationArguments
        launcher = [ordered]@{ package = 'com.miui.home'; versionName = $launcherVersion; versionCode = $launcherCode }
        artApex = $artLine
        widgetHost = [ordered]@{ m0benchActiveInstances = $m0BenchProviderCount; dailyDebugActiveInstances = $debugProviderCount }
        batterySnapshot = $batteryValues
        batteryTrialEligible = ($batteryValues['USB powered'] -eq 'false' -and $batteryValues['AC powered'] -eq 'false' -and $batteryValues['Wireless powered'] -eq 'false')
        rawArtifactsCommitted = $false
        note = 'Device serial and personal content intentionally omitted. Target package was not installed or modified by this script. Battery snapshot is not an energy result.'
    }
    $manifest | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath (Join-Path $runDir 'run-manifest.json') -Encoding utf8
    Write-Output (Join-Path $runDir 'run-manifest.json')
}
finally {
    Remove-Item -LiteralPath $tempDir -Recurse -Force -ErrorAction SilentlyContinue
}
