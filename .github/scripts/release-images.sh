#!/usr/bin/env bash
set -euo pipefail

username=${DOCKERHUB_USERNAME:?Set DOCKERHUB_USERNAME}
version=${RELEASE_TAG:?Set RELEASE_TAG}
if [[ ! $version =~ ^v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(-[a-zA-Z0-9]+([.-][a-zA-Z0-9]+)*)?$ ]] || (( ${#version} > 128 )); then
    echo '::error::Enter a release tag such as v1.0.0 or v1.0.0-rc.1.' >&2
    exit 1
fi

targets=(
    auth-service user-service ticket-service queue-service admin-service audit-service
    support-service payment-gateway-service ingress admin-client-service patroni-pg16
)
source_tags=()
for target in "${targets[@]}"; do
    input=${target^^}
    input=${input//-/_}
    sha=${!input:-}
    sha=${sha#sha-}
    if [[ ! $sha =~ ^[0-9a-f]{40}$ ]]; then
        echo "::error::Enter a full commit SHA or sha-<full commit SHA> for $target." >&2
        exit 1
    fi
    source_tags+=("sha-$sha")
done

image_digest() {
    local reference=$1 report digest
    if report=$(docker buildx imagetools inspect "$reference" 2>&1); then
        digest=$(awk '/^Digest:/ { print $2; exit }' <<< "$report")
        if [[ ! $digest =~ ^sha256:[0-9a-f]{64}$ ]]; then
            echo "::error::Could not read the image digest for $reference." >&2
            return 1
        fi
        printf '%s\n' "$digest"
    else
        case ${report,,} in
            *"${reference,,}: not found"|*'manifest unknown'*) return 3 ;;
            *) printf '%s\n' "$report" >&2; return 1 ;;
        esac
    fi
}

sources=()
destinations=()
pending=()
for index in "${!targets[@]}"; do
    repository="docker.io/$username/ticksy-${targets[index]}"
    source="$repository:${source_tags[index]}"
    destination="$repository:$version"
    if ! digest=$(image_digest "$source"); then
        echo "::error::Could not verify required source image $source." >&2
        exit 1
    fi
    sources+=("$repository@$digest")
    destinations+=("$destination")

    if current_digest=$(image_digest "$destination"); then
        if [[ $current_digest != "$digest" ]]; then
            echo "::error::Release tag $destination already points to a different image." >&2
            exit 1
        fi
        echo "Already published: $destination"
    elif [[ $? -eq 3 ]]; then
        pending+=("$index")
    else
        echo "::error::Could not check release tag $destination." >&2
        exit 1
    fi
done

echo "Verified all ${#targets[@]} source images for $version."
for index in "${pending[@]}"; do
    docker buildx imagetools create --prefer-index=false \
        --tag "${destinations[index]}" "${sources[index]}"
    if ! digest=$(image_digest "${destinations[index]}") || [[ $digest != "${sources[index]##*@}" ]]; then
        echo "::error::Could not confirm the published digest for ${destinations[index]}." >&2
        exit 1
    fi
done

{
    printf '### Ticksy release `%s`\n\n' "$version"
    printf '| Image | Source SHA tag | Release tag | Digest |\n'
    printf '| --- | --- | --- | --- |\n'
    for index in "${!targets[@]}"; do
        digest=${sources[index]##*@}
        printf '| `%s` | `%s` | `%s` | `%s` |\n' \
            "${targets[index]}" "${source_tags[index]}" "$version" "$digest"
    done
} >> "${GITHUB_STEP_SUMMARY:-/dev/stdout}"
