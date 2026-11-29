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
