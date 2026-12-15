$TicksyImageNames = @(
    'auth-service', 'user-service', 'ticket-service', 'queue-service', 'admin-service',
    'audit-service', 'support-service', 'payment-gateway-service', 'ingress',
    'admin-client-service', 'patroni-pg16'
)
$TicksyVersionPattern = 'v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(-[a-zA-Z0-9]+([.-][a-zA-Z0-9]+)*)?'
$TicksyShaPattern = 'sha-[0-9a-f]{40}'

function Read-TicksyImageManifest {
    param([string]$Path, [string]$TagPattern, [switch]$Complete)

    $images = [ordered]@{}
    foreach ($line in [IO.File]::ReadLines($Path)) {
        if ($line -match '^\s*(#.*)?$' -or $line.Trim() -ceq '{}') { continue }
        if ($line -cnotmatch "^([a-z0-9-]+): ($TagPattern)\s*$") {
            throw "Invalid image entry in $Path."
        }
        $name = $Matches[1]
        $tag = $Matches[2]
        if ($name -cnotin $TicksyImageNames -or $images.Contains($name) -or $tag.Length -gt 128) {
            throw "Unknown or duplicate image, or invalid tag, for $name in $Path."
        }
        $images[$name] = $tag
    }
    if ($Complete -and $images.Count -ne $TicksyImageNames.Count) {
        throw "Expected all $($TicksyImageNames.Count) images in $Path."
    }
    return $images
}

function Write-TicksyImageManifest {
    param([string]$Path, [System.Collections.IDictionary]$Images)

    $lines = if ($Images.Count -eq 0) {
        '{}'
    } else {
        foreach ($name in $TicksyImageNames) {
            if ($Images.Contains($name)) { "${name}: $($Images[$name])" }
        }
    }
    [IO.File]::WriteAllText($Path, ($lines -join "`n") + "`n")
}
