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

Export-ModuleMember -Function Test-M1TargetWidgetNode, Get-M1TargetWidgetNode
