param(
    [Parameter(Mandatory = $true)][string]$TraceDirectory,
    [string]$TraceProcessor = 'C:\Tools\Perfetto\trace_processor_shell.exe',
    [string]$OutputCsv = 'cpu-trace-summary.csv'
)

$ErrorActionPreference = 'Stop'
if (-not (Test-Path -LiteralPath $TraceProcessor)) { throw "Trace Processor not found: $TraceProcessor" }
$traceRoot = (Resolve-Path -LiteralPath $TraceDirectory).Path
$outputPath = if ([IO.Path]::IsPathRooted($OutputCsv)) { $OutputCsv } else { Join-Path $traceRoot $OutputCsv }
$sql = "SELECT p.name,COUNT(*) AS sched_slices,SUM(ss.dur)/1e6 AS cpu_runtime_ms FROM sched_slice ss JOIN thread th ON ss.utid=th.utid JOIN process p ON th.upid=p.upid WHERE p.name='app.nimbule.m0bench' GROUP BY p.name;"
$results = foreach ($trace in Get-ChildItem -LiteralPath $traceRoot -Recurse -File -Filter '*.perfetto-trace' | Sort-Object FullName) {
    $healthPath = Join-Path $trace.DirectoryName ($trace.BaseName + '.trace-health.txt')
    $previousErrorActionPreference = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    $queryOutput = & $TraceProcessor query --no-progress --quiet --no-agent --format csv $trace.FullName $sql 2> $healthPath
    $queryExitCode = $LASTEXITCODE
    $ErrorActionPreference = $previousErrorActionPreference
    if ($queryExitCode -ne 0) {
        [pscustomobject]@{ Trace = $trace.Name; QueryStatus = 'failed'; AppSchedSlices = $null; AppCpuRuntimeMs = $null; TraceHealthFile = [IO.Path]::GetFileName($healthPath) }
        continue
    }
    $row = @($queryOutput | ConvertFrom-Csv | Where-Object { $_.name -eq 'app.nimbule.m0bench' } | Select-Object -First 1)
    if ($row.Count -eq 0) {
        [pscustomobject]@{ Trace = $trace.Name; QueryStatus = 'no-target-scheduler-slices'; AppSchedSlices = 0; AppCpuRuntimeMs = $null; TraceHealthFile = [IO.Path]::GetFileName($healthPath) }
        continue
    }
    [pscustomobject]@{ Trace = $trace.Name; QueryStatus = 'ok'; AppSchedSlices = [int]$row[0].sched_slices; AppCpuRuntimeMs = [double]$row[0].cpu_runtime_ms; TraceHealthFile = [IO.Path]::GetFileName($healthPath) }
}
$results | Export-Csv -LiteralPath $outputPath -NoTypeInformation -Encoding utf8
Write-Output "Analyzed $($results.Count) trace(s): $outputPath"
