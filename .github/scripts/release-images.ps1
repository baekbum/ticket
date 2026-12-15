param([Parameter(Mandatory)][string]$ManifestDirectory)

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
. "$PSScriptRoot/image-manifests.ps1"

function Get-ImageDigest {
    param([string]$Reference, [switch]$AllowMissing)

    $report = docker buildx imagetools inspect $Reference 2>&1 | Out-String
    if ($LASTEXITCODE -ne 0) {
        if ($AllowMissing -and ($report.Trim().EndsWith("${Reference}: not found") -or $report -match 'manifest unknown')) {
            return
        }
        throw "Could not inspect ${Reference}: $($report.Trim())"
    }
    if ($report -cnotmatch '(?m)^Digest:\s+(sha256:[0-9a-f]{64})\s*$') {
        throw "Could not read the digest for $Reference."
    }
    return $Matches[1]
}

$version = $env:RELEASE_TAG
$namespace = $env:DOCKERHUB_USERNAME
if ($version -cnotmatch "^$TicksyVersionPattern$" -or $version.Length -gt 128) {
    throw 'Enter a release version such as v1.0.2.'
}
if ($namespace -cnotmatch '^[a-z0-9][a-z0-9_-]*$') { throw 'Set DOCKERHUB_USERNAME.' }

$candidatesPath = Join-Path $ManifestDirectory 'candidates.yml'
$latestPath = Join-Path $ManifestDirectory 'latest.yml'
$releasePath = Join-Path $ManifestDirectory "releases/$version.yml"
if (Test-Path -LiteralPath $releasePath) { throw "Release $version is already recorded." }
$candidates = Read-TicksyImageManifest $candidatesPath $TicksyShaPattern
$latest = Read-TicksyImageManifest $latestPath $TicksyVersionPattern -Complete

$overrides = @{}
if ($env:IMAGE_OVERRIDES) {
    foreach ($entry in ($env:IMAGE_OVERRIDES -split ',')) {
        if ($entry.Trim() -cnotmatch "^([a-z0-9-]+)=($TicksyShaPattern|$TicksyVersionPattern)$") {
            throw 'Use comma-separated overrides such as ingress=sha-<full SHA>,ticket-service=v1.0.0.'
        }
        $name = $Matches[1]
        $tag = $Matches[2]
        if ($name -cnotin $TicksyImageNames -or $overrides.ContainsKey($name) -or $tag.Length -gt 128) {
            throw "Unknown or duplicate override, or invalid tag, for $name."
        }
        $overrides[$name] = $tag
    }
}
if (!$candidates.Count -and !$overrides.Count) { throw 'No image candidates to release.' }

$release = [ordered]@{}
$plan = foreach ($name in $TicksyImageNames) {
    $sourceTag = $latest[$name]
    if ($candidates.Contains($name)) { $sourceTag = $candidates[$name] }
    if ($overrides.ContainsKey($name)) { $sourceTag = $overrides[$name] }

    $repository = "docker.io/$namespace/ticksy-$name"
    $digest = Get-ImageDigest "${repository}:$sourceTag"
    $release[$name] = $sourceTag
    $destination = $null
    if ($sourceTag -cmatch "^$TicksyShaPattern$") {
        $release[$name] = $version
        $reference = "${repository}:$version"
        $publishedDigest = Get-ImageDigest $reference -AllowMissing
        if ($publishedDigest -and $publishedDigest -cne $digest) {
            throw "$reference already points to a different image."
        }
        if (!$publishedDigest) { $destination = $reference }
    }
    [PSCustomObject]@{ Name = $name; SourceTag = $sourceTag; Source = "$repository@$digest"; Digest = $digest; Destination = $destination }
}

foreach ($image in $plan) {
    if ($image.Destination) {
        docker buildx imagetools create --prefer-index=false --tag $image.Destination $image.Source
        if ($LASTEXITCODE -ne 0) { throw "Could not publish $($image.Destination)." }
        if ((Get-ImageDigest $image.Destination) -cne $image.Digest) {
            throw "Published digest differs for $($image.Destination)."
        }
    }
    if ($candidates[$image.Name] -ceq $image.SourceTag) { $candidates.Remove($image.Name) }
}

Write-TicksyImageManifest $releasePath $release
Write-TicksyImageManifest $latestPath $release
Write-TicksyImageManifest $candidatesPath $candidates

if ($env:GITHUB_STEP_SUMMARY) {
    $summary = @("### Ticksy release $version", '', '| Image | Source tag | Deployment tag | Digest |', '| --- | --- | --- | --- |')
    foreach ($image in $plan) {
        $summary += "| $($image.Name) | $($image.SourceTag) | $($release[$image.Name]) | $($image.Digest) |"
    }
    Add-Content -LiteralPath $env:GITHUB_STEP_SUMMARY -Value $summary
}
