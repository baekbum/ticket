param(
    [Parameter(Mandatory)][string]$Version,
    [string]$DockerHubUsername = 'baekbum828',
    [switch]$CheckOnly
)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot/../../.github/scripts/image-manifests.ps1"

if ($Version -cnotmatch "^$TicksyVersionPattern$" -or $Version.Length -gt 128) {
    throw 'Enter a release version such as v1.0.1.'
}
if ($DockerHubUsername -cnotmatch '^[a-z0-9][a-z0-9_-]*$') { throw 'Enter a Docker Hub username.' }

$manifestPath = Join-Path $PSScriptRoot "../image-manifests/releases/$Version.yml"
$images = Read-TicksyImageManifest $manifestPath $TicksyVersionPattern -Complete
$overlayLines = @('services:')
foreach ($name in $TicksyImageNames) {
    if ($name -eq 'patroni-pg16') { continue }
    $overlayLines += "  ${name}:"
    $overlayLines += "    image: '${DockerHubUsername}/ticksy-${name}:$($images[$name])'"
}
$overlay = $overlayLines -join "`n"

Push-Location -LiteralPath $PSScriptRoot
try {
    $composeArgs = @('-f', 'compose.yml')
    if (Test-Path -LiteralPath 'compose.override.yml') {
        $composeArgs += @('-f', 'compose.override.yml')
    }
    $composeArgs += @('-f', '-')
    if ($CheckOnly) {
        $overlay | docker compose @composeArgs config --images
        if ($LASTEXITCODE -ne 0) { throw 'Could not resolve the release Compose configuration.' }
        return
    }

    $overlay | docker compose @composeArgs up -d --no-build --pull missing --wait --wait-timeout 600
    if ($LASTEXITCODE -ne 0) { throw "Could not start Ticksy release $Version." }
    $overlay | docker compose @composeArgs ps
    if ($LASTEXITCODE -ne 0) { throw 'Could not query the deployed containers.' }
} finally {
    Pop-Location
}
