function Get-M1TargetWidgetNode {
    [CmdletBinding()]
    param(
        [Parameter(Mandatory = $true)][xml]$Hierarchy,
        [Parameter(Mandatory = $true)][string]$ResourceId,
        [int]$X = -1,
        [int]$Y = -1
    )

    foreach ($node in $Hierarchy.SelectNodes('//node[@package="app.nimbule.m0bench"]')) {
        if ($node.GetAttribute('resource-id') -ne $ResourceId) { continue }
        if ($node.GetAttribute('bounds') -notmatch '^\[(\d+),(\d+)\]\[(\d+),(\d+)\]$') { continue }
        $left = [int]$Matches[1]
        $top = [int]$Matches[2]
        $right = [int]$Matches[3]
        $bottom = [int]$Matches[4]
        $centerX = [int](($left + $right) / 2)
        $centerY = [int](($top + $bottom) / 2)
        if (($X -lt 0 -or ($X -ge $left -and $X -le $right)) -and
            ($Y -lt 0 -or ($Y -ge $top -and $Y -le $bottom))) {
            return [pscustomobject]@{
                ResourceId = $ResourceId
                Left = $left; Top = $top; Right = $right; Bottom = $bottom
                CenterX = $centerX; CenterY = $centerY
                Bounds = $node.GetAttribute('bounds')
                ContentDescription = $node.GetAttribute('content-desc')
            }
        }
    }
    return $null
}

function Test-M1TargetWidgetNode {
    [CmdletBinding()]
    param(
        [Parameter(Mandatory = $true)][xml]$Hierarchy,
        [Parameter(Mandatory = $true)][string]$ResourceId,
        [Parameter(Mandatory = $true)][int]$X,
        [Parameter(Mandatory = $true)][int]$Y
    )
    return $null -ne (Get-M1TargetWidgetNode -Hierarchy $Hierarchy -ResourceId $ResourceId -X $X -Y $Y)
}

function Get-M1TapPoint {
    [CmdletBinding()]
    param(
        [Parameter(Mandatory = $true)]$TargetNode,
        [Parameter(Mandatory = $true)][ValidateSet('bus-cycle', 'polaroid-shuffle')][string]$Workload
    )

    if ($Workload -eq 'polaroid-shuffle') {
        # On MIUI Home the RemoteViews shuffle view spans its entire footer,
        # while the photo-open view is nearby. Target the visible shuffle glyph.
        $x = [int][math]::Round($TargetNode.Left + (($TargetNode.Right - $TargetNode.Left) * 0.865))
        $y = [int][math]::Round($TargetNode.Top + (($TargetNode.Bottom - $TargetNode.Top) * 0.09))
        $strategy = 'visible-shuffle-glyph-relative-to-verified-control-bounds'
    } else {
        $x = $TargetNode.CenterX
        $y = $TargetNode.CenterY
        $strategy = 'verified-control-center'
    }

    if ($x -lt $TargetNode.Left -or $x -gt $TargetNode.Right -or
        $y -lt $TargetNode.Top -or $y -gt $TargetNode.Bottom) {
        throw 'Computed tap point escaped the verified benchmark control bounds.'
    }
    return [pscustomobject]@{ X = $x; Y = $y; Strategy = $strategy }
}

Export-ModuleMember -Function Test-M1TargetWidgetNode, Get-M1TargetWidgetNode, Get-M1TapPoint
