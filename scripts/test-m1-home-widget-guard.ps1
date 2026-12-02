$ErrorActionPreference = 'Stop'
Import-Module (Join-Path $PSScriptRoot 'm1-home-widget-guard.psm1') -Force

function Assert-GuardResult([string]$Name, [string]$Xml, [string]$Id, [int]$X, [int]$Y, [bool]$Expected) {
    [xml]$hierarchy = $Xml
    $actual = Test-M1TargetWidgetNode -Hierarchy $hierarchy -ResourceId $Id -X $X -Y $Y
    if ($actual -ne $Expected) { throw "$Name expected $Expected but got $actual" }
    Write-Output "PASS $Name"
}

$polaroid = 'app.nimbule.m0bench:id/polaroid_shuffle'
$bus = 'app.nimbule.m0bench:id/bus_cycle'
$polaroidNode = '<hierarchy><node package="app.nimbule.m0bench" resource-id="app.nimbule.m0bench:id/polaroid_shuffle" bounds="[329,949][751,1408]" /></hierarchy>'
$busNode = '<hierarchy><node package="app.nimbule.m0bench" resource-id="app.nimbule.m0bench:id/bus_cycle" bounds="[75,1463][497,1922]" /></hierarchy>'
$wrongWidget = '<hierarchy><node package="app.nimbule.m0bench" resource-id="app.nimbule.m0bench:id/glance_view_id_006" bounds="[75,949][1005,1408]" /></hierarchy>'
$dailyApp = '<hierarchy><node package="app.nimbule.debug" resource-id="app.nimbule.debug:id/polaroid_shuffle" bounds="[329,949][751,1408]" /></hierarchy>'

Assert-GuardResult 'benchmark Polaroid target inside bounds' $polaroidNode $polaroid 698 1355 $true
Assert-GuardResult 'benchmark Bus target inside bounds' $busNode $bus 419 1692 $true
Assert-GuardResult 'reject unrelated M0Bench widget' $wrongWidget $polaroid 698 1355 $false
Assert-GuardResult 'reject daily app with matching coordinates' $dailyApp $polaroid 698 1355 $false
Assert-GuardResult 'reject target outside widget bounds' $polaroidNode $polaroid 800 1355 $false
$dynamicNode = Get-M1TargetWidgetNode -Hierarchy ([xml]$polaroidNode) -ResourceId $polaroid
if ($null -eq $dynamicNode -or $dynamicNode.CenterX -ne 540 -or $dynamicNode.CenterY -ne 1178) {
    throw 'Dynamic target center was not derived from current accessibility bounds.'
}
Write-Output 'PASS derive tap center from current target bounds'
$polaroidTap = Get-M1TapPoint -TargetNode $dynamicNode -Workload 'polaroid-shuffle'
if ($polaroidTap.X -ne 694 -or $polaroidTap.Y -ne 990 -or
    $polaroidTap.X -lt $dynamicNode.Left -or $polaroidTap.X -gt $dynamicNode.Right -or
    $polaroidTap.Y -lt $dynamicNode.Top -or $polaroidTap.Y -gt $dynamicNode.Bottom) {
    throw "Polaroid tap point was not the tested visible shuffle-glyph point: $($polaroidTap | ConvertTo-Json -Compress)"
}
Write-Output 'PASS Polaroid taps visible shuffle glyph inside verified bounds'
$busTap = Get-M1TapPoint -TargetNode (Get-M1TargetWidgetNode -Hierarchy ([xml]$busNode) -ResourceId $bus) -Workload 'bus-cycle'
if ($busTap.X -ne 286 -or $busTap.Y -ne 1692) { throw 'Bus tap point is not the verified target center.' }
Write-Output 'PASS Bus tap remains at current verified control center'
$changedPage = '<hierarchy><node package="app.nimbule.m0bench" resource-id="app.nimbule.m0bench:id/glance_view_id_006" bounds="[329,949][751,1408]" /></hierarchy>'
if ($null -ne (Get-M1TargetWidgetNode -Hierarchy ([xml]$changedPage) -ResourceId $polaroid)) {
    throw 'Changed launcher page unexpectedly resolved the Polaroid target.'
}
Write-Output 'PASS stop when launcher page changes and target disappears'

