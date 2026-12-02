param(
    [string]$BaselineApk = 'captures/m2/baseline-c714396/app.nimbule.m0bench-installed.apk',
    [string]$CandidateApk = 'app/build/outputs/apk/m0Bench/app-m0Bench.apk',
    [string]$ExpectedBaselineSha256 = '148509B75B3CA44388DE4B904692D962FAC01EAC537FD0150542D4642C1DE429',
    [string]$ExpectedSignerSha256 = 'b181e608963c94483efde5cfbe2f88abb749e905c7fcba1097b363e7b49e1d41',
    [string]$OutputPath = 'captures/m3/artifact-pair.json'
)

$ErrorActionPreference = 'Stop'
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
Set-Location $repoRoot

function Find-AndroidTool([string]$Name, [string]$RequiredRelativePath = '') {
    $sdkRoot = if ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } elseif (Test-Path 'C:\Android') { 'C:\Android' } else { $null }
    if (-not $sdkRoot) { throw 'Set ANDROID_SDK_ROOT to locate Android build-tools.' }
    $versions = Get-ChildItem -LiteralPath (Join-Path $sdkRoot 'build-tools') -Directory |
        Sort-Object { try { [version]$_.Name } catch { [version]'0.0' } } -Descending
    foreach ($version in $versions) {
        $candidate = Join-Path $version.FullName $Name
        if ((Test-Path -LiteralPath $candidate) -and
            (-not $RequiredRelativePath -or (Test-Path -LiteralPath (Join-Path $version.FullName $RequiredRelativePath)))) {
            return $candidate
        }
    }
    throw "Could not find Android build tool $Name under $sdkRoot."
}

function Get-ApkFacts([string]$Path, [string]$Aapt, [string]$ApkSigner) {
    $badging = & $Aapt dump badging $Path 2>&1 | Out-String
    if ($LASTEXITCODE -ne 0) { throw "aapt could not inspect $Path`: $badging" }
    $packageLine = [regex]::Match($badging, "(?m)^package: name='([^']+)' versionCode='([^']+)' versionName='([^']*)'")
    if (-not $packageLine.Success) { throw "Could not parse package identity from $Path." }
    $certOutput = & $ApkSigner verify --print-certs $Path 2>&1 | Out-String
    if ($LASTEXITCODE -ne 0) { throw "apksigner could not verify $Path`: $certOutput" }
    $cert = [regex]::Match($certOutput, '(?im)Signer #1 certificate SHA-256 digest:\s*([0-9a-f]{64})')
    if (-not $cert.Success) { throw "Could not parse signer certificate digest from $Path." }
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [System.IO.Compression.ZipFile]::OpenRead($Path)
    try {
        $entry = $zip.GetEntry('META-INF/version-control-info.textproto')
        $revision = $null
        if ($entry) {
            $reader = [System.IO.StreamReader]::new($entry.Open())
            try { $revision = [regex]::Match($reader.ReadToEnd(), 'revision:\s*"([0-9a-f]{40})"').Groups[1].Value }
            finally { $reader.Dispose() }
        }
    }
    finally { $zip.Dispose() }
    [pscustomobject]@{
        path = [IO.Path]::GetFullPath($Path)
        sha256 = (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash
        package = $packageLine.Groups[1].Value
        versionCode = $packageLine.Groups[2].Value
        versionName = $packageLine.Groups[3].Value
        signerCertificateSha256 = $cert.Groups[1].Value.ToLowerInvariant()
        embeddedSourceRevision = $revision
    }
}

$baselinePath = (Resolve-Path -LiteralPath (Join-Path $repoRoot $BaselineApk)).Path
$candidatePath = (Resolve-Path -LiteralPath (Join-Path $repoRoot $CandidateApk)).Path
$apksigner = Find-AndroidTool 'apksigner.bat' 'lib/apksigner.jar'
$aapt = Find-AndroidTool 'aapt.exe'
$baseline = Get-ApkFacts $baselinePath $aapt $apksigner
$candidate = Get-ApkFacts $candidatePath $aapt $apksigner
if ($baseline.sha256 -ne $ExpectedBaselineSha256.ToUpperInvariant()) {
    throw "Frozen baseline SHA-256 mismatch: $($baseline.sha256)"
}
if ($baseline.package -ne 'app.nimbule.m0bench' -or $candidate.package -ne $baseline.package) {
    throw "Expected baseline and candidate package app.nimbule.m0bench; got $($baseline.package) and $($candidate.package)."
}
if ($baseline.signerCertificateSha256 -ne $ExpectedSignerSha256 -or
    $candidate.signerCertificateSha256 -ne $ExpectedSignerSha256) {
    throw 'Baseline and candidate must use the previously verified M0Bench signing certificate.'
}
if ($baseline.embeddedSourceRevision -ne 'a177b0b7c25d5cfe0113322489e0a6ab23a205cc') {
    throw "Frozen APK build revision mismatch: $($baseline.embeddedSourceRevision)"
}
& git merge-base --is-ancestor $baseline.embeddedSourceRevision c714396b7e61bc031410d7b13b0a7206e4e2fa86 2>$null
if ($LASTEXITCODE -ne 0) { throw 'Frozen baseline build revision is not an ancestor of the documented c714396 source anchor.' }
$baselineAnchorChanges = @(& git diff --name-only $baseline.embeddedSourceRevision c714396b7e61bc031410d7b13b0a7206e4e2fa86)
$unexpectedBaselineChanges = @($baselineAnchorChanges | Where-Object {
    $_ -notlike 'app/src/m0Bench/*' -and $_ -notlike 'docs/*'
})
if ($unexpectedBaselineChanges.Count -gt 0) {
    throw "Unexpected production/build changes between baseline artifact and c714396: $($unexpectedBaselineChanges -join ', ')"
}
if (-not $candidate.embeddedSourceRevision) { throw 'Candidate APK has no embedded source revision.' }
& git cat-file -e "$($candidate.embeddedSourceRevision)^{commit}" 2>$null
if ($LASTEXITCODE -ne 0) { throw "Candidate source revision is not present in the local Git history: $($candidate.embeddedSourceRevision)" }

$remoteMain = (& git ls-remote origin refs/heads/main).Trim() -split '\s+'
$manifest = [ordered]@{
    schema = 'nimbule-m3-apk-pair/v1'
    capturedAtLocal = (Get-Date).ToString('o')
    repoHead = (& git rev-parse HEAD).Trim()
    remoteMain = $remoteMain[0]
    documentedBaselineSourceAnchor = 'c714396b7e61bc031410d7b13b0a7206e4e2fa86'
    baselineEmbeddedRevision = $baseline.embeddedSourceRevision
    baselineAnchorOnlyBenchmarkAndDocumentationChanges = ($unexpectedBaselineChanges.Count -eq 0)
    baselineChangesToAnchor = $baselineAnchorChanges
    baseline = $baseline
    candidate = $candidate
    sharedPackageAndSigner = $true
    installPerformed = $false
    deviceSerialRecorded = $false
    note = 'Artifact-only gate. It does not install either APK or modify device state.'
}
$output = Join-Path $repoRoot $OutputPath
New-Item -ItemType Directory -Force -Path (Split-Path -Parent $output) | Out-Null
$manifest | ConvertTo-Json -Depth 6 | Set-Content -LiteralPath $output -Encoding utf8
Write-Output $output
