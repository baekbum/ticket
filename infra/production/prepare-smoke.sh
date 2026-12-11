#!/usr/bin/env bash
set -euo pipefail
umask 077

directory=${1:?Usage: prepare-smoke.sh OUTPUT_DIRECTORY [HOST_PORT] [INGRESS_CA_FILE] [production|production-local]}
ca=${3:-${TICKSY_INGRESS_CA_FILE:-}}
mode=${4:-production}
case "$mode" in
    production)
        default_port=18443
        app_memory=512m
        db_admin_keys=(TICKET_DB_SUPERUSER_PASSWORD TICKET_DB_REPLICATION_PASSWORD
            TICKET_DB_OPERATOR_PASSWORD TICKET_DB_MONITOR_PASSWORD)
        ;;
    production-local)
        default_port=18444
        app_memory=384m
        db_admin_keys=(LOCAL_DB_SUPERUSER_PASSWORD)
        ;;
    *) printf '%s\n' 'production 또는 production-local을 지정하세요.' >&2; exit 1 ;;
esac
port=${2:-$default_port}
repo="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd -P)"
[[ -f "$ca" ]] || { printf '%s\n' '기존 인증서를 발급한 CA의 PEM 경로가 필요합니다.' >&2; exit 1; }
openssl verify -CAfile "$ca" -verify_hostname localhost "$repo/infra/infra-ingress/certs/localhost.pem"
ca="$(cd "$(dirname "$ca")" && (pwd -W 2>/dev/null || pwd -P))/$(basename "$ca")"

mkdir -p "$directory"
directory="$(cd "$directory" && pwd -P)"
if [[ -e "$directory/smoke.env" ]]; then
    printf '%s\n' '새 검증 디렉터리를 지정하세요.' >&2
    exit 1
fi
project="ticksy-smoke-$(openssl rand -hex 4)"

cat > "$directory/smoke.env" <<EOF
TICKSY_PROJECT_NAME=$project
TICKSY_INTERNAL_NETWORK=$project-internal
TICKSY_EDGE_NETWORK=$project-edge
TICKSY_PUBLIC_HOST=localhost
TICKSY_INGRESS_CA_FILE=$ca
TICKSY_HTTPS_BIND=127.0.0.1
TICKSY_HTTPS_PORT=$port
TICKSY_APP_MEMORY_LIMIT=$app_memory
TICKSY_RESTART_POLICY=no
TICKSY_SMOKE_MODE=$mode
KAFKA_CLUSTER_ID=MkU3OEVBNTcwNTJENDM2Qk
EOF
if [[ "$mode" == production-local ]]; then
    printf 'TICKSY_LOCAL_PROJECT_NAME=%s\n' "$project" >> "$directory/smoke.env"
fi
for key in TOKEN_SECRET APP_INTERNAL_SERVICE_TOKEN APP_EXPLANATION_STORAGE_TOKEN \
        APP_REFUND_ACCOUNT_ENCRYPTION_KEY APP_PAYMENT_PROVIDER_TOKEN APP_PG_CHECKOUT_SIGNING_KEY \
        APP_FINANCIAL_SIMULATION_TOKEN APP_PG_CREDENTIAL_KEY AUTH_DB_PASSWORD USER_DB_PASSWORD \
        TICKET_DB_PASSWORD "${db_admin_keys[@]}" ADMIN_DB_PASSWORD AUDIT_DB_PASSWORD \
        SUPPORT_DB_PASSWORD PAYMENT_GATEWAY_DB_PASSWORD REFRESH_REDIS_PASSWORD SEAT_REDIS_PASSWORD \
        QUEUE_REDIS_PASSWORD; do
    printf '%s=%s\n' "$key" "$(openssl rand -hex 32)" >> "$directory/smoke.env"
done
printf '%s\n' "$directory/smoke.env"