$outcomes = @(
    @{ name='successful visible transition'; args=@{StateAdvanced=$true;TargetVerified=$true;ReceiverObserved=$true;RouteChanged=$true;PublicationReturned=$true}; expected='passed' },
    @{ name='input command failure'; args=@{StateAdvanced=$false;TargetVerified=$true;ReceiverObserved=$false;RouteChanged=$false;PublicationReturned=$false;InputCommandSucceeded=$false}; expected='input-command-failed' },
    @{ name='launcher target lost'; args=@{StateAdvanced=$false;TargetVerified=$false;TargetLost=$true;ReceiverObserved=$false;RouteChanged=$false;PublicationReturned=$false}; expected='launcher-or-target-lost' },
    @{ name='hierarchy observation failure'; args=@{StateAdvanced=$false;TargetVerified=$false;ObservationFailed=$true;ReceiverObserved=$false;RouteChanged=$false;PublicationReturned=$false}; expected='observation-failed' },
    @{ name='diagnostic log unavailable'; args=@{StateAdvanced=$false;TargetVerified=$true;DiagnosticLogAvailable=$false;ReceiverObserved=$false;RouteChanged=$false;PublicationReturned=$false}; expected='diagnostic-log-unavailable' },
    @{ name='no receiver marker'; args=@{StateAdvanced=$false;TargetVerified=$true;ReceiverObserved=$false;RouteChanged=$false;PublicationReturned=$false}; expected='receiver-not-observed-input-delivery-unknown' },
    @{ name='receiver without route mutation'; args=@{StateAdvanced=$false;TargetVerified=$true;ReceiverObserved=$true;RouteChanged=$false;PublicationReturned=$false}; expected='receiver-ran-route-not-changed' },
    @{ name='route changed but publish did not return'; args=@{StateAdvanced=$false;TargetVerified=$true;ReceiverObserved=$true;RouteChanged=$true;PublicationReturned=$false}; expected='publication-not-completed' },
    @{ name='publish returned but state unconfirmed'; args=@{StateAdvanced=$false;TargetVerified=$true;ReceiverObserved=$true;RouteChanged=$true;PublicationReturned=$true}; expected='publication-returned-visible-state-not-confirmed' }
)
foreach ($case in $outcomes) {
    $caseArguments = $case.args
    $actual = Get-M1BusAttemptOutcome @caseArguments
    if ($actual -ne $case.expected) { throw "$($case.name): expected $($case.expected), got $actual" }
    Write-Output "PASS classify $($case.name)"
}

$beforeEvents = @('I/NimbuleM1: M1_EVENT event=bus_cycle_receiver_enter detail=op=old-1 pid=7 previous=HOME')
$afterEvents = @(
    'I/NimbuleM1: M1_EVENT event=bus_cycle_receiver_enter detail=op=old-1 pid=7 previous=HOME',
    'I/NimbuleM1: M1_EVENT event=bus_cycle_receiver_enter detail=op=new-2 pid=8 previous=HOME',
    'I/NimbuleM1: M1_EVENT event=bus_cycle_route_changed detail=op=new-2 pid=8 previous=HOME next=RAMWADI',
    'I/NimbuleM1: M1_EVENT event=bus_publish_update_returned detail=op=new-2 pid=8 route=RAMWADI'
)
$evidence = Get-M1BusOperationEvidence -Before $beforeEvents -After $afterEvents
if ($evidence.OperationIds.Count -ne 1 -or $evidence.OperationIds[0] -ne 'new-2' -or
    -not $evidence.ReceiverObserved -or -not $evidence.RouteChanged -or -not $evidence.PublicationReturned) {
    throw "Operation evidence was not correlated one-to-one: $($evidence | ConvertTo-Json -Compress)"
}
Write-Output 'PASS correlate receiver, route and publication markers to only the new operation'
$noReceiver = Get-M1BusOperationEvidence -Before @() -After @('I/NimbuleM1: unrelated diagnostic log')
if ($noReceiver.ReceiverObserved -or $noReceiver.RouteChanged -or $noReceiver.PublicationReturned) {
    throw 'Unrelated or missing markers were incorrectly classified as a Bus receiver operation.'
}
Write-Output 'PASS classify missing Bus receiver markers'
