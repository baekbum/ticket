param(
    [Parameter(Mandatory)][string]$ManifestPath,
    [Parameter(Mandatory)][string]$BakePlan,
    [Parameter(Mandatory)][string]$Commit
)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot/image-manifests.ps1"

if ($Commit -cnotmatch '^[0-9a-f]{40}$') { throw 'Expected a full build commit SHA.' }
$plan = Get-Content -LiteralPath $BakePlan -Raw | ConvertFrom-Json -AsHashtable
$targets = @($plan.target.Keys)
if (!$targets.Count) { throw 'The Docker Bake plan has no image targets.' }
$images = Read-TicksyImageManifest $ManifestPath $TicksyShaPattern
foreach ($target in $targets) {
    if ($target -cnotin $TicksyImageNames) { throw "Unknown Docker Bake target $target." }
    $images[$target] = "sha-$Commit"
}
Write-TicksyImageManifest $ManifestPath $images
