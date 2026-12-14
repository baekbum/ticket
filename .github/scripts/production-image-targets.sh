#!/usr/bin/env bash
set -euo pipefail

base=${1-}
head=${2:?Usage: production-image-targets.sh BASE HEAD}

if [[ -z "$base" ]] || ! git merge-base --is-ancestor "$base" "$head"; then
    printf 'default\n'
    exit 0
fi

changed_paths=$(mktemp)
trap 'rm -f -- "$changed_paths"' EXIT
git diff --no-renames --name-only -z "$base" "$head" > "$changed_paths"

targets=()
while IFS= read -r -d '' path; do
    case "$path" in
        infra/production/docker-bake.hcl)
            printf 'default\n'
            exit 0
            ;;
        common/*|gradle/*|gradlew|gradlew.bat|build.gradle|settings.gradle|gradle.properties|infra/production/Dockerfile|infra/production/Dockerfile.dockerignore)
            targets+=(backend)
            ;;
        auth-service/*|user-service/*|ticket-service/*|queue-service/*|admin-service/*|audit-service/*|support-service/*|payment-gateway-service/*)
            targets+=("${path%%/*}")
            ;;
        client-service/*|infra/production/nginx/ingress.conf.template)
            targets+=(ingress)
            ;;
        admin-client-service/*|infra/production/nginx/admin-client.conf)
            targets+=(admin-client-service)
            ;;
        infra/production/web.Dockerfile|infra/production/web.Dockerfile.dockerignore)
            targets+=(ingress admin-client-service)
            ;;
        infra/production/ticket-db/Dockerfile|infra/production/ticket-db/patroni.yml|infra/production/ticket-db/bootstrap.sh)
            targets+=(patroni-pg16)
            ;;
    esac
done < "$changed_paths"

if (( ${#targets[@]} )); then
    printf '%s\n' "${targets[@]}" | sort -u | paste -sd ' ' -
fi
