function Test-M1TargetWidgetNode {
    [CmdletBinding()]
    param(
        [Parameter(Mandatory = $true)][xml]$Hierarchy,
        [Parameter(Mandatory = $true)][string]$ResourceId,
        [Parameter(Mandatory = $true)][int]$X,
        [Parameter(Mandatory = $true)][int]$Y
    )

    foreach ($node in $Hierarchy.SelectNodes('//node[@package="app.nimbule.m0bench"]')) {
        if ($node.GetAttribute('resource-id') -ne $ResourceId) { continue }
        if ($node.GetAttribute('bounds') -notmatch '^\[(\d+),(\d+)\]\[(\d+),(\d+)\]$') { continue }
        $left = [int]$Matches[1]
        $top = [int]$Matches[2]
        $right = [int]$Matches[3]
        $bottom = [int]$Matches[4]
        if ($X -ge $left -and $X -le $right -and $Y -ge $top -and $Y -le $bottom) {
            return $true
        }
    }
    return $false
}

Export-ModuleMember -Function Test-M1TargetWidgetNode
